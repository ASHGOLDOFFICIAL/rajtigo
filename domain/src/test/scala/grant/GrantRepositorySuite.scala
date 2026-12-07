package org.aulune.rajtigo
package domain
package grant


import resource.Resource
import resource.ResourceId
import resource.ResourceType
import resource.ResourceTypeId
import resource.ResourceTypeName
import resource.ResourceTypeRepository
import role.Role
import role.RoleId
import role.RoleName
import role.RoleRepository

import cats.Monad
import cats.syntax.all.given
import org.scalatest.GivenWhenThen
import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers

import java.time.Instant


/** Behavior every [[GrantRepository]] implementation must satisfy. Extend this,
 *  supplying [[fixture]] and [[run]], to test a concrete implementation.
 *  @tparam F effect type.
 */
trait GrantRepositorySuite[F[_]: Monad]
    extends AnyFlatSpec
    with Matchers
    with GivenWhenThen:
  /** A [[GrantRepository]] under test, plus the collaborators used to register
   *  the roles and resource types it checks grants against.
   */
  protected trait Fixture:
    def grants: GrantRepository[F]
    def roles: RoleRepository[F]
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

  it should "return None for an unregistered role" in {
    Given("an empty fixture")
    val namespace = Namespace.unsafe("rajtigo")
    val roleId = RoleId(namespace, RoleName.unsafe("admin"))
    val user = UserId("alice")

    When("getting a grant of a role that was never registered")
    val result = withRepositoryFixture(_.grants.get(GrantId(user, roleId)))

    Then("None is returned")
    result shouldBe None
  }

  it should "return None for a registered role that wasn't granted" in {
    Given("a fixture with a registered, ungranted role")
    val namespace = Namespace.unsafe("rajtigo")
    val role = Role.unsafe(
      namespace = namespace,
      name = RoleName.unsafe("admin"),
      description = Description.unsafe("Administers rajtigo."),
      permissions = Set.empty,
      resourceTypes = Set.empty,
    )
    val user = UserId("alice")

    When("getting the grant")
    val result = withRepositoryFixture { f =>
      for
        _ <- f.roles.persist(role)
        result <- f.grants.get(GrantId(user, role.id))
      yield result
    }

    Then("None is returned")
    result shouldBe None
  }

  it should "return the grant once granted" in {
    Given("a fixture with a registered role")
    val namespace = Namespace.unsafe("rajtigo")
    val role = Role.unsafe(
      namespace = namespace,
      name = RoleName.unsafe("admin"),
      description = Description.unsafe("Administers rajtigo."),
      permissions = Set.empty,
      resourceTypes = Set.empty,
    )
    val user = UserId("alice")
    val grant = Grant.unsafe(user, role, None, grantedAt)

    When("granting the role globally and getting it")
    val result = withRepositoryFixture { f =>
      for
        _ <- f.roles.persist(role)
        _ <- f.grants.persist(grant)
        result <- f.grants.get(GrantId(user, role.id))
      yield result
    }

    Then("the grant, with its granted-at time, is returned")
    result shouldBe Some(grant)
  }

  behavior of "persist"

  it should "reject a grant for an unregistered role" in {
    Given("an empty fixture and an unregistered role's identity")
    val namespace = Namespace.unsafe("rajtigo")
    val role = Role.unsafe(
      namespace = namespace,
      name = RoleName.unsafe("admin"),
      description = Description.unsafe("Administers rajtigo."),
      permissions = Set.empty,
      resourceTypes = Set.empty,
    )
    val user = UserId("alice")
    val grant = Grant.unsafe(user, role, None, grantedAt)

    When("persisting a grant of that role")
    val result = withRepositoryFixture(_.grants.persist(grant))

    Then("the role-exists constraint is violated")
    result shouldBe GrantConstraint.RoleExists.asLeft
  }

  it should "reject a resource-scoped grant for an unregistered resource type" in {
    Given("a fixture with a registered, resource-scoped role")
    val namespace = Namespace.unsafe("rajtigo")
    val resourceTypeId =
      ResourceTypeId(namespace, ResourceTypeName.unsafe("document"))
    val role = Role.unsafe(
      namespace = namespace,
      name = RoleName.unsafe("editor"),
      description = Description.unsafe("Edits documents."),
      permissions = Set.empty,
      resourceTypes = Set(resourceTypeId),
    )
    val user = UserId("alice")
    val resource =
      Resource(resourceTypeId, resourceId = ResourceId.unsafe("doc_one"))
    val grant = Grant.unsafe(user, role, Some(resource), grantedAt)

    When("persisting a grant scoped to the unregistered resource type")
    val result = withRepositoryFixture { f =>
      for
        _ <- f.roles.persist(role)
        result <- f.grants.persist(grant)
      yield result
    }

    Then("the resource-type-exists constraint is violated")
    result shouldBe GrantConstraint.ResourceTypeExists.asLeft
  }

  it should "persist a resource-scoped grant once its resource type is registered" in {
    Given("a fixture with a registered role and resource type")
    val namespace = Namespace.unsafe("rajtigo")
    val resourceType = ResourceType.unsafe(
      namespace = namespace,
      name = ResourceTypeName.unsafe("document"),
      description = Description.unsafe("A document."),
    )
    val role = Role.unsafe(
      namespace = namespace,
      name = RoleName.unsafe("editor"),
      description = Description.unsafe("Edits documents."),
      permissions = Set.empty,
      resourceTypes = Set(resourceType.id),
    )
    val user = UserId("alice")
    val resource =
      Resource(resourceType.id, resourceId = ResourceId.unsafe("doc_one"))
    val grant = Grant.unsafe(user, role, Some(resource), grantedAt)

    When("persisting and then fetching the grant")
    val result = withRepositoryFixture { f =>
      for
        _ <- f.resourceTypes.persist(resourceType)
        _ <- f.roles.persist(role)
        persisted <- f.grants.persist(grant)
        fetched <- f.grants.get(GrantId(user, role.id, Some(resource)))
      yield (persisted, fetched)
    }

    Then("it succeeds and the grant is visible")
    result shouldBe (grant.asRight, Some(grant))
  }

  behavior of "revoke"

  it should "return false for an unregistered role" in {
    Given("an empty fixture and an unregistered role's identity")
    val namespace = Namespace.unsafe("rajtigo")
    val roleId = RoleId(namespace, RoleName.unsafe("admin"))
    val user = UserId("alice")

    When("revoking that role")
    val result = withRepositoryFixture(_.grants.revoke(GrantId(user, roleId)))

    Then("false is returned")
    result shouldBe false
  }

  it should "make a granted role no longer held" in {
    Given("a fixture with a granted role")
    val namespace = Namespace.unsafe("rajtigo")
    val role = Role.unsafe(
      namespace = namespace,
      name = RoleName.unsafe("admin"),
      description = Description.unsafe("Administers rajtigo."),
      permissions = Set.empty,
      resourceTypes = Set.empty,
    )
    val user = UserId("alice")
    val grant = Grant.unsafe(user, role, None, grantedAt)

    When("revoking the role and getting it")
    val result = withRepositoryFixture { f =>
      for
        _ <- f.roles.persist(role)
        _ <- f.grants.persist(grant)
        revoked <- f.grants.revoke(GrantId(user, role.id))
        fetched <- f.grants.get(GrantId(user, role.id))
      yield (revoked, fetched)
    }

    Then("the revocation succeeds and the grant is no longer held")
    result shouldBe (true, None)
  }
