package org.aulune.rajtigo
package domain
package role


import permission.PermissionId
import permission.PermissionName
import resource.ResourceTypeId
import resource.ResourceTypeName

import cats.Monad
import cats.syntax.all.given
import org.scalatest.GivenWhenThen
import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers


/** Behavior every [[RoleRepository]] implementation must satisfy. Extend this,
 *  supplying [[fixture]] and [[run]], to test a concrete implementation.
 *  @tparam F effect type.
 */
trait RoleRepositorySuite[F[_]: Monad]
    extends AnyFlatSpec
    with Matchers
    with GivenWhenThen:
  /** A role repository and setup for the entities it references. */
  protected trait Fixture:
    def repository: RoleRepository[F]
    def prepare(role: Role): F[Unit] = summon[Monad[F]].pure(())

  /** Builds a fresh, empty fixture for a test. */
  def fixture: F[Fixture]

  /** Runs an effectful test action to produce its result. */
  def run[A](fa: F[A]): A

  /** Runs a test action with a fresh fixture. */
  def withRepositoryFixture[A](action: Fixture => F[A]): A =
    run(fixture.flatMap(action))

  behavior of "get"

  it should "return None for an unregistered role" in {
    Given("an empty repository")
    val namespace = Namespace.unsafe("rajtigo")
    val name = RoleName.unsafe("admin")

    When("getting an unregistered role")
    val result =
      withRepositoryFixture(_.repository.get(RoleId(namespace, name)))

    Then("None is returned")
    result shouldBe None
  }

  behavior of "persist"

  it should "make a role gettable by its identity" in {
    Given("a role")
    val namespace = Namespace.unsafe("rajtigo")
    val role = Role.unsafe(
      namespace = namespace,
      name = RoleName.unsafe("admin"),
      description = Description.unsafe("Administers rajtigo."),
      permissions = Set(
        PermissionId(namespace, PermissionName.unsafe("manage_namespace")),
      ),
      resourceTypes = Set(
        ResourceTypeId(namespace, ResourceTypeName.unsafe("namespace")),
      ),
    )

    When("persisting it")
    val result = withRepositoryFixture { fixture =>
      for
        _ <- fixture.prepare(role)
        persisted <- fixture.repository.persist(role)
        fetched <- fixture.repository.get(role.id)
      yield (persisted, fetched)
    }

    Then("it can be fetched back")
    result shouldBe (role.asRight, Some(role))
  }

  it should "reject a duplicate identity" in {
    Given("a role")
    val namespace = Namespace.unsafe("rajtigo")
    val name = RoleName.unsafe("admin")
    val role = Role.unsafe(
      namespace = namespace,
      name = name,
      description = Description.unsafe("Administers rajtigo."),
      permissions = Set.empty,
      resourceTypes = Set.empty,
    )
    val duplicate = Role.unsafe(
      namespace = namespace,
      name = name,
      description = Description.unsafe("A different description."),
      permissions = Set.empty,
      resourceTypes = Set.empty,
    )

    When("persisting another role with the same identity")
    val result = withRepositoryFixture { fixture =>
      for
        _ <- fixture.repository.persist(role)
        second <- fixture.repository.persist(duplicate)
      yield second
    }

    Then("the unique-identity constraint is violated")
    result shouldBe RoleConstraint.UniqueIdentity.asLeft
  }
