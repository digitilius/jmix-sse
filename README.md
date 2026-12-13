# jmix-sse

[Русская версия](README.ru.md)

A shared Jmix add-on for live updates over Server-Sent Events (one-way push from the server). The host application publishes internal events (a domain change, a process engine webhook: task created, assigned, completed), and the add-on delivers them to the browsers of subscribed users.

Platform: Jmix 3.1.1, Java 21, Spring Boot 4.1.2, Jackson 3 (`tools.jackson`), Spring MVC `SseEmitter` (no WebFlux).

Design brief: [jmix-sse brief](https://github.com/digitilius/editorial-lab/blob/main/docs/architecture/addons/jmix-sse.md) in [digitilius/editorial-lab](https://github.com/digitilius/editorial-lab).

## Status

Work in progress towards 0.1.0. The artifact will be published to GitHub Packages of the `digitilius` organization; hosts depend on a fixed version.

## Modules

| Module | Artifact | Purpose |
|---|---|---|
| `jmix-sse` | `com.digitilius:jmix-sse` | Jmix module (`JmixSseConfiguration`, `@JmixModule`): journal, publisher, stream endpoint |
| `jmix-sse-starter` | `com.digitilius:jmix-sse-starter` | Spring Boot auto-configuration; add this one to the host |

## Adding to a host

1. Add `com.digitilius:jmix-sse-starter` to the host dependencies.
2. Include the add-on changelog in the host master Liquibase changelog, next to the other Jmix modules:

   ```xml
   <include file="/com/digitilius/jmixsse/liquibase/changelog.xml"/>
   ```

   It creates the journal table `JSSE_EVENT`. The add-on accesses it with plain JDBC over the main data source; there are no JPA entities.

## Publishing events

```java
@Autowired SseEventPublisher publisher;

publisher.publish(SseEventRequest.builder("article.changed")
        .tenant(officeId)              // addressing: tenant, user and/or topic
        .topic("articles")
        .payload(Map.of("articleId", id)) // serialized with Jackson 3, or payloadJson("{...}")
        .idempotencyKey(key)           // optional: a repeated key does not add a duplicate
        .build());
```

- The call joins the host transaction (or starts its own). The journal record is written in that transaction; delivery to streams happens only after commit (`@TransactionalEventListener`). A rollback stores and delivers nothing.
- The host may instead publish the `SseEventRequest` as a Spring application event inside its transaction.
- `transientEvent(true)`: delivered to open streams only, not stored and never replayed (for example streaming deltas).
- Appends take a transaction-level PostgreSQL advisory lock, so commit order equals id order and a replay after `Last-Event-ID` never misses a record committed later with a smaller id. Appends are therefore serialized across the cluster. On other databases (HSQLDB in tests) the lock is skipped.
- `SseJournal` reads records by id (for debugging or the host's own polling).

## Configuration

| Property | Default | Meaning |
|---|---|---|
| `jmix.sse.retention` | `24h` | How long journal records are kept |
| `jmix.sse.cleanup-interval` | `10m` | How often expired records are deleted (own thread, no `@EnableScheduling` needed) |

## Build

```shell
./gradlew build
```

The build checks license headers with Spotless (`./gradlew spotlessApply` fixes them). Integration tests start a minimal Jmix host application from `jmix-sse-starter/src/test`.

## License

Apache License 2.0, see [LICENSE](LICENSE) and [NOTICE](NOTICE).
