package org.aulune.rajtigo
package application
package grant


/** Reference to a concrete resource instance a role grant is scoped to.
 *  @param resourceType type of the referenced resource, formatted
 *    `{namespace}.{name}`.
 *  @param resourceId id of the referenced resource.
 */
final case class ResourceReference(
    resourceType: String,
    resourceId: String,
)
