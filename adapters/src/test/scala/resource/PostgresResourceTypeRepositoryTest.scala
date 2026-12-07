package org.aulune.rajtigo
package adapters
package resource


import domain.resource.ResourceTypeRepository
import domain.resource.ResourceTypeRepositorySuite
import cats.effect.IO
import org.aulune.commons.testing.PostgresTestContainer


/** Runs the shared domain contract against [[PostgresResourceTypeRepository]]. */
final class PostgresResourceTypeRepositoryTest
    extends ResourceTypeRepositorySuite[IO]
    with PostgresTestContainer:
  override def repository: IO[ResourceTypeRepository[IO]] =
    testTransactor.flatMap(PostgresResourceTypeRepository.build[IO])

  override def run[A](fa: IO[A]): A = runWithPostgres(fa)
