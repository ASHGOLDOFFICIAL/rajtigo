package org.aulune.rajtigo
package domain
package permission


import resource.Resource
import role.RoleId
import role.RoleRepository

import cats.effect.Ref
import cats.effect.Sync
import cats.syntax.all.given


/** [[PermissionRepository]] implementation backed by an in-memory [[Ref]], for
 *  use in tests.
 */
object InMemoryPermissionRepository:
  /** Builds an instance.
   *  @param roleRepository used to check whether a granted role includes the
   *    checked permission.
   *  @param grantedRoles roles granted to a user, scoped to a resource. See
   *    [[grant.InMemoryGrantRepository.grantedRoles]].
   *  @tparam F effect type.
   */
  def build[F[_]: Sync](
      roleRepository: RoleRepository[F],
      grantedRoles: (UserId, Option[Resource]) => F[Set[RoleId]],
  ): F[PermissionRepository[F]] = Ref
    .of[F, Map[PermissionId, Permission]](Map.empty)
    .map(new InMemoryPermissionRepository[F](_, roleRepository, grantedRoles))


private final class InMemoryPermissionRepository[F[_]: Sync](
    state: Ref[F, Map[PermissionId, Permission]],
    roleRepository: RoleRepository[F],
    grantedRoles: (UserId, Option[Resource]) => F[Set[RoleId]],
) extends PermissionRepository[F]:

  override def persist(
      elem: Permission,
  ): F[Either[PermissionConstraint, Permission]] = state.modify { entries =>
    if entries.contains(elem.id)
    then (entries, PermissionConstraint.UniqueIdentity.asLeft[Permission])
    else
      (
        entries.updated(elem.id, elem),
        elem.asRight[PermissionConstraint],
      )
  }

  override def get(permission: PermissionId): F[Option[Permission]] =
    state.get.map(_.get(permission))

  override def hasPermission(
      user: UserId,
      permission: PermissionId,
      resource: Option[Resource],
  ): F[Option[Boolean]] = state.get.map(_.get(permission)).flatMap {
    case None    => Option.empty[Boolean].pure[F]
    case Some(_) => grantedRoles(user, resource).flatMap { roleIds =>
        roleIds.toList
          .traverse(roleRepository.get)
          .map(roles =>
            Some(roles.flatten.exists(_.permissions.contains(permission))),
          )
      }
  }
