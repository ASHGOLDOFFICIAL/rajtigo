package org.aulune.rajtigo
package adapters
package permission


import domain.grant.GrantRepository
import domain.permission.PermissionRepository
import domain.permission.PermissionRepositorySuite
import domain.resource.ResourceTypeRepository
import domain.role.RoleRepository
import cats.effect.IO
import org.aulune.commons.testing.PostgresTestContainer


/** Runs the shared domain contract against [[PostgresPermissionRepository]]. */
final class PostgresPermissionRepositoryTest
    extends PermissionRepositorySuite[IO]
    with PostgresTestContainer:
  override def fixture: IO[Fixture] =
    for
      transactor <- testTransactor
      roleRepo <- org.aulune.rajtigo.adapters.role.PostgresRoleRepository
        .build[IO](transactor)
      resourceTypeRepo <-
        org.aulune.rajtigo.adapters.resource.PostgresResourceTypeRepository
          .build[IO](transactor)
      grantRepo <- org.aulune.rajtigo.adapters.grant.PostgresGrantRepository
        .build[IO](transactor, roleRepo)
      permissionRepo <- PostgresPermissionRepository.build[IO](transactor)
    yield new Fixture:
      override def permissions: PermissionRepository[IO] = permissionRepo
      override def roles: RoleRepository[IO] = roleRepo
      override def grants: GrantRepository[IO] = grantRepo
      override def resourceTypes: ResourceTypeRepository[IO] = resourceTypeRepo

  override def run[A](fa: IO[A]): A = runWithPostgres(fa)
