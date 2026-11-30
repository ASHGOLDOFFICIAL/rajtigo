package org.aulune.rajtigo
package domain
package resource


import cats.effect.Ref
import cats.effect.Sync
import cats.syntax.all.given


/** [[ResourceTypeRepository]] implementation backed by an in-memory [[Ref]],
 *  for use in tests.
 */
object InMemoryResourceTypeRepository:
  /** Builds an instance.
   *  @tparam F effect type.
   */
  def build[F[_]: Sync]: F[ResourceTypeRepository[F]] = Ref
    .of[F, Map[ResourceTypeId, ResourceType]](Map.empty)
    .map(new InMemoryResourceTypeRepository[F](_))


private final class InMemoryResourceTypeRepository[F[_]: Sync](
    state: Ref[F, Map[ResourceTypeId, ResourceType]],
) extends ResourceTypeRepository[F]:

  override def persist(
      elem: ResourceType,
  ): F[Either[ResourceTypeConstraint, ResourceType]] = state.modify { entries =>
    if entries.contains(elem.id)
    then (entries, ResourceTypeConstraint.UniqueIdentity.asLeft[ResourceType])
    else
      (
        entries.updated(elem.id, elem),
        elem.asRight[ResourceTypeConstraint],
      )
  }

  override def get(
      namespace: Namespace,
      name: ResourceTypeName,
  ): F[Option[ResourceType]] =
    state.get.map(_.get(ResourceTypeId(namespace, name)))
