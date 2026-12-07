package org.aulune.rajtigo
package adapters
package role


import domain.permission.Permission
import domain.resource.ResourceType
import domain.role.Role
import domain.role.RoleRepository
import domain.role.RoleRepositorySuite
import domain.Description
import cats.effect.IO
import cats.syntax.all.given
import org.aulune.commons.testing.PostgresTestContainer
import org.aulune.rajtigo.adapters.permission.PostgresPermissionRepository
import org.aulune.rajtigo.adapters.resource.PostgresResourceTypeRepository


/** Runs the shared domain contract against [[PostgresRoleRepository]]. */
final class PostgresRoleRepositoryTest
    extends RoleRepositorySuite[IO]
    with PostgresTestContainer:
  override def fixture: IO[Fixture] =
    for
      transactor <- testTransactor
      roleRepository <- PostgresRoleRepository.build[IO](transactor)
      permissions <- PostgresPermissionRepository.build[IO](transactor)
      resourceTypes <- PostgresResourceTypeRepository.build[IO](transactor)
    yield new Fixture:
      override def repository: RoleRepository[IO] = roleRepository

      override def prepare(role: Role): IO[Unit] =
        for
          _ <- role.permissions.toList.traverse_ { id =>
            permissions
              .persist(
                Permission.unsafe(
                  namespace = id.namespace,
                  name = id.name,
                  description =
                    Description.unsafe("Repository test permission."),
                  resourceTypes = Set.empty,
                ),
              )
              .void
          }
          _ <- role.resourceTypes.toList.traverse_ { id =>
            resourceTypes
              .persist(
                ResourceType.unsafe(
                  namespace = id.namespace,
                  name = id.name,
                  description =
                    Description.unsafe("Repository test resource type."),
                ),
              )
              .void
          }
        yield ()

  override def run[A](fa: IO[A]): A = runWithPostgres(fa)
