# Atlas Bank

API REST de un banco ficticio, construida como proyecto de práctica de **patrones de arquitectura** con Spring Boot: Arquitectura Hexagonal, Domain-Driven Design, CQRS liviano y patrones de diseño clásicos (Strategy, Template Method, Decorator, Facade, State, Factory).

---

## Stack

| | |
|---|---|
| Lenguaje | Java 21 |
| Framework | Spring Boot 4.1.3 (Web MVC, Data JPA, Validation, Cache, Actuator) |
| Seguridad | Spring Security como OAuth2 Resource Server (JWT de Keycloak) |
| Base de datos | H2 en memoria (`ddl-auto: create-drop`) |
| Mapeo | MapStruct + Lombok |
| Documentación API | springdoc-openapi (Swagger UI) |
| Build | Maven (wrapper incluido) |

---

## Arquitectura

```
infrastructure  ──►  application  ──►  domain
```

```
src/main/java/com/atlas/bank/atlas_bank/
├── domain/            Modelo de negocio puro: Account, Transaction, Customer, Money,
│                      estados, validadores, calculadoras de comisión, eventos
├── application/
│   ├── command/       Comandos (lado de escritura)
│   ├── query/         Queries y read models (lado de lectura)
│   ├── facade/        Consultas compuestas (AccountDashboardFacade)
│   ├── port/in/       Casos de uso que ofrece la aplicación
│   ├── port/out/      Lo que la aplicación necesita (repositorios, antifraude)
│   └── service/       Implementación de los casos de uso
└── infrastructure/
    ├── adapter/in/rest/   Controllers, DTOs, mappers y validaciones HTTP
    ├── adapter/out/       Persistencia JPA y servicio antifraude externo
    ├── adapter/listener/  Listeners de eventos de dominio
    └── config/            Seguridad, caché, beans del dominio, manejo de errores
```

Documentación detallada en [`docs/`](docs):

| Guía | Contenido |
|---|---|
| [Arquitectura Hexagonal](docs/arquitectura-hexagonal.md) | Capas, puertos y adaptadores, recorrido de una petición, dónde va cada pieza |
| [Domain-Driven Design](docs/domain-driven-design.md) | Bounded contexts, agregados, value objects, lenguaje ubicuo |
| [CQRS liviano](docs/cqrs-liviano.md) | Comandos, queries, read models y la fachada del dashboard |
| [ArchUnit y Testing de Dominio Puro](docs/archunit-testing-dominio-puro.md) | Reglas de arquitectura automatizadas y pruebas del dominio sin Spring |

---

## Puesta en marcha

### Requisitos

- JDK 21
- Docker (solo para levantar Keycloak)

### 1. Levantar Keycloak

```bash
docker compose -f docs/deployment/docker-compose.yml up -d
```

Levanta Keycloak 26 en `http://localhost:8181` (consola de administración: `admin` / `admin`) con su propia base PostgreSQL en el puerto `5433`.

> El `docker-compose.yml` monta los datos de PostgreSQL en `/opt/lab/keycloak/postgres`. Ajusta esa ruta si no existe en tu máquina.

En la consola de Keycloak:

1. Crea el realm **`atlas-bank`** (la app valida tokens contra `http://localhost:8181/realms/atlas-bank`).
2. Crea los roles de realm **`ROLE_ADMIN`** y **`ROLE_USER`**. El convertidor JWT toma los roles de `realm_access.roles` **tal cual**, sin añadir el prefijo `ROLE_`, y Spring Security lo exige para `hasRole(...)`.
3. Crea un cliente y usuarios, y asígnales los roles.

### 2. Ejecutar la aplicación

```bash
./mvnw spring-boot:run
```

La app arranca en `http://localhost:8080` con el perfil `dev` activo.

### 3. Obtener un token y llamar a la API

```bash
TOKEN=$(curl -s -X POST http://localhost:8181/realms/atlas-bank/protocol/openid-connect/token \
  -d grant_type=password -d client_id=<cliente> -d username=<usuario> -d password=<password> \
  | jq -r .access_token)

curl -H "Authorization: Bearer $TOKEN" http://localhost:8080/api/v1/accounts
```

(El flujo `password` requiere habilitar *Direct access grants* en el cliente.)

---

## Endpoints

| Método | Ruta | Rol | Descripción |
|---|---|---|---|
| `POST` | `/api/v1/accounts` | `ADMIN` | Crear cuenta |
| `GET` | `/api/v1/accounts` | `ADMIN` | Listar cuentas |
| `GET` | `/api/v1/accounts/{id}` | `USER`, `ADMIN` | Consultar una cuenta |
| `GET` | `/api/v1/accounts/{id}/dashboard` | cualquier usuario autenticado | Cuenta + movimientos (read model) |
| `POST` | `/api/v1/transactions/transfer` | `USER`, `ADMIN` | Transferir dinero entre cuentas |
| `GET` | `/api/v1/transactions/{id}/transactions` | `USER`, `ADMIN` | Movimientos de la cuenta `{id}` |

Ejemplos de cuerpo:

```json
// POST /api/v1/accounts
{
  "accountNumber": "ACC-0001",
  "ownerName": "Ana López",
  "email": "ana@example.com",
  "type": "CHECKING",
  "balance": 1000.00
}

// POST /api/v1/transactions/transfer
{
  "fromAccountId": 1,
  "toAccountId": 2,
  "amount": 250.00
}
```

### Herramientas de desarrollo (perfil `dev`, sin autenticación)

| Herramienta | URL |
|---|---|
| Swagger UI | http://localhost:8080/swagger-ui.html |
| OpenAPI JSON | http://localhost:8080/v3/api-docs |
| Actuator | http://localhost:8080/actuator |
| Consola H2 | http://localhost:8080/h2-console (JDBC URL `jdbc:h2:mem:atlasbank`, usuario `sa`, sin contraseña) |

Fuera del perfil `dev` solo `/actuator/health` queda público.

---

## Configuración

| Propiedad | Valor por defecto | Para qué sirve |
|---|---|---|
| `spring.profiles.active` | `dev` | Abre Swagger, Actuator y la consola H2 |
| `spring.security.oauth2.resourceserver.jwt.issuer-uri` | `http://localhost:8181/realms/atlas-bank` | Emisor de los JWT |
| `atlas.account.cache.enabled` | (no definida, desactivada) | Activa `CachedAccountService`, el decorador de caché manual. Ver los pendientes en `docs/arquitectura-hexagonal.md` antes de activarla |

---

## Tests

```bash
./mvnw test
```
