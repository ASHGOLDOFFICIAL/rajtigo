package org.aulune.rajtigo
package domain
package resource


import cats.effect.IO
import cats.effect.unsafe.implicits.global


/** Tests for [[InMemoryResourceTypeRepository]]. */
final class InMemoryResourceTypeRepositoryTest
    extends ResourceTypeRepositorySuite[IO]:
  override def repository: IO[ResourceTypeRepository[IO]] =
    InMemoryResourceTypeRepository.build[IO]

  override def run[A](fa: IO[A]): A = fa.unsafeRunSync()
