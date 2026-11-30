package org.aulune.rajtigo
package domain
package role


import cats.effect.Ref
import cats.effect.Sync
import cats.syntax.all.given


/** [[RoleRepository]] implementation backed by an in-memory [[Ref]], for use in
 *  tests.
 */
object InMemoryRoleRepository:
  /** Builds an instance.
   *  @tparam F effect type.
   */
  def build[F[_]: Sync]: F[RoleRepository[F]] = Ref
    .of[F, Map[RoleId, Role]](Map.empty)
    .map(new InMemoryRoleRepository[F](_))


private final class InMemoryRoleRepository[F[_]: Sync](
    state: Ref[F, Map[RoleId, Role]],
) extends RoleRepository[F]:

  override def persist(elem: Role): F[Either[RoleConstraint, Role]] =
    state.modify { entries =>
      if entries.contains(elem.id)
      then (entries, RoleConstraint.UniqueIdentity.asLeft[Role])
      else (entries.updated(elem.id, elem), elem.asRight[RoleConstraint])
    }

  override def get(role: RoleId): F[Option[Role]] = state.get.map(_.get(role))
