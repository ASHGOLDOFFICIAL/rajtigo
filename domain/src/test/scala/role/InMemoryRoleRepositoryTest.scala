package org.aulune.rajtigo
package domain
package role


import cats.effect.IO
import cats.effect.unsafe.implicits.global


/** Tests for [[InMemoryRoleRepository]]. */
final class InMemoryRoleRepositoryTest extends RoleRepositorySuite[IO]:
  override def fixture: IO[Fixture] =
    InMemoryRoleRepository.build[IO].map { roleRepository =>
      new Fixture:
        override def repository: RoleRepository[IO] = roleRepository
    }

  override def run[A](fa: IO[A]): A = fa.unsafeRunSync()
