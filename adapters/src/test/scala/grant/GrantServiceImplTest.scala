package org.aulune.rajtigo
package adapters
package grant


import application.grant.CheckPermissionRequest
import application.grant.CreateGrantRequest
import application.grant.GrantService
import domain.permission.InMemoryPermissionRepository
import domain.permission.Permission
import domain.permission.PermissionName
import domain.permission.PermissionRepository
import domain.resource.InMemoryResourceTypeRepository
import domain.resource.ResourceId
import domain.resource.Resource
import domain.resource.ResourceType
import domain.resource.ResourceTypeName
import domain.resource.ResourceTypeRepository
import domain.role.InMemoryRoleRepository
import domain.role.Role
import domain.grant.Grant
import domain.grant.GrantId
import domain.grant.GrantRepository
import domain.grant.InMemoryGrantRepository
import domain.role.RoleId
import domain.role.RoleName
import domain.role.RoleRepository
import domain.Description
import domain.Namespace
import domain.UserId

import cats.effect.IO
import cats.effect.testing.scalatest.AsyncIOSpec
import cats.syntax.all.given
import org.aulune.commons.errors.ErrorAssertions.assertErrorStatus
import org.aulune.commons.errors.ErrorStatus
import org.scalamock.scalatest.AsyncMockFactory
import org.scalatest.Assertion
import org.scalatest.freespec.AsyncFreeSpec
import org.scalatest.matchers.should.Matchers
import org.typelevel.log4cats.LoggerFactory
import org.typelevel.log4cats.slf4j.Slf4jFactory

import java.time.Instant


