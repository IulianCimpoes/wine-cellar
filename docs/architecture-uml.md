# Wine Cellar UML Architecture

These diagrams describe the application wiring and domain model as implemented in the repository. They are complementary views: the first shows component dependencies, the second models domain data, and the third traces winery creation through asynchronous event delivery.

## Application components

```mermaid
classDiagram
    direction LR

    namespace Web {
        class WineryControllerV1
        class WineryControllerV2
        class WineController
        class GlobalExceptionHandler
        class ApiErrorResponse
        class WineryMapper
        class WineMapper
    }

    namespace Application {
        class WineryService
        class WineService
        class DomainEventPublisher
    }

    namespace Persistence {
        class WineryRepository
        class WineRepository
        class OutboxEventRepository
        class H2Database
        class Flyway
    }

    namespace CrossCutting {
        class SecurityConfig
        class RequestIdFilter
        class RequestLoggingFilter
        class CacheConfig
        class CaffeineCache
        class OpenApiConfig
        class ActuatorEndpoints
        class SpringdocOpenAPI
    }

    namespace Eventing {
        class OutboxDomainEventPublisher
        class KafkaEventPublisher
        class NoOpDomainEventPublisher
        class OutboxKafkaDispatcher
        class KafkaBroker
        class WineAuditExternal
    }

    WineryControllerV1 --> WineryService
    WineryControllerV1 --> WineService
    WineryControllerV1 --> WineryMapper
    WineryControllerV1 --> WineMapper
    WineryControllerV2 --> WineryService
    WineryControllerV2 --> WineryMapper
    WineController --> WineService
    WineController --> WineryService
    WineController --> WineMapper
    GlobalExceptionHandler ..> ApiErrorResponse : returns

    WineryService --> WineryRepository
    WineryService --> WineRepository
    WineryService --> DomainEventPublisher : publishes WineryCreated
    WineryService --> CaffeineCache : caches findAll, evicts on writes
    WineService --> WineRepository
    WineService --> WineryRepository

    WineryRepository --> H2Database
    WineRepository --> H2Database
    OutboxEventRepository --> H2Database
    Flyway --> H2Database : applies schema migrations

    DomainEventPublisher <|.. OutboxDomainEventPublisher
    DomainEventPublisher <|.. KafkaEventPublisher
    DomainEventPublisher <|.. NoOpDomainEventPublisher
    OutboxDomainEventPublisher --> OutboxEventRepository : stores serialized event
    OutboxKafkaDispatcher --> OutboxEventRepository : polls and updates rows
    OutboxKafkaDispatcher --> KafkaBroker : publishes events
    KafkaBroker --> WineAuditExternal : winecellar.events

    SecurityConfig --> RequestIdFilter : configures filter chain
    SecurityConfig --> RequestLoggingFilter : configures filter chain
    SecurityConfig ..> WineryService : method security
    SecurityConfig ..> WineService : method security
    CacheConfig --> CaffeineCache : enables caching
    OpenApiConfig --> SpringdocOpenAPI : defines API metadata
```

`WineryControllerV1` serves both `/api/wineries` and deprecated `/api/v1/wineries`; `WineryControllerV2` serves `/api/v2/wineries`. `WineController` serves `/api/wines`. The service methods enforce role-based access, while the security filter chain handles HTTP Basic authentication and request filters. Springdoc publishes the OpenAPI definition. Actuator exposes health and info endpoints, but only `/actuator/health/**` is permitted without authentication; `/actuator/info` requires HTTP Basic credentials.

The `wineriesList` Caffeine cache is used only by `WineryService.findAll()`; winery create, update, patch, and delete operations evict it. Flyway applies versioned schema migrations at startup. The repository's default datasource is an in-memory H2 database.

`/actuator/info` combines Maven build metadata with Git branch and commit metadata generated during the Maven build. If the build has no Git checkout, the Git values are reported as `unknown`.

