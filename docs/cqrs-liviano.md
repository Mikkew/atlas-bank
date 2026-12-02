# CQRS liviano en Atlas Bank

Guía de referencia para entender cómo se separan las **escrituras** (comandos) de las **lecturas** (consultas) en este proyecto, y qué va en cada lado.

---

## Índice

1. [¿Qué es CQRS?](#1-qué-es-cqrs)
2. [¿Por qué "liviano"?](#2-por-qué-liviano)
3. [Vista general](#3-vista-general)
4. [Dónde vive cada pieza](#4-dónde-vive-cada-pieza)
5. [El lado de escritura: comandos](#5-el-lado-de-escritura-comandos)
6. [El lado de lectura: queries y read models](#6-el-lado-de-lectura-queries-y-read-models)
7. [La fachada del dashboard](#7-la-fachada-del-dashboard)
8. [Recorrido de dos peticiones](#8-recorrido-de-dos-peticiones)
9. [Cómo agregar un nuevo comando o consulta](#9-cómo-agregar-un-nuevo-comando-o-consulta)
10. [Decisiones pragmáticas y pendientes](#10-decisiones-pragmáticas-y-pendientes)

---

## 1. ¿Qué es CQRS?

**Command Query Responsibility Segregation** (Greg Young, a partir del principio CQS de Bertrand Meyer).

La idea central:

> **Las operaciones que cambian el estado y las que lo leen tienen necesidades distintas, así que se modelan por separado.**

| | Comando (*Command*) | Consulta (*Query*) |
|---|---|---|
| Intención | **Cambiar** algo: "crea una cuenta", "transfiere dinero" | **Preguntar** algo: "dame el estado de cuenta" |
| Efectos secundarios | Sí: escribe en la BD, publica eventos | No: solo lee |
| Reglas de negocio | Todas: validaciones, invariantes, comisiones | Ninguna |
| Modelo que usa | El **modelo de dominio** (`Account`, `Transaction`) | Un **read model** plano, hecho a la medida de quien lo consume |
| Nombre | Verbo en imperativo: `TransferMoneyCommand` | Sustantivo / pregunta: `GetAccountStatementQuery` |

**¿Qué se gana?**

- El dominio deja de cargar con campos y formatos que solo sirven para pantallas.
- Las lecturas se pueden optimizar (proyecciones, caché, réplicas) sin tocar las reglas de negocio.
- Cada caso de uso dice explícitamente si **muta** o **consulta**.

---

## 2. ¿Por qué "liviano"?

CQRS tiene niveles. Este proyecto implementa el primero:

| Nivel | Qué separa | ¿En Atlas Bank? |
|---|---|---|
| **1. Liviano** | Objetos de entrada (comandos / queries), servicios y modelos de salida (read models). **Misma base de datos**. | ✅ Sí |
| 2. Modelos de lectura propios | Tablas o vistas desnormalizadas para lectura, actualizadas por eventos | ❌ No |
| 3. Bases separadas + Event Sourcing | Almacén de escritura basado en eventos y uno o varios de lectura, con consistencia eventual | ❌ No |

Lo que **sí** se separó:

- Los datos de entrada de cada escritura viajan en un **comando** (`record` inmutable), no en parámetros sueltos ni en DTOs REST.
- Las lecturas reciben una **query** y devuelven un **read model**, no entidades del dominio.
- Hay un servicio dedicado a lecturas (`TransactionQueryService`) distinto del de escritura (`TransferService`).

Lo que **no** se separó:

- Ambos lados leen y escriben en **las mismas tablas**, a través del mismo `TransactionRepositoryPort`.
- La consulta reconstruye objetos `Transaction` del dominio y luego los aplana a `TransactionReadModel`.

Es un punto de partida razonable: da casi todo el beneficio de diseño sin el costo operativo de sincronizar dos bases.

---

## 3. Vista general

```mermaid
flowchart LR
    subgraph REST["infrastructure / adapter / in / rest"]
        AC[AccountController]
        TC[TransactionController]
    end

    subgraph APP["application"]
        direction TB
        subgraph W["Escritura"]
            CAC[CreateAccountCommand]
            TMC[TransferMoneyCommand]
            CAU([CreateAccountUseCase])
            TMU([TransferMoneyUseCase])
            AS[AccountService]
            TS[TransferService]
        end
        subgraph R["Lectura"]
            GASQ[GetAccountStatementQuery]
            GTU([GetTransactionByAccountUseCase])
            TQS[TransactionQueryService]
            TRM[TransactionReadModel]
            DRM[DashboardReadModel]
            ADF[AccountDashboardFacade]
        end
    end

    subgraph OUT["port / out"]
        ARP([AccountRepositoryPort])
        TRP([TransactionRepositoryPort])
    end

    AC -- POST /accounts --> CAU
    TC -- POST /transfer --> TMU
    CAU -.impl.- AS
    TMU -.impl.- TS
    AS --> ARP
    TS --> ARP
    TS --> TRP

    TC -- GET /{id}/transactions --> GTU
    AC -- GET /{id}/dashboard --> ADF
    ADF --> GTU
    GTU -.impl.- TQS
    TQS --> TRP
    TQS --> TRM
    ADF --> DRM
```

Los dos lados terminan en los **mismos puertos de salida**: eso es lo que lo hace "liviano".

---

## 4. Dónde vive cada pieza

```
application/
├── command/                         ← Lado de ESCRITURA: datos de entrada
│   ├── CreateAccountCommand.java
│   └── TransferMoneyCommand.java
├── query/                           ← Lado de LECTURA: entrada y salida
│   ├── GetAccountStatementQuery.java    (entrada)
│   ├── TransactionReadModel.java        (salida)
│   └── DashboardReadModel.java          (salida compuesta)
├── facade/
│   └── AccountDashboardFacade.java  ← Compone varias lecturas en una
├── port/in/
│   ├── CreateAccountUseCase.java        (comando)
│   ├── TransferMoneyUseCase.java        (comando)
│   ├── GetTransactionByAccountUseCase.java (query)
│   ├── GetAccountUseCase.java           (lectura, aún sin query/read model)
│   └── ListAccountsUseCase.java         (lectura, aún sin query/read model)
└── service/
    ├── account/AccountService.java          (escritura + lecturas de cuenta)
    ├── transaction/TransferService.java     (escritura)
    └── transaction/TransactionQueryService.java (lectura)
```

**¿Por qué en `application` y no en `infrastructure`?** Comandos, queries y read models son el **contrato de los casos de uso**. Si vivieran en el adaptador REST, un job batch o un consumidor de mensajes no podrían reutilizarlos sin depender de HTTP. Por la misma razón `AccountDashboardFacade` se movió desde `infrastructure/adapter/in/rest/facade` a `application/facade`, y `DashboardResponse` (DTO REST) se reemplazó por `DashboardReadModel`.

---

## 5. El lado de escritura: comandos

Un comando es un `record` inmutable con **exactamente los datos que el caso de uso necesita** para mutar el estado. No tiene lógica de negocio ni anotaciones de validación HTTP.

### 5.1 `TransferMoneyCommand`

```java
@Builder
public record TransferMoneyCommand(
        Long fromId,
        Long toId,
        BigDecimal amount
) { }
```

El puerto de entrada lo recibe como único parámetro:

```java
public interface TransferMoneyUseCase {
    Transaction transfer(TransferMoneyCommand command);
}
```

**Antes** el método recibía `(Long fromId, Long toId, BigDecimal amount)`. Con el comando:

- Agregar un campo (por ejemplo `concept` o `idempotencyKey`) no rompe la firma de todos los implementadores y decoradores.
- El nombre del tipo documenta la intención.
- Es trivial serializarlo si mañana el comando llega por una cola de mensajes.

El controller traduce el DTO HTTP al comando:

```java
@PostMapping("/transfer")
public ResponseEntity<TransactionResponse> transfer(@Valid @RequestBody TransferRequest request) {
    final Transaction transaction = transferMoneyUseCase.transfer(TransferMoneyCommand.builder()
            .fromId(request.getFromAccountId())
            .toId(request.getToAccountId())
            .amount(request.getAmount())
            .build());
    return ResponseEntity.ok(transactionMapper.toResponse(transaction));
}
```

`TransferService` es quien aplica todas las reglas: busca las cuentas, ejecuta validadores, calcula la comisión con la estrategia correspondiente y persiste (vía el *Template Method* de `TransactionProcessor`).

### 5.2 `CreateAccountCommand`

```java
@Builder
public record CreateAccountCommand(
        String accountNumber,
        String ownerName,
        String email,
        AccountType type,
        BigDecimal balance
) { ... }
```

Lo consume `CreateAccountUseCase.create(CreateAccountCommand)`, implementado por `AccountService` y envuelto por los decoradores `AuditableAccountService` (y `CachedAccountService` si la caché manual está activa). Los tres comparten la misma firma, por eso el cambio a comando se propagó a todos.

### 5.3 Reglas del lado de escritura

| Regla | En el proyecto |
|---|---|
| Entrada: un comando por caso de uso | `TransferMoneyCommand`, `CreateAccountCommand` |
| El comando usa tipos simples o del dominio, nunca DTOs REST | `AccountType` (dominio), `BigDecimal`, `Long` |
| La lógica vive en el servicio y el dominio, no en el comando | `TransferService`, `TransferDomainService`, `Account` |
| Usa el modelo de dominio completo | `Account`, `Transaction` con estados y eventos |
| Es transaccional | `@Transactional` en `transfer` |

---

## 6. El lado de lectura: queries y read models

### 6.1 La query: `GetAccountStatementQuery`

```java
public record GetAccountStatementQuery(Long accountId) { }
```

Aunque hoy solo tiene un campo, la query es el lugar natural para crecer: rango de fechas, paginación, filtro por tipo... sin cambiar la firma del puerto.

### 6.2 El read model: `TransactionReadModel`

```java
@Builder
public record TransactionReadModel(
        Long transactionId,
        String type,
        Long sourceAccountId,
        Long targetAccountId,
        BigDecimal amount,
        BigDecimal fee,
        String status,
        LocalDateTime createdAt
) { }
```

Características de un read model:

- **Plano y sin comportamiento**: no tiene `getState()`, ni eventos de dominio, ni métodos de negocio.
- **Tipos de presentación**: los enums viajan como `String` (`type`, `status`).
- **Inmutable**: un `record`.
- **Hecho a la medida**: contiene lo que la pantalla necesita, no lo que el agregado tiene.

### 6.3 El servicio de lectura: `TransactionQueryService`

```java
@Service
@RequiredArgsConstructor
public class TransactionQueryService implements GetTransactionByAccountUseCase {

    private final TransactionRepositoryPort transactionRepository;

    @Override
    public List<TransactionReadModel> getByAccountById(GetAccountStatementQuery query) {
        return transactionRepository
                .findBySourceAccountIdOrTargetAccountId(query.accountId(), query.accountId()).stream()
                .map(this::toReadModel).toList();
    }

    private TransactionReadModel toReadModel(Transaction transaction) { ... }
}
```

No valida, no calcula, no escribe: **solo lee y proyecta**.

### 6.4 Reglas del lado de lectura

| Regla | En el proyecto |
|---|---|
| Entrada: una query | `GetAccountStatementQuery` |
| Salida: read model, nunca entidad de dominio | `TransactionReadModel`, `DashboardReadModel` |
| Sin efectos secundarios | `TransactionQueryService` solo consulta |
| El controller puede devolver el read model tal cual | `TransactionController` y `AccountController` devuelven `ResponseEntity<...ReadModel>` |

El último punto evita un mapper REST extra: el read model **ya es** la forma de la respuesta.

---

## 7. La fachada del dashboard

`AccountDashboardFacade` es una consulta **compuesta**: arma una vista que combina datos de dos casos de uso de lectura.

```java
@Service
@RequiredArgsConstructor
public class AccountDashboardFacade {

    private final GetAccountUseCase accountService;
    private final GetTransactionByAccountUseCase getTransactionByAccountUseCase;

    public DashboardReadModel getDashboard(Long accountId) {
        final Account account = accountService.findById(accountId);
        final List<TransactionReadModel> transactions = getTransactionByAccountUseCase
                .getByAccountById(new GetAccountStatementQuery(accountId));

        return DashboardReadModel.builder()
                .accountId(account.getId())
                .accountNumber(account.getAccountNumber())
                .ownerName(account.getOwnerName())
                .type(account.getType().name())
                .balance(account.getBalance().getAmount())
                .status(account.getStatus().name())
                .recentTransactions(transactions)
                .build();
    }
}
```

- Depende **solo de puertos de entrada**, no de repositorios.
- `DashboardReadModel` anida una lista de `TransactionReadModel`: los read models se componen entre sí.
- Es el patrón *Facade*: el controller hace una sola llamada en lugar de orquestar dos.

---

## 8. Recorrido de dos peticiones

### 8.1 Escritura: `POST /api/v1/transactions/transfer`

```
TransferRequest (JSON, validado con @Valid)
  └─► TransactionController            arma TransferMoneyCommand
        └─► TransferMoneyUseCase       (puerto de entrada)
              └─► TransferService      busca cuentas, valida, calcula comisión
                    ├─► TransferDomainService  mueve el dinero entre agregados
                    ├─► AccountRepositoryPort  guarda ambas cuentas
                    └─► TransactionRepositoryPort guarda la Transaction (+ eventos)
  ◄── Transaction ── TransactionMapper ──► TransactionResponse (JSON)
```

### 8.2 Lectura: `GET /api/v1/accounts/{id}/dashboard`

```
AccountController
  └─► AccountDashboardFacade
        ├─► GetAccountUseCase                → Account
        └─► GetTransactionByAccountUseCase   (GetAccountStatementQuery)
              └─► TransactionQueryService
                    └─► TransactionRepositoryPort → List<Transaction>
                    proyecta a List<TransactionReadModel>
        arma DashboardReadModel
  ◄── DashboardReadModel (JSON, sin mapper adicional)
```

---

## 9. Cómo agregar un nuevo comando o consulta

### Un comando (ej. "congelar cuenta")

1. `application/command/FreezeAccountCommand.java` → `record` con los datos necesarios.
2. `application/port/in/FreezeAccountUseCase.java` → `void freeze(FreezeAccountCommand command)` (o devuelve el agregado).
3. Implementarlo en un servicio de `application/service/...`; la regla de negocio va en el dominio (`account.freeze()`).
4. En el controller: DTO de request con `@Valid` → construir el comando → llamar al puerto.

### Una consulta (ej. "movimientos entre fechas")

1. `application/query/GetMovementsByDateQuery.java` → `record(Long accountId, LocalDate from, LocalDate to)`.
2. `application/query/MovementReadModel.java` → `record` plano con lo que la pantalla necesita (o reutilizar `TransactionReadModel`).
3. `application/port/in/GetMovementsByDateUseCase.java` → `List<MovementReadModel> get(GetMovementsByDateQuery query)`.
4. Implementarlo en un servicio de consulta (por ejemplo, ampliar `TransactionQueryService`). Si hace falta un método nuevo de BD, agregarlo al puerto de salida y a su adaptador.
5. El controller devuelve el read model directamente.

### Guía rápida

| Necesito... | Va en... |
|---|---|
| Datos de entrada de una escritura | `application/command` |
| Parámetros de una lectura | `application/query` (`...Query`) |
| La forma de la respuesta de una lectura | `application/query` (`...ReadModel`) |
| Combinar varias lecturas en una vista | `application/facade` |
| Validaciones de formato HTTP (`@NotNull`, `@Email`) | DTO de request en `infrastructure/adapter/in/rest/dto/request` |
| Reglas de negocio | `domain` (nunca en el comando ni en el read model) |

---

## 10. Decisiones pragmáticas y pendientes

Lo siguiente es conocido y conviene **no copiarlo** como modelo ideal:

| Situación | Por qué no es ideal | Mejora sugerida |
|---|---|---|
| `TransactionQueryService.toReadModel` asigna `sourceAccountId(transaction.getTargetAccountId())` y `targetAccountId(transaction.getSourceAccountId())` | **Bug**: origen y destino salen invertidos en el estado de cuenta y en el dashboard | Mapear `source → source` y `target → target` |
| `AccountService.create` tiene `@Transactional(readOnly = true)` | **Bug potencial**: es un comando marcado como solo lectura; según el driver/BD la escritura puede ignorarse o fallar | Usar `@Transactional` sin `readOnly` |
| `AccountService.findAll` tiene `@Transactional` sin `readOnly` | Es una lectura marcada como escritura | `@Transactional(readOnly = true)` |
| `CreateAccountCommand.toCreateAccountCommand(CreateAccountRequest)` | `application` importa un DTO de `infrastructure`: rompe la regla de dependencias hacia adentro | Mover la conversión al controller o a `AccountMapper` (capa REST) |
| `TransferService` lanza `AccountNotFoundException(command.fromId())` cuando no encuentra la cuenta **destino** | El mensaje de error reporta el id equivocado | Usar `command.toId()` |
| Los comandos devuelven el agregado (`Transaction`, `Account`) | En CQRS estricto un comando no devuelve datos (o solo el id) | Aceptable en la versión liviana; evaluar devolver solo el id |
| `GetAccountUseCase` y `ListAccountsUseCase` aún devuelven `Account` (dominio) | Lecturas que todavía no tienen query ni read model | Crear `AccountReadModel` y migrarlas |
| La consulta reconstruye `Transaction` del dominio para luego aplanarla | Trabajo innecesario en el lado de lectura | Puerto de lectura propio (`TransactionReadPort`) con una proyección JPA/JPQL directa a `TransactionReadModel` |
| La ruta de la consulta es `GET /api/v1/transactions/{id}/transactions` | El `{id}` es de cuenta pero cuelga de `/transactions`, y repite el recurso | `GET /api/v1/accounts/{id}/transactions` |
| `docs/arquitectura-hexagonal.md` aún ubica `AccountDashboardFacade` en `adapter/in/rest/facade`, lista `DashboardResponse` y no menciona `command/` ni `query/` | Documentación desactualizada respecto a esta sección | Actualizar el árbol, la tabla de `infrastructure` y la de patrones |
