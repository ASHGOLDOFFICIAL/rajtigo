package org.aulune.rajtigo
package domain
package grant


import resource.Resource
import resource.ResourceId
import resource.ResourceTypeId
import resource.ResourceTypeName
import role.RoleId
import role.RoleName

import org.scalatest.GivenWhenThen
import org.scalatest.flatspec.AnyFlatSpec
import org.scalatest.matchers.should.Matchers


/** Tests for [[GrantId]]. */
final class GrantIdTest extends AnyFlatSpec with Matchers with GivenWhenThen:

  private def resource(
      namespace: String,
      typeName: String,
      id: String,
  ): Resource = Resource(
    resourceType = ResourceTypeId(
      namespace = Namespace.unsafe(namespace),
      name = ResourceTypeName.unsafe(typeName),
    ),
    resourceId = ResourceId.unsafe(id),
  )

  private def globalGrantId(
      user: String,
      namespace: String,
      roleName: String,
  ): GrantId = GrantId(
    user = UserId(user),
    role = RoleId(
      namespace = Namespace.unsafe(namespace),
      name = RoleName.unsafe(roleName),
    ),
  )

  private def scopedGrantId(
      user: String,
      namespace: String,
      roleName: String,
      resource: Resource,
  ): GrantId = globalGrantId(user, namespace, roleName)
    .copy(resource = Some(resource))

  behavior of "encoded"

  it should "encode a global grant ID" in {
    Given("a global grant ID")
    val grantId =
      globalGrantId(user = "alice", namespace = "rajtigo", roleName = "admin")

    When("encoding it")
    val encoded = grantId.encoded

    Then("the result is the role ID, empty resource slots, and the user")
    encoded shouldBe "rajtigo.admin~~~alice"
  }

  it should "encode a resource-scoped grant" in {
    Given("a resource-scoped grant ID")
    val ref = resource(
      namespace = "kuirlibro",
      typeName = "recipe",
      id = "recipe_one",
    )
    val grantId = scopedGrantId(
      user = "alice",
      namespace = "kuirlibro",
      roleName = "recipe_editor",
      resource = ref,
    )

    When("encoding it")
    val encoded = grantId.encoded

    Then(
      "the result chains the role, resource type name, resource ID, " +
        "and user with `~`",
    )
    encoded shouldBe "kuirlibro.recipe_editor~recipe~recipe_one~alice"
  }

  behavior of "decode"

  it should "decode a global grant ID" in {
    Given("an encoded global grant ID")
    val id = "kuirlibro.recipe_editor~~~alice"

    When("decoding it")
    val decoded = GrantId.decode(id)

    Then("the role ID and user are recovered")
    val _ = decoded shouldBe Some(
      globalGrantId(
        user = "alice",
        namespace = "kuirlibro",
        roleName = "recipe_editor",
      ),
    )

    And("no resource is present")
    decoded.flatMap(_.resource) shouldBe None
  }

  it should "decode a resource-scoped grant ID" in {
    Given("an encoded resource-scoped grant ID")
    val id = "kuirlibro.recipe_editor~recipe~recipe_one~alice"

    When("decoding it")
    val decoded = GrantId.decode(id)

    Then("the role ID, resource reference, and user are recovered")
    val ref = resource(
      namespace = "kuirlibro",
      typeName = "recipe",
      id = "recipe_one",
    )
    decoded shouldBe Some(
      scopedGrantId(
        user = "alice",
        namespace = "kuirlibro",
        roleName = "recipe_editor",
        resource = ref,
      ),
    )
  }

  for id <- Seq("recipe_one", "recipe-42", "42") do
    it should s"round-trip a grant scoped to resource $id" in {
      Given("a resource-scoped grant ID")
      val ref = resource(
        namespace = "kuirlibro",
        typeName = "recipe",
        id = id,
      )
      val original = scopedGrantId(
        user = "alice",
        namespace = "kuirlibro",
        roleName = "recipe_editor",
        resource = ref,
      )

      When("encoding then decoding it")
      val decoded = GrantId.decode(original.encoded)

      Then("the original components are recovered")
      decoded shouldBe Some(original)
    }

  it should "round-trip a grant ID whose user contains the separator" in {
    Given("a global grant ID whose user id contains `~`")
    val original = globalGrantId(
      user = "alice~bob",
      namespace = "rajtigo",
      roleName = "admin",
    )

    When("encoding then decoding it")
    val decoded = GrantId.decode(original.encoded)

    Then("the full user id is recovered, unaffected by the embedded `~`")
    decoded shouldBe Some(original)
  }

  it should "fail to decode when the role part has no `.`" in {
    Given("an ID whose role part isn't formatted `{namespace}.{name}`")
    val id = "kuirlibro~~~alice"

    When("decoding it")
    val decoded = GrantId.decode(id)

    Then("decoding fails")
    decoded shouldBe None
  }

  it should "fail to decode when the resource type name is invalid" in {
    Given("an ID whose resource type part isn't a valid resource type name")
    val id = "kuirlibro.recipe_editor~Recipe~recipe_one~alice"

    When("decoding it")
    val decoded = GrantId.decode(id)

    Then("decoding fails")
    decoded shouldBe None
  }

  it should "fail to decode an empty string" in {
    Given("an empty ID")
    val id = ""

    When("decoding it")
    val decoded = GrantId.decode(id)

    Then("decoding fails")
    decoded shouldBe None
  }
