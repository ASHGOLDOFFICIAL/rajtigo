# rajtigo

Standalone authorization microservice.

## About

Manages fine-grained, non-role-based permissions: opaque `(namespace, name)` pairs that can be registered and granted
to users, plus a config-driven admin permission that overrides any check. Callers authenticate by forwarding an
access token minted by autentigo, verified here against autentigo's public key — rajtigo never holds a signing
secret.

## Deployment

Enter the dev shell (provides `just`, `sbt`, `podman`/`podman-compose`):

```shell
nix develop
```

Then run the service locally:

```shell
cp .env.example .env  # fill in secrets
just up
```

To bootstrap the very first admin (there's no way to grant permissions over HTTP until someone holds the admin
permission), grant it directly via the CLI, which writes straight to the database:

```shell
just grant-admin <user-uuid>
```

## Configuration

Environment variables (see `src/main/resources/reference.conf`):

| Variable                     | Description                                                    |
|-------------------------------|------------------------------------------------------------------|
| `APP_PORT`                    | Port the service listens on.                                    |
| `POSTGRES_URL`                | JDBC URL for PostgreSQL.                                        |
| `POSTGRES_USER`               | PostgreSQL user.                                                |
| `POSTGRES_PASSWORD`           | PostgreSQL password.                                            |
| `JWT_ISSUER`                  | Expected `iss` claim on access tokens (autentigo's issuer).     |
| `JWT_PUBLIC_KEY_PEM`          | PEM-encoded EC public key autentigo signs access tokens with.   |
| `ADMIN_PERMISSION_NAMESPACE`  | Namespace of the permission that overrides any other check.     |
| `ADMIN_PERMISSION_NAME`       | Name of the permission that overrides any other check.          |
