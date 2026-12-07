package org.aulune.rajtigo
package adapters
package permission


import application.permission.CreatePermissionRequest
import application.permission.PermissionService
import domain.permission.Permission
import domain.permission.PermissionName
import domain.permission.PermissionRepository
import domain.resource.ResourceId
import domain.resource.Resource
import domain.resource.ResourceType
import domain.resource.ResourceTypeName
import domain.role.Role
import domain.role.RoleName
import domain.Namespace
import domain.Description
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


/** Tests for [[PermissionServiceImpl]]. */
final class PermissionServiceImplTest
    extends AsyncFreeSpec
    with AsyncIOSpec
    with Matchers
    with AsyncMockFactory:
  private given LoggerFactory[IO] = Slf4jFactory.create[IO]

  private val mockRepo = mock[PermissionRepository[IO]]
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

  private def stand(
      testCase: PermissionService[IO] => IO[Assertion],
  ): IO[Assertion] = testCase(
    new PermissionServiceImpl[IO](ownership, mockRepo, mockVerifier),
  )

  private val callerId = UserId("00000000-0000-0000-0000-000000000001")
  private val callerToken = "caller-token"
  private val namespace = "kuirlibro"
  private val name = "recipes_write"

  private def mockDecode(returning: IO[Option[UserId]]) =
    (mockVerifier.decode _).expects(callerToken).returning(returning)

  private def mockManageRights(returning: IO[Option[Boolean]]) =
    val resource = Resource(
      namespaceResourceType.id,
      ResourceId.unsafe(namespace),
    )
    (mockRepo.hasPermission _)
      .expects(callerId, managePermission.id, Some(resource))
      .returning(returning)

  private def mockPersist() = (mockRepo.persist _)
    .expects(*)
    .onCall((p: Permission) => IO(p.asRight))

  "PermissionServiceImpl" - {
    "create method " - {
      "should " - {
        "register a permission when caller manages the namespace" in stand {
          service =>
            val _ = mockDecode(callerId.some.pure)
            val _ = mockManageRights(true.some.pure)
            val _ = mockPersist()

            val request =
              CreatePermissionRequest(namespace, name, "A test permission.")
            for result <- service.create(request, callerToken)
            yield result.map(_.namespace) shouldBe Right(namespace)
        }

        "register a permission with applicable resource types" in stand {
          service =>
            val _ = mockDecode(callerId.some.pure)
            val _ = mockManageRights(true.some.pure)
            val _ = mockPersist()

            val request = CreatePermissionRequest(
              namespace,
              name,
              "A test permission.",
              resourceTypes = Seq("kuirlibro.recipe"),
            )
            for result <- service.create(request, callerToken)
            yield result.map(_.resourceTypes) shouldBe
              Right(Seq("kuirlibro.recipe"))
        }

        "deny when caller doesn't manage the namespace" in stand { service =>
          val _ = mockDecode(callerId.some.pure)
          val _ = mockManageRights(false.some.pure)

          val request =
            CreatePermissionRequest(namespace, name, "A test permission.")
          assertErrorStatus(service.create(request, callerToken))(
            ErrorStatus.PermissionDenied,
          )
        }

        "fail when access token is invalid" in stand { service =>
          val _ = mockDecode(None.pure)

          val request =
            CreatePermissionRequest(namespace, name, "A test permission.")
          assertErrorStatus(service.create(request, callerToken))(
            ErrorStatus.Unauthenticated,
          )
        }
      }
    }
  }
