package org.aulune.rajtigo
package api
package grant


import application.grant.CheckPermissionRequest
import application.grant.CheckPermissionResponse
import application.grant.CreateGrantRequest
import application.grant.GrantResource
import application.grant.GrantService

import cats.effect.IO
import cats.effect.testing.scalatest.AsyncIOSpec
import org.aulune.commons.errors.ErrorResponse
import org.http4s.Header
import org.http4s.Method
import org.http4s.Request
import org.http4s.Status
import org.http4s.Uri
import org.scalatest.GivenWhenThen
import org.scalatest.flatspec.AsyncFlatSpec
import org.typelevel.ci.CIString
import sttp.tapir.server.http4s.Http4sServerInterpreter


final class GrantControllerTest
    extends AsyncFlatSpec
    with AsyncIOSpec
    with GivenWhenThen:
  private val userId = "00000000-0000-0000-0000-000000000001"

  private val service = new GrantService[IO]:
    def create(
        request: CreateGrantRequest,
        accessToken: String,
    ): IO[Either[ErrorResponse, GrantResource]] =
      IO.raiseError(new AssertionError("Unexpected create"))

    def get(
        grant: String,
        accessToken: String,
    ): IO[Either[ErrorResponse, GrantResource]] =
      IO.raiseError(new AssertionError("Unexpected get"))

    def delete(
        grant: String,
        accessToken: String,
    ): IO[Either[ErrorResponse, Unit]] =
      IO.raiseError(new AssertionError("Unexpected delete"))

    def checkPermission(
        user: String,
        request: CheckPermissionRequest,
        accessToken: String,
    ): IO[Either[ErrorResponse, CheckPermissionResponse]] = IO {
      Predef.assert(user == userId, s"Expected $userId, received $user")
      Right(CheckPermissionResponse(user, request.permission, None, true))
    }

  private val controller = new GrantController[IO](service)
  private val app = Http4sServerInterpreter[IO]()
    .toRoutes(controller.endpoints)
    .orNotFound

  private def request(segment: String): Request[IO] =
    Request[IO](Method.POST, Uri.unsafeFromString(s"/users/$segment"))
      .withEntity("""{"permission":"example.read"}""")
      .putHeaders(
        Header.Raw(CIString("Content-Type"), "application/json"),
        Header.Raw(CIString("Authorization"), "Bearer example"),
      )

  behavior of "checkPermission"

  it should "pass the user ID without the method suffix" in {
    Given("a request with a user ID and the checkPermission suffix")
    val checkPermission = request(s"$userId:checkPermission")

    When("the controller handles the request")
    app.run(checkPermission).asserting { response =>
      Then("the service receives the user ID alone and the response is OK")
      assert(response.status == Status.Ok)
    }
  }

  it should "reject a missing or different method suffix" in {
    Given("a bare user path and a user path with a different method suffix")
    val bareUser = request(userId)
    val otherMethod = request(s"$userId:otherMethod")

    When("the controller handles both requests")
    for
      bare <- app.run(bareUser)
      other <- app.run(otherMethod)
    yield
      Then("both requests return Not Found")
      val _ = assert(bare.status == Status.NotFound)
      assert(other.status == Status.NotFound)
  }
