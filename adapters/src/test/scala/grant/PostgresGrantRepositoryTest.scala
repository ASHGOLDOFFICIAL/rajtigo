package org.aulune.rajtigo
package adapters
package grant


import domain.grant.GrantRepository
import domain.grant.GrantRepositorySuite
import domain.resource.ResourceTypeRepository
import domain.role.RoleRepository
import cats.effect.IO
import org.aulune.commons.testing.PostgresTestContainer
import org.aulune.rajtigo.adapters.resource.PostgresResourceTypeRepository
import org.aulune.rajtigo.adapters.role.PostgresRoleRepository


/** Runs the shared domain contract against [[PostgresGrantRepository]]. */
final class PostgresGrantRepositoryTest
    extends GrantRepositorySuite[IO]
    with PostgresTestContainer:
  override def fixture: IO[Fixture] =
    for
      transactor <- testTransactor
      roleRepo <- PostgresRoleRepository.build[IO](transactor)
      resourceTypeRepo <- PostgresResourceTypeRepository.build[IO](transactor)
      grantRepo <- PostgresGrantRepository.build[IO](transactor, roleRepo)
    yield new Fixture:
      override def grants: GrantRepository[IO] = grantRepo
      override def roles: RoleRepository[IO] = roleRepo
      override def resourceTypes: ResourceTypeRepository[IO] = resourceTypeRepo

  override def run[A](fa: IO[A]): A = runWithPostgres(fa)
