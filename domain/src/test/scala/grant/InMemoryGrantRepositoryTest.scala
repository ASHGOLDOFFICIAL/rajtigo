package org.aulune.rajtigo
package domain
package grant


import resource.InMemoryResourceTypeRepository
import resource.ResourceTypeRepository
import role.InMemoryRoleRepository
import role.RoleRepository

import cats.effect.IO
import cats.effect.unsafe.implicits.global


/** Tests for [[InMemoryGrantRepository]]. */
final class InMemoryGrantRepositoryTest extends GrantRepositorySuite[IO]:
  override def fixture: IO[Fixture] =
    for
      roleRepository <- InMemoryRoleRepository.build[IO]
      resourceTypeRepository <- InMemoryResourceTypeRepository.build[IO]
      grantRepository <- InMemoryGrantRepository
        .build[IO](roleRepository, resourceTypeRepository)
    yield new Fixture:
      override def grants: GrantRepository[IO] = grantRepository
      override def roles: RoleRepository[IO] = roleRepository
      override def resourceTypes: ResourceTypeRepository[IO] =
        resourceTypeRepository

  override def run[A](fa: IO[A]): A = fa.unsafeRunSync()
