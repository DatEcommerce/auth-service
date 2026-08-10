# Auth Service

Authentication and registration service for the ecommerce system. It delegates identity management to Keycloak, validates JWT access tokens, persists a local user record, and publishes newly registered users to Kafka for downstream synchronization.

## Technology

- Java 17 and Spring Boot 3.5
- Spring Security OAuth2 Resource Server
- Keycloak Admin and OpenID Connect APIs
- MySQL with Spring Data JPA
- Kafka, Avro, and Confluent Schema Registry

## Local dependencies

| Dependency | Default address | Purpose |
| --- | --- | --- |
| Keycloak | `http://localhost:8000` | Login, registration, roles, and JWT issuer |
| MySQL | `localhost:3307/db_user` | Local user data |
| Kafka | `localhost:9092` | Registration events |
| Schema Registry | `http://localhost:8081` | Avro schemas |

The included `docker-compose.yml` starts Keycloak and Zipkin. MySQL, Kafka, and Schema Registry must be started separately; the gateway compose file provides a shared development stack for those dependencies.

## Configuration

The application listens on port `8082`. The main settings are in `src/main/resources/application.yaml`.

| Variable | Required | Description |
| --- | --- | --- |
| `KEYCLOAK_CLIENT_ID` | No | Keycloak client ID; defaults to `ecommerce` |
| `KEYCLOAK_CLIENT_SECRET` | Recommended | Confidential-client secret; always override the development default outside local development |

Keycloak must contain:

1. A `dat-microservices` realm.
2. A confidential `ecommerce` client with service accounts enabled.
3. Client roles named `user` and `admin`.
4. Service-account permissions that allow the application to create users and assign roles through the Admin API.

## Run locally

```powershell
docker compose up -d
$env:KEYCLOAK_CLIENT_ID = "ecommerce"
$env:KEYCLOAK_CLIENT_SECRET = "your-client-secret"
mvn spring-boot:run
```

Run tests with:

```powershell
mvn test
```

## HTTP API

| Method | Path | Authentication | Description |
| --- | --- | --- | --- |
| `POST` | `/api/v1/auth/register` | Public | Create a Keycloak user and publish a registration event |
| `POST` | `/api/v1/auth/login` | Public | Exchange username/password credentials for access and refresh tokens |
| `GET` | `/test` | Bearer token | Return the authenticated subject |
| `GET` | `/user` | `user` role | Test user-role authorization |
| `GET` | `/admin` | `admin` role | Test admin-role authorization |

Login and registration accept the same body:

```json
{
  "username": "alice",
  "password": "change-me"
}
```

Example:

```powershell
curl.exe -X POST http://localhost:8082/api/v1/auth/login `
  -H "Content-Type: application/json" `
  -d '{"username":"alice","password":"change-me"}'
```

## Messaging

Successful registration publishes an Avro `RegisterResponse` to `register-topic`, keyed by user ID. The user service consumes this topic to create its local user projection.

## Authentication flows

### Registration

![Registration flow](src/main/resources/static/register-flow.jpg)

### Login

![Login flow](src/main/resources/static/login-flow.jpg)

## Integration note

The gateway currently forwards `/api/v1/auth/**` to port `8081`, while this service defaults to `8082`. Align the gateway route or this service's `server.port` before running requests through the gateway. Port `8081` is also used by the development Schema Registry.
