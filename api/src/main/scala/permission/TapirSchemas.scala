package org.aulune.rajtigo
package api
package permission


import application.permission.CreatePermissionRequest
import application.permission.PermissionResource

import sttp.tapir.Schema


/** [[Schema]] instances for [[PermissionController]]. */
private[permission] object TapirSchemas:
  given Schema[CreatePermissionRequest] = Schema.derived
  given Schema[PermissionResource] = Schema.derived