In the `test` profile, `NoOpDomainEventPublisher` is used. In `dev` and `prod`, the outbox publisher and scheduled dispatcher are available; `KafkaEventPublisher` is a conditional direct-publishing fallback. The Kafka broker and `WineAuditExternal` are separate processes. Docker Compose refers to the audit service from the neighboring `../wineaudit/` project, which is not part of this repository's source.

## Domain model

```mermaid
classDiagram
    direction LR

    class Winery {
        Long id
        String name
        String country
        Long version
    }

    class Wine {
        Long id
        String name
        String country
        int wineYear
        BigDecimal price
        Long version
    }

    class OutboxEvent {
        String id
        String eventType
        String aggregateType
        String aggregateId
        String payload
        String requestId
        Instant occurredAt
        String status
        Instant sentAt
        int retryCount
        String lastError
        Instant nextAttemptAt
    }

    class DomainEvent~T~ {
        UUID eventId
        String eventType
        int schemaVersion
        Instant occurredAt
        String requestId
        T payload
    }

    class WineryCreatedPayload {
        Long wineryId
        String name
        String country
    }

    Wine "0..*" --> "1" Winery : wineryRef
    DomainEvent~T~ --> WineryCreatedPayload : concrete payload type
    OutboxEvent ..> DomainEvent~T~ : payload is serialized JSON
```

`Wine.wineryRef` is a lazy many-to-one JPA association: each Wine references one Winery, and a Winery may be referenced by many Wines. Both entities use `@Version` for optimistic locking. Database migrations enforce case-insensitive uniqueness for winery name/country and wine name/year/winery.

`OutboxEvent` is a separate persistence record, not a JPA child of `Winery`: it stores the aggregate type and ID as values and stores the serialized event as JSON text. The dispatcher deserializes that payload before publishing it.

## Winery creation and event delivery

```mermaid
sequenceDiagram
    actor Admin
    participant Controller as WineryControllerV1
    participant Service as WineryService
    participant WineryRepo as WineryRepository
    participant Publisher as OutboxDomainEventPublisher
    participant OutboxRepo as OutboxEventRepository
    participant DB as H2Database
    participant Dispatcher as OutboxKafkaDispatcher
    participant Kafka as KafkaBroker
    participant Audit as WineAuditExternal

    Admin->>Controller: POST /api/wineries
    Controller->>Service: create(winery)
    activate Service
    Service->>WineryRepo: check duplicate name/country
    WineryRepo->>DB: query winery
    DB-->>WineryRepo: no duplicate
    Service->>WineryRepo: saveAndFlush(winery)
    WineryRepo->>DB: insert winery
    Service->>Publisher: publish(aggregateId, DomainEvent)
    Publisher->>OutboxRepo: save(outbox event JSON)
    OutboxRepo->>DB: insert outbox_event
    Note over Service,DB: Winery and outbox writes share the service transaction
    Service-->>Controller: saved winery
    deactivate Service
    Controller-->>Admin: WineryResponse

    loop scheduled poll, up to 50 eligible rows
        Dispatcher->>OutboxRepo: find eligible events, oldest first
        OutboxRepo->>DB: select due NEW/FAILED rows
        DB-->>OutboxRepo: selected outbox rows
        OutboxRepo-->>Dispatcher: event payloads
        Dispatcher->>Kafka: send(topic, aggregateId key, event)
        alt Kafka send succeeds
            Kafka-->>Dispatcher: send result
            Dispatcher->>DB: mark outbox row SENT
        else Kafka send fails
            Kafka-->>Dispatcher: failure
            Dispatcher->>DB: mark FAILED and set retry time
        end
    end
    Kafka-->>Audit: winecellar.events
```

The request transaction persists the winery and its outbox row together; Kafka publication happens later in the scheduled dispatcher. Each poll requests up to 50 eligible rows. Failed sends are retried with exponential backoff; events that reach the configured retry limit are deferred far into the future.

The diagrams describe the configured application model, not a guarantee of durable storage across restarts: the current default datasource is in-memory H2. A production deployment that needs persistence across process restarts must configure a durable database.