/** Tests for [[GrantServiceImpl]]. */
final class GrantServiceImplTest
    extends AsyncFreeSpec
    with AsyncIOSpec
    with Matchers
    with AsyncMockFactory:
  private given LoggerFactory[IO] = Slf4jFactory.create[IO]

  private val mockVerifier = mock[AccessTokenVerifier[IO]]

  private val systemNamespace = Namespace.unsafe("rajtigo")
  private val namespaceResourceType = ResourceType.unsafe(
    namespace = systemNamespace,
    name = ResourceTypeName.unsafe("namespace"),
    description = Description.unsafe("A rajtigo namespace."),
  )
  private val managePermission = Permission.unsafe(
    namespace = systemNamespace,
    name = PermissionName.unsafe("manage_namespace"),
    description = Description.unsafe("Manages a namespace."),
    resourceTypes = Set(namespaceResourceType.id),
  )
  private val ownerRole = Role.unsafe(
    namespace = systemNamespace,
    name = RoleName.unsafe("namespace_owner"),
    description = Description.unsafe("Owns a namespace."),
    permissions = Set(managePermission.id),
    resourceTypes = Set(namespaceResourceType.id),
  )
  private val ownership = NamespaceOwnership(
    managePermission = managePermission,
    namespaceResourceType = namespaceResourceType,
    ownerRole = ownerRole,
  )

  /** Repositories backing a [[GrantService]] under test, exposed so a test can
   *  seed the state its scenario needs.
   */
  private case class Fixture(
      roleRepo: RoleRepository[IO],
      resourceTypeRepo: ResourceTypeRepository[IO],
      grantRepo: GrantRepository[IO],
      permissionRepo: PermissionRepository[IO],
      service: GrantService[IO],
  )

  private def stand(
      testCase: Fixture => IO[Assertion],
  ): IO[Assertion] =
    for
      roleRepo <- InMemoryRoleRepository.build[IO]
      resourceTypeRepo <- InMemoryResourceTypeRepository.build[IO]
      grantRepo <- InMemoryGrantRepository.build[IO](roleRepo, resourceTypeRepo)
      permissionRepo <- InMemoryPermissionRepository
        .build[IO](roleRepo, grantRepo.grantedRoles)
      service = GrantServiceImpl.build[IO](
        ownership,
        roleRepo,
        grantRepo,
        permissionRepo,
        mockVerifier,
      )
      result <- service.flatMap { s =>
        testCase(
          Fixture(roleRepo, resourceTypeRepo, grantRepo, permissionRepo, s),
        )
      }
    yield result

  private val callerId = UserId("00000000-0000-0000-0000-000000000001")
  private val targetId = "00000000-0000-0000-0000-000000000002"
  private val targetUserId = UserId(targetId)
  private val callerToken = "caller-token"
  private val namespace = "kuirlibro"
  private val name = "recipe_editor"
  private val roleString = s"$namespace.$name"
  private val identity =
    RoleId(Namespace.unsafe(namespace), RoleName.unsafe(name))
  private val role = Role.unsafe(
    namespace = identity.namespace,
    name = identity.name,
    description = Description.unsafe("A test role."),
    permissions = Set.empty,
    resourceTypes = Set.empty,
  )
  private val targetGrantId = GrantId(targetUserId, identity)
  private val callerGrantIdValue = GrantId(callerId, identity)
  private val grantId = targetGrantId.encoded
  private val callerGrantId = callerGrantIdValue.encoded
  private val grantedAt = Instant.parse("2024-01-01T00:00:00Z")

  private val checkedPermissionString = s"$namespace.recipes_write"
  private val checkedPermission = Permission.unsafe(
    namespace = Namespace.unsafe(namespace),
    name = PermissionName.unsafe("recipes_write"),
    description = Description.unsafe("Writes recipes."),
    resourceTypes = Set.empty,
  )

  private def mockDecode(returning: IO[Option[UserId]]) =
    (mockVerifier.decode _).expects(callerToken).returning(returning)

  /** Registers, grants, and persists the reserved namespace-owner role to
   *  `user`, scoped to `systemNamespace`, so they manage it.
   */
  private def grantManageRights(f: Fixture, user: UserId): IO[Unit] =
    val resource =
      Resource(namespaceResourceType.id, ResourceId.unsafe(namespace))
    for
      _ <- f.resourceTypeRepo.persist(namespaceResourceType)
      _ <- f.permissionRepo.persist(managePermission)
      _ <- f.roleRepo.persist(ownerRole)
      _ <- f.grantRepo.persist(
        Grant.unsafe(user, ownerRole, Some(resource), grantedAt),
      )
    yield ()

  /** Registers `permission`, without granting it to anyone. */
  private def registerPermission(f: Fixture, permission: Permission): IO[Unit] =
    f.permissionRepo.persist(permission).void

  /** Registers `permission` and grants it to `user` globally, via a
   *  single-purpose role.
   */
  private def grantPermission(
      f: Fixture,
      user: UserId,
      permission: Permission,
  ): IO[Unit] =
    val checkerRole = Role.unsafe(
      namespace = permission.namespace,
      name = RoleName.unsafe("checker"),
      description = Description.unsafe("Grants a permission for testing."),
      permissions = Set(permission.id),
      resourceTypes = Set.empty,
    )
    for
      _ <- registerPermission(f, permission)
      _ <- f.roleRepo.persist(checkerRole)
      _ <- f.grantRepo.persist(Grant.unsafe(user, checkerRole, None, grantedAt))
    yield ()

  "GrantServiceImpl" - {
    "create method " - {
      "should " - {
        "grant when caller manages the namespace" in stand { f =>
          val _ = mockDecode(callerId.some.pure)
          val request = CreateGrantRequest(targetId, roleString, None)
          for
            _ <- grantManageRights(f, callerId)
            _ <- f.roleRepo.persist(role)
            result <- f.service.create(request, callerToken)
          yield result.map(_.role) shouldBe Right(roleString)
        }

        "deny when caller doesn't manage the namespace" in stand { f =>
          val _ = mockDecode(callerId.some.pure)
          val request = CreateGrantRequest(targetId, roleString, None)
          assertErrorStatus(
            f.service.create(request, callerToken),
          )(ErrorStatus.PermissionDenied)
        }

        "fail when the role isn't registered" in stand { f =>
          val _ = mockDecode(callerId.some.pure)
          val request = CreateGrantRequest(targetId, roleString, None)
          val result = grantManageRights(f, callerId) *> f.service.create(
            request,
            callerToken,
          )
          assertErrorStatus(result)(ErrorStatus.NotFound)
        }
      }
    }

    "get method " - {
      "should " - {
        "return the grant when the target holds it" in stand { f =>
          val _ = mockDecode(callerId.some.pure)
          val grant = Grant.unsafe(targetUserId, role, None, grantedAt)
          for
            _ <- grantManageRights(f, callerId)
            _ <- f.roleRepo.persist(role)
            _ <- f.grantRepo.persist(grant)
            result <- f.service.get(grantId, callerToken)
          yield result.map(_.role) shouldBe Right(roleString)
        }

        "fail when the target doesn't hold the grant" in stand { f =>
          val _ = mockDecode(callerId.some.pure)
          val result =
            for
              _ <- grantManageRights(f, callerId)
              _ <- f.roleRepo.persist(role)
              result <- f.service.get(grantId, callerToken)
            yield result
          assertErrorStatus(result)(ErrorStatus.NotFound)
        }

        "fail when the role isn't registered" in stand { f =>
          val _ = mockDecode(callerId.some.pure)
          val result = grantManageRights(f, callerId) *> f.service.get(
            grantId,
            callerToken,
          )
          assertErrorStatus(result)(ErrorStatus.NotFound)
        }

        "allow checking oneself without management rights" in stand { f =>
          val _ = mockDecode(callerId.some.pure)
          val grant = Grant.unsafe(callerId, role, None, grantedAt)
          for
            _ <- f.roleRepo.persist(role)
            _ <- f.grantRepo.persist(grant)
            result <- f.service.get(callerGrantId, callerToken)
          yield result.map(_.role) shouldBe Right(roleString)
        }

        "deny checking another user without management rights" in stand { f =>
          val _ = mockDecode(callerId.some.pure)
          assertErrorStatus(
            f.service.get(grantId, callerToken),
          )(ErrorStatus.PermissionDenied)
        }
      }
    }

    "delete method " - {
      "should " - {
        "revoke when caller manages the namespace" in stand { f =>
          val _ = mockDecode(callerId.some.pure)
          for
            _ <- grantManageRights(f, callerId)
            _ <- f.roleRepo.persist(role)
            result <- f.service.delete(grantId, callerToken)
          yield result shouldBe Right(())
        }

        "deny when caller doesn't manage the namespace" in stand { f =>
          val _ = mockDecode(callerId.some.pure)
          assertErrorStatus(
            f.service.delete(grantId, callerToken),
          )(ErrorStatus.PermissionDenied)
        }

        "fail when the role isn't registered" in stand { f =>
          val _ = mockDecode(callerId.some.pure)
          val result = grantManageRights(f, callerId) *> f.service.delete(
            grantId,
            callerToken,
          )
          assertErrorStatus(result)(ErrorStatus.NotFound)
        }
      }
    }

    "checkPermission method " - {
      "should " - {
        "return granted when checking oneself" in stand { f =>
          val _ = mockDecode(callerId.some.pure)
          val request = CheckPermissionRequest(checkedPermissionString, None)
          for
            _ <- grantPermission(f, callerId, checkedPermission)
            result <-
              f.service.checkPermission(callerId.toString, request, callerToken)
          yield result.map(_.granted) shouldBe Right(true)
        }

        "return not granted when checking oneself" in stand { f =>
          val _ = mockDecode(callerId.some.pure)
          val request = CheckPermissionRequest(checkedPermissionString, None)
          for
            _ <- registerPermission(f, checkedPermission)
            result <-
              f.service.checkPermission(callerId.toString, request, callerToken)
          yield result.map(_.granted) shouldBe Right(false)
        }

        "check another user when caller manages the namespace" in stand { f =>
          val _ = mockDecode(callerId.some.pure)
          val request = CheckPermissionRequest(checkedPermissionString, None)
          for
            _ <- grantManageRights(f, callerId)
            _ <- grantPermission(f, targetUserId, checkedPermission)
            result <- f.service.checkPermission(targetId, request, callerToken)
          yield result.map(_.granted) shouldBe Right(true)
        }

        "deny checking another user without management rights" in stand { f =>
          val _ = mockDecode(callerId.some.pure)
          val request = CheckPermissionRequest(checkedPermissionString, None)
          assertErrorStatus(
            f.service.checkPermission(targetId, request, callerToken),
          )(ErrorStatus.PermissionDenied)
        }

        "fail when the permission isn't registered" in stand { f =>
          val _ = mockDecode(callerId.some.pure)
          val request = CheckPermissionRequest(checkedPermissionString, None)
          assertErrorStatus(
            f.service.checkPermission(callerId.toString, request, callerToken),
          )(ErrorStatus.NotFound)
        }
      }
    }
  }
