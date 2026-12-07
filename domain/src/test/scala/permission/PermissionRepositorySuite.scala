package org.aulune.rajtigo
package domain
package permission


import grant.Grant
import grant.GrantRepository
import resource.Resource
import resource.ResourceId
import resource.ResourceType
import resource.ResourceTypeName
import resource.ResourceTypeRepository
import role.Role
import role.RoleName
import role.RoleRepository

import cats.Monad
import cats.syntax.all.given
import org.scalatest.GivenWhenThen
import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers

import java.time.Instant


/** Behavior every [[PermissionRepository]] implementation must satisfy. Extend
 *  this, supplying [[fixture]] and [[run]], to test a concrete implementation.
 *  @tparam F effect type.
 */
trait PermissionRepositorySuite[F[_]: Monad]
    extends AnyFlatSpec
    with Matchers
    with GivenWhenThen:
  /** A [[PermissionRepository]] under test, plus the collaborators used to
   *  register roles and grant them to users.
   */
  protected trait Fixture:
    def permissions: PermissionRepository[F]
    def roles: RoleRepository[F]
    def grants: GrantRepository[F]
    def resourceTypes: ResourceTypeRepository[F]

  /** Builds a fresh, empty fixture for a test. */
  def fixture: F[Fixture]

  /** Runs an effectful test action to produce its result. */
  def run[A](fa: F[A]): A

  /** Runs a test action with a fresh fixture. */
  def withRepositoryFixture[A](action: Fixture => F[A]): A =
    run(fixture.flatMap(action))

  private val grantedAt = Instant.parse("2024-01-01T00:00:00Z")

  behavior of "get"

  it should "return None for an unregistered permission" in {
    Given("an empty fixture")
    val namespace = Namespace.unsafe("rajtigo")
    val id = PermissionId(namespace, PermissionName.unsafe("manage_namespace"))

    When("getting an unregistered permission")
    val result = withRepositoryFixture(_.permissions.get(id))

    Then("None is returned")
    result shouldBe None
  }

  behavior of "persist"

  it should "make a permission gettable by its identity" in {
    Given("a permission")
    val namespace = Namespace.unsafe("rajtigo")
    val permission = Permission.unsafe(
      namespace = namespace,
      name = PermissionName.unsafe("manage_namespace"),
      description = Description.unsafe("Manages a namespace."),
      resourceTypes = Set.empty,
    )

    When("persisting it")
    val result = withRepositoryFixture { f =>
      for
        persisted <- f.permissions.persist(permission)
        fetched <- f.permissions.get(permission.id)
      yield (persisted, fetched)
    }

    Then("it can be fetched back")
    result shouldBe (permission.asRight, Some(permission))
  }

  it should "reject a duplicate identity" in {
    Given("a permission")
    val namespace = Namespace.unsafe("rajtigo")
    val name = PermissionName.unsafe("manage_namespace")
    val permission = Permission.unsafe(
      namespace = namespace,
      name = name,
      description = Description.unsafe("Manages a namespace."),
      resourceTypes = Set.empty,
    )
    val duplicate = Permission.unsafe(
      namespace = namespace,
      name = name,
      description = Description.unsafe("A different description."),
      resourceTypes = Set.empty,
    )

    When("persisting another permission with the same identity")
    val result = withRepositoryFixture { f =>
      for
        _ <- f.permissions.persist(permission)
        second <- f.permissions.persist(duplicate)
      yield second
    }

    Then("the unique-identity constraint is violated")
    result shouldBe PermissionConstraint.UniqueIdentity.asLeft
  }

  behavior of "hasPermission"

  it should "return None for an unregistered permission" in {
    Given("an empty fixture")
    val namespace = Namespace.unsafe("rajtigo")
    val id = PermissionId(namespace, PermissionName.unsafe("manage_namespace"))
    val user = UserId("alice")

    When("checking a permission that was never registered")
    val result =
      withRepositoryFixture(_.permissions.hasPermission(user, id, None))

    Then("None is returned")
    result shouldBe None
  }

  it should "return false when the user holds no role granting the permission" in {
    Given("a fixture with a registered, ungranted permission")
    val namespace = Namespace.unsafe("rajtigo")
    val permission = Permission.unsafe(
      namespace = namespace,
      name = PermissionName.unsafe("manage_namespace"),
      description = Description.unsafe("Manages a namespace."),
      resourceTypes = Set.empty,
    )
    val user = UserId("alice")

    When("checking whether the user has the permission")
    val result = withRepositoryFixture { f =>
      for
        _ <- f.permissions.persist(permission)
        result <- f.permissions.hasPermission(user, permission.id, None)
      yield result
    }

    Then("false is returned")
    result shouldBe Some(false)
  }

  it should "return true once a granted role includes the permission" in {
    Given("a fixture with a permission granted via a role")
    val namespace = Namespace.unsafe("rajtigo")
    val permission = Permission.unsafe(
      namespace = namespace,
      name = PermissionName.unsafe("manage_namespace"),
      description = Description.unsafe("Manages a namespace."),
      resourceTypes = Set.empty,
    )
    val role = Role.unsafe(
      namespace = namespace,
      name = RoleName.unsafe("admin"),
      description = Description.unsafe("Administers rajtigo."),
      permissions = Set(permission.id),
      resourceTypes = Set.empty,
    )
    val user = UserId("alice")

    When("granting the role and checking the permission")
    val result = withRepositoryFixture { f =>
      for
        _ <- f.permissions.persist(permission)
        _ <- f.roles.persist(role)
        grant = Grant.unsafe(user, role, None, grantedAt)
        _ <- f.grants.persist(grant)
        result <- f.permissions.hasPermission(user, permission.id, None)
      yield result
    }

    Then("true is returned")
    result shouldBe Some(true)
  }

  it should "return false when the granted role doesn't include the permission" in {
    Given("a fixture with a permission and an unrelated granted role")
    val namespace = Namespace.unsafe("rajtigo")
    val permission = Permission.unsafe(
      namespace = namespace,
      name = PermissionName.unsafe("manage_namespace"),
      description = Description.unsafe("Manages a namespace."),
      resourceTypes = Set.empty,
    )
    val role = Role.unsafe(
      namespace = namespace,
      name = RoleName.unsafe("viewer"),
      description = Description.unsafe("Views rajtigo."),
      permissions = Set.empty,
      resourceTypes = Set.empty,
    )
    val user = UserId("alice")

    When("granting the unrelated role and checking the permission")
    val result = withRepositoryFixture { f =>
      for
        _ <- f.permissions.persist(permission)
        _ <- f.roles.persist(role)
        grant = Grant.unsafe(user, role, None, grantedAt)
        _ <- f.grants.persist(grant)
        result <- f.permissions.hasPermission(user, permission.id, None)
      yield result
    }

    Then("false is returned")
    result shouldBe Some(false)
  }

  it should "respect the resource a role was granted at" in {
    Given("a fixture with a permission granted via a resource-scoped role")
    val namespace = Namespace.unsafe("rajtigo")
    val resourceType = ResourceType.unsafe(
      namespace = namespace,
      name = ResourceTypeName.unsafe("document"),
      description = Description.unsafe("A document."),
    )
    val permission = Permission.unsafe(
      namespace = namespace,
      name = PermissionName.unsafe("edit_document"),
      description = Description.unsafe("Edits a document."),
      resourceTypes = Set(resourceType.id),
    )
    val role = Role.unsafe(
      namespace = namespace,
      name = RoleName.unsafe("editor"),
      description = Description.unsafe("Edits documents."),
      permissions = Set(permission.id),
      resourceTypes = Set(resourceType.id),
    )
    val user = UserId("alice")
    val grantedResource =
      Resource(resourceType.id, ResourceId.unsafe("doc_one"))
    val otherResource = Resource(resourceType.id, ResourceId.unsafe("doc_two"))

    When("granting the role at one resource and checking against another")
    val result = withRepositoryFixture { f =>
      for
        _ <- f.resourceTypes.persist(resourceType)
        _ <- f.permissions.persist(permission)
        _ <- f.roles.persist(role)
        grant = Grant.unsafe(user, role, Some(grantedResource), grantedAt)
        _ <- f.grants.persist(grant)
        atGrantedResource <- f.permissions
          .hasPermission(user, permission.id, Some(grantedResource))
        atOtherResource <- f.permissions
          .hasPermission(user, permission.id, Some(otherResource))
      yield (atGrantedResource, atOtherResource)
    }

    Then("the permission holds only at the granted resource")
    result shouldBe (Some(true), Some(false))
  }
