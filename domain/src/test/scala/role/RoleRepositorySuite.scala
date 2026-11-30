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
 *  supplying [[repository]] and [[run]], to test a concrete implementation.
 *  @tparam F effect type.
 */
trait RoleRepositorySuite[F[_]: Monad]
    extends AnyFlatSpec
    with Matchers
    with GivenWhenThen:
  /** Builds a fresh, empty repository instance for a test. */
  def repository: F[RoleRepository[F]]

  /** Runs an effectful test action to produce its result. */
  def run[A](fa: F[A]): A

  behavior of "get"

  it should "return None for an unregistered role" in {
    Given("an empty repository")
    val namespace = Namespace.unsafe("rajtigo")
    val name = RoleName.unsafe("admin")

    When("getting an unregistered role")
    val result = run(repository.flatMap(_.get(RoleId(namespace, name))))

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
    val result = run(repository.flatMap { repo =>
      for
        persisted <- repo.persist(role)
        fetched <- repo.get(role.id)
      yield (persisted, fetched)
    })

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
    val result = run(repository.flatMap { repo =>
      for
        _ <- repo.persist(role)
        second <- repo.persist(duplicate)
      yield second
    })

    Then("the unique-identity constraint is violated")
    result shouldBe RoleConstraint.UniqueIdentity.asLeft
  }
