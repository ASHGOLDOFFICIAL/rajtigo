package org.aulune.rajtigo
package api
package grant


import application.grant.CheckPermissionRequest
import application.grant.CheckPermissionResponse
import application.grant.CreateGrantRequest
import application.grant.ResourceReference
import application.grant.GrantResource

import sttp.tapir.Schema


private[grant] object TapirSchemas:
  given Schema[ResourceReference] = Schema.derived
  given Schema[CreateGrantRequest] = Schema.derived
  given Schema[GrantResource] = Schema.derived
  given Schema[CheckPermissionRequest] = Schema.derived
  given Schema[CheckPermissionResponse] = Schema.derived
