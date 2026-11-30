package org.aulune.rajtigo
package api
package role


import application.role.CreateRoleRequest
import application.role.RoleResource

import sttp.tapir.Schema


/** [[Schema]] instances for [[RoleController]]. */
private[role] object TapirSchemas:
  given Schema[CreateRoleRequest] = Schema.derived
  given Schema[RoleResource] = Schema.derived
