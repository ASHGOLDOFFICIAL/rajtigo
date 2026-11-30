package org.aulune.rajtigo
package domain
package grant


import resource.Resource
import resource.ResourceTypeRepository
import role.RoleId
import role.RoleRepository

import cats.effect.Ref
import cats.effect.Sync
import cats.syntax.all.given


/** [[GrantRepository]] implementation backed by an in-memory [[Ref]], for use
 *  in tests.
 */
object InMemoryGrantRepository:
  /** Builds an instance.
   *  @param roleRepository used to check that a granted role is registered.
   *  @param resourceTypeRepository used to check that a grant's resource type
   *    is registered.
   *  @tparam F effect type.
   */
  def build[F[_]: Sync](
      roleRepository: RoleRepository[F],
      resourceTypeRepository: ResourceTypeRepository[F],
  ): F[InMemoryGrantRepository[F]] = Ref
    .of[F, Map[GrantId, Grant]](Map.empty)
    .map(
      new InMemoryGrantRepository[F](_, roleRepository, resourceTypeRepository),
    )


/** @note constructed only via [[InMemoryGrantRepository.build]]; the extra
 *    [[grantedRoles]] method lets [[permission.InMemoryPermissionRepository]]
 *    answer permission checks, which [[GrantRepository]]'s public interface
 *    doesn't support.
 */
final class InMemoryGrantRepository[F[_]: Sync] private[grant] (
    state: Ref[F, Map[GrantId, Grant]],
    roleRepository: RoleRepository[F],
    resourceTypeRepository: ResourceTypeRepository[F],
) extends GrantRepository[F]:

  override def get(id: GrantId): F[Option[Grant]] = state.get.map(_.get(id))

  override def persist(elem: Grant): F[Either[GrantConstraint, Grant]] =
    roleRepository.get(elem.role).flatMap {
      case None    => GrantConstraint.RoleExists.asLeft[Grant].pure[F]
      case Some(_) => elem.resource match
          case None => state
              .update(_.updated(elem.id, elem))
              .as(elem.asRight[GrantConstraint])
          case Some(ref) => resourceTypeRepository
              .get(ref.resourceType.namespace, ref.resourceType.name)
              .flatMap {
                case None =>
                  GrantConstraint.ResourceTypeExists.asLeft[Grant].pure[F]
                case Some(_) => state
                    .update(_.updated(elem.id, elem))
                    .as(elem.asRight[GrantConstraint])
              }
    }

  override def revoke(id: GrantId): F[Boolean] =
    roleRepository.get(id.role).flatMap {
      case None    => false.pure[F]
      case Some(_) => state.update(_ - id).as(true)
    }

  /** Roles granted to `user`, scoped to `resource`. */
  def grantedRoles(user: UserId, resource: Option[Resource]): F[Set[RoleId]] =
    state.get.map(_.keySet.collect {
      case id if id.user == user && id.resource == resource => id.role
    })
