package org.aulune.rajtigo
package domain
package role


import cats.effect.IO
import cats.effect.unsafe.implicits.global


/** Tests for [[InMemoryRoleRepository]]. */
final class InMemoryRoleRepositoryTest extends RoleRepositorySuite[IO]:
  override def repository: IO[RoleRepository[IO]] =
    InMemoryRoleRepository.build[IO]

  override def run[A](fa: IO[A]): A = fa.unsafeRunSync()
