package org.aulune.rajtigo
package adapters


import cats.effect.IO
import cats.effect.testing.scalatest.AsyncIOSpec
import io.circe.Encoder
import io.circe.syntax.given
import org.scalatest.freespec.AsyncFreeSpec
import org.scalatest.matchers.should.Matchers
import pdi.jwt.JwtAlgorithm
import pdi.jwt.JwtCirce

import java.security.KeyPairGenerator
import java.security.interfaces.ECPrivateKey
import java.security.interfaces.ECPublicKey
import java.security.spec.ECGenParameterSpec
import java.util.Base64
import java.util.UUID


/** Tests for [[JwtAccessTokenVerifier]]. */
final class JwtAccessTokenVerifierTest
    extends AsyncFreeSpec
    with AsyncIOSpec
    with Matchers:

  private val issuer = "autentigo"
  private val userId = UUID.fromString("00000000-0000-0000-0000-000000000001")

  private def stand(
      testCase: (JwtAccessTokenVerifier[IO], ECPrivateKey) => IO[
        org.scalatest.compatible.Assertion,
      ],
  ): IO[org.scalatest.compatible.Assertion] =
    val (privateKey, publicKey) = generateKeyPair()
    val encoded = Base64.getEncoder.encodeToString(publicKey.getEncoded)
    val pem =
      PemKey(s"-----BEGIN PUBLIC KEY-----\n$encoded\n-----END PUBLIC KEY-----")
    JwtAccessTokenVerifier.build[IO](issuer, pem).flatMap { verifier =>
      testCase(verifier, privateKey)
    }

  "JwtAccessTokenVerifier" - {
    "should " - {
      "decode a token signed by the matching private key" in stand {
        (verifier, privateKey) =>
          val token =
            signToken(privateKey, iss = issuer, sub = userId, exp = future)
          for result <- verifier.decode(token)
          yield result.map(_.toString) shouldBe Some(userId.toString)
      }

      "reject a token signed by a different key" in stand { (verifier, _) =>
        val (otherPrivateKey, _) = generateKeyPair()
        val token =
          signToken(otherPrivateKey, iss = issuer, sub = userId, exp = future)
        for result <- verifier.decode(token)
        yield result shouldBe None
      }

      "reject an expired token" in stand { (verifier, privateKey) =>
        val token =
          signToken(privateKey, iss = issuer, sub = userId, exp = past)
        for result <- verifier.decode(token)
        yield result shouldBe None
      }

      "reject a token with the wrong issuer" in stand {
        (verifier, privateKey) =>
          val token = signToken(
            privateKey,
            iss = "someone-else",
            sub = userId,
            exp = future,
          )
          for result <- verifier.decode(token)
          yield result shouldBe None
      }

      "reject garbage" in stand { (verifier, _) =>
        for result <- verifier.decode("not-a-token")
        yield result shouldBe None
      }
    }
  }

  private def future: Long = System.currentTimeMillis() / 1000 + 3600
  private def past: Long = System.currentTimeMillis() / 1000 - 3600

  private def signToken(
      privateKey: ECPrivateKey,
      iss: String,
      sub: UUID,
      exp: Long,
  ): String =
    val payload =
      TestPayload(iss = iss, sub = sub.toString, exp = exp, iat = exp - 3600)
    JwtCirce.encode(payload.asJson, privateKey, JwtAlgorithm.ES256)

  private def generateKeyPair(): (ECPrivateKey, ECPublicKey) =
    val generator = KeyPairGenerator.getInstance("EC")
    generator.initialize(new ECGenParameterSpec("secp256r1"))
    val pair = generator.generateKeyPair()
    (
      pair.getPrivate.asInstanceOf[ECPrivateKey],
      pair.getPublic.asInstanceOf[ECPublicKey],
    )

  private case class TestPayload(iss: String, sub: String, exp: Long, iat: Long)
  private given Encoder[TestPayload] = Encoder.derived
