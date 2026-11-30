package org.aulune.rajtigo
package api
package resource


import application.resource.CreateResourceTypeRequest
import application.resource.ResourceTypeResource

import sttp.tapir.Schema


/** [[Schema]] instances for [[ResourceTypeController]]. */
private[resource] object TapirSchemas:
  given Schema[CreateResourceTypeRequest] = Schema.derived
  given Schema[ResourceTypeResource] = Schema.derived
