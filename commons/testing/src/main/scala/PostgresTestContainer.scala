package org.aulune.commons
package testing


import cats.effect.IO
import cats.effect.unsafe.implicits.global
import cats.syntax.all.given
import com.dimafeng.testcontainers.PostgreSQLContainer
import com.dimafeng.testcontainers.scalatest.TestContainerForEach
import com.zaxxer.hikari.HikariConfig
import doobie.hikari.HikariTransactor
import doobie.util.transactor.Transactor
import org.aulune.rajtigo.migrations.Migrations
import org.scalatest.Assertion
import org.scalatest.Suite
import org.testcontainers.utility.DockerImageName


/** Provides a real, disposable PostgreSQL instance for tests via
 *  Testcontainers.
 */
trait PostgresTestContainer extends TestContainerForEach:
  self: Suite =>

  override val containerDef: PostgreSQLContainer.Def = PostgreSQLContainer.Def(
    dockerImageName = DockerImageName.parse("postgres:17-alpine"),
  )

  private type Init[A] = Transactor[IO] => IO[A]
  private type TestCase[A] = A => IO[Assertion]

  private val changelogPath = "db/changelog/db.changelog-master.xml"

  @volatile private var activeTransactor: Option[Transactor[IO]] = None

  /** Returns the transactor for the current test container. */
  protected final def testTransactor: IO[Transactor[IO]] = IO.defer {
    activeTransactor match
      case Some(transactor) => IO.pure(transactor)
      case None             => IO.raiseError(
          new IllegalStateException("No PostgreSQL test is currently running."),
        )
  }

  /** Runs an effect while exposing the current test container's transactor.
   *  This lets suites defined in another module share one PostgreSQL setup per
   *  test while keeping their repository fixture API unchanged.
   */
  protected final def runWithPostgres[A](fa: IO[A]): A = withTransactor {
    transactor =>
      IO.delay { activeTransactor = Some(transactor) } *> fa.guarantee(
        IO.delay { activeTransactor = None },
      )
  }.unsafeRunSync()

  /** Runs an action against a fresh migrated PostgreSQL container.
   *  @param action action that uses the container's transactor.
   */
  protected def withTransactor[A](
      action: Transactor[IO] => IO[A],
  ): IO[A] = withContainers { container =>
    val config = new HikariConfig()
    config.setDriverClassName(container.driverClassName)
    config.setJdbcUrl(container.jdbcUrl)
    config.setUsername(container.username)
    config.setPassword(container.password)
    config.setMaximumPoolSize(1)
    val transactor = HikariTransactor.fromHikariConfig[IO](config, None)

    for
      _ <- Migrations.run[IO](
        container.jdbcUrl,
        container.username,
        container.password,
        changelogPath,
      )
      result <- transactor.use(action)
    yield result
  }
