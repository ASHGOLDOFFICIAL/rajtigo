package org.aulune.rajtigo
package domain
package permission


import grant.GrantRepository
import grant.InMemoryGrantRepository
import resource.InMemoryResourceTypeRepository
import resource.ResourceTypeRepository
import role.InMemoryRoleRepository
import role.RoleRepository

import cats.effect.IO
import cats.effect.unsafe.implicits.global


/** Tests for [[InMemoryPermissionRepository]]. */
final class InMemoryPermissionRepositoryTest
    extends PermissionRepositorySuite[IO]:

  override def fixture: IO[Fixture] =
    for
      roleRepository <- InMemoryRoleRepository.build[IO]
      resourceTypeRepository <- InMemoryResourceTypeRepository.build[IO]
      grantRepository <- InMemoryGrantRepository
        .build[IO](roleRepository, resourceTypeRepository)
      permissionRepository <- InMemoryPermissionRepository
        .build[IO](roleRepository, grantRepository.grantedRoles)
    yield new Fixture:
      override def permissions: PermissionRepository[IO] = permissionRepository
      override def roles: RoleRepository[IO] = roleRepository
      override def grants: GrantRepository[IO] = grantRepository
      override def resourceTypes: ResourceTypeRepository[IO] =
        resourceTypeRepository

  override def run[A](fa: IO[A]): A = fa.unsafeRunSync()
