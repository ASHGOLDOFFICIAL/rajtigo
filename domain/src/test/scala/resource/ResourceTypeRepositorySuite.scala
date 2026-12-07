package org.aulune.rajtigo
package domain
package resource


import cats.Monad
import cats.syntax.all.given
import org.scalatest.GivenWhenThen
import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers


/** Behavior every [[ResourceTypeRepository]] implementation must satisfy.
 *  Extend this, supplying [[repository]] and [[run]], to test a concrete
 *  implementation.
 *  @tparam F effect type.
 */
trait ResourceTypeRepositorySuite[F[_]: Monad]
    extends AnyFlatSpec
    with Matchers
    with GivenWhenThen:
  /** Builds a fresh, empty repository instance for a test. */
  def repository: F[ResourceTypeRepository[F]]

  /** Runs an effectful test action to produce its result. */
  def run[A](fa: F[A]): A

  /** Runs a test action with a repository fixture. */
  def withRepository[A](
      action: ResourceTypeRepository[F] => F[A],
  ): A = run(repository.flatMap(action))

  private val namespace = Namespace.unsafe("rajtigo")
  private val resourceType = ResourceType.unsafe(
    namespace = namespace,
    name = ResourceTypeName.unsafe("document"),
    description = Description.unsafe("A document."),
  )

  behavior of "get"

  it should "return None for an unregistered resource type" in {
    Given("an empty repository")
    When("getting an unregistered resource type")
    val result = withRepository(_.get(namespace, resourceType.name))

    Then("None is returned")
    result shouldBe None
  }

  behavior of "persist"

  it should "make a resource type gettable by its identity" in {
    Given("an empty repository")
    When("persisting a resource type")
    val result = withRepository { repo =>
      for
        persisted <- repo.persist(resourceType)
        fetched <- repo.get(namespace, resourceType.name)
      yield (persisted, fetched)
    }

    Then("it can be fetched back")
    result shouldBe (resourceType.asRight, Some(resourceType))
  }

  it should "reject a duplicate identity" in {
    Given("a repository with a registered resource type")
    val duplicate = ResourceType.unsafe(
      namespace = namespace,
      name = resourceType.name,
      description = Description.unsafe("A different description."),
    )

    When("persisting another resource type with the same identity")
    val result = withRepository { repo =>
      for
        _ <- repo.persist(resourceType)
        second <- repo.persist(duplicate)
      yield second
    }

    Then("the unique-identity constraint is violated")
    result shouldBe ResourceTypeConstraint.UniqueIdentity.asLeft
  }
