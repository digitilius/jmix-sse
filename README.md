# jmix-sse

[Русская версия](README.ru.md)

A shared Jmix add-on for live updates over Server-Sent Events (one-way push from the server). The host application publishes internal events (a domain change, a process engine webhook: task created, assigned, completed), and the add-on delivers them to the browsers of subscribed users.

It keeps an append-only delivery journal in the host database, publishes events only after the host transaction commits, replays missed events by `Last-Event-ID`, sends heartbeats and closes the stream when the access token expires. Built on Spring MVC `SseEmitter`, without WebFlux.

Changes are listed in [CHANGELOG.md](CHANGELOG.md).

## Compatibility

| Add-on | Jmix | Spring Boot | Java | Jackson |
|---|---|---|---|---|
| 0.1.0 | 3.1.1 | 4.1.2 | 21 | 3 (`tools.jackson`) |

## Installation

The add-on is published to GitHub Packages of the `digitilius` organization. GitHub Packages requires a token with the `read:packages` scope even for public packages. Create a personal access token (classic) with `read:packages` and put it in `~/.gradle/gradle.properties`:

```properties
gpr.user=<GitHub user name>
gpr.key=<token with read:packages>
```

or set the environment variables `GITHUB_ACTOR` and `GITHUB_TOKEN`.

In `build.gradle` of the host:

```groovy
repositories {
    maven {
        url = 'https://maven.pkg.github.com/digitilius/jmix-sse'
        credentials {
            username = System.getenv('GITHUB_ACTOR') ?: findProperty('gpr.user')
            password = System.getenv('GITHUB_TOKEN') ?: findProperty('gpr.key')
        }
    }
}

dependencies {
    implementation 'com.digitilius:jmix-sse-starter:0.1.0'
}
```

| Module | Artifact | Purpose |
|---|---|---|
| `jmix-sse` | `com.digitilius:jmix-sse` | Jmix module (`JmixSseConfiguration`, `@JmixModule`): journal, publisher, stream endpoint |
| `jmix-sse-starter` | `com.digitilius:jmix-sse-starter` | Spring Boot auto-configuration; add this one to the host |

Then include the add-on changelog in the host master Liquibase changelog, next to the other Jmix modules:

```xml
<include file="/com/digitilius/jmixsse/liquibase/changelog.xml"/>
```

It creates the journal table `JSSE_EVENT`. The add-on accesses it with plain JDBC over the main data source; there are no JPA entities.

## Usage

Publish an event inside the host transaction:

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

## Event stream

`GET` `jmix.sse.path` (default `/events`), `text/event-stream` on Spring MVC `SseEmitter`.

- Frames carry `id:` (journal id), `event:` (event type) and `data:` (host JSON). Transient events have no `id:`, so the client's `Last-Event-ID` stays on the last stored event.
- `Last-Event-ID`: stored events after that id, addressed and visible to the user, are replayed if the id is still inside the replay window (5 min). An unknown or too old id is not an error: the stream starts with live events and the client reloads state over REST.
- A `:ping` comment every 25 s; the first frame is a `:connected` comment.
- The stream closes at the token expiry reported by the host; the client gets a new token and reconnects with `Last-Event-ID`.
- Up to 5 streams per user on a node: a new one over the limit closes the oldest. Each stream has its own writer (virtual thread) and a bounded queue; a client that falls behind by `max-queued-events` is disconnected and catches up on reconnect.
- Use a fetch-based client that sends `Authorization` (for example `@microsoft/fetch-event-source`); a bare `EventSource` cannot send the header, and tokens in the query string are not supported.
- Version 0.1.0 serves a single application node. Fan-out between nodes (PostgreSQL `LISTEN`/`NOTIFY`) is planned for 0.2.0.

### Host SPI

The host provides one `SseHostSpi` bean and protects the stream path in its security filter chain:

```java
@Component
class AppSseHostSpi implements SseHostSpi {

    @Override
    public SseSubscriber resolveSubscriber(HttpServletRequest request) {
        // null -> 401
        return new SseSubscriber(userId, officeId, tokenExpiresAt, null /* all topics */);
    }

    @Override
    public boolean isVisible(SseEvent event, SseSubscriber subscriber) {
        return membershipAllows(subscriber.userId(), event); // runs off the request thread: decide by userId
    }
}
```

Before the visibility check the add-on matches addressing: an event with a tenant, user or topic goes only to subscribers with the same tenant, the same user, or a subscription to that topic. Without a `SseHostSpi` bean the endpoint answers 501.

## Configuration

| Property | Default | Meaning |
|---|---|---|
| `jmix.sse.retention` | `24h` | How long journal records are kept |
| `jmix.sse.cleanup-interval` | `10m` | How often expired records are deleted (own thread, no `@EnableScheduling` needed) |
| `jmix.sse.path` | `/events` | Path of the stream endpoint |
| `jmix.sse.replay-window` | `5m` | How far back `Last-Event-ID` replay reaches |
| `jmix.sse.max-replay-events` | `1000` | Maximum events replayed on one reconnect |
| `jmix.sse.heartbeat-interval` | `25s` | Interval of `:ping` comments |
| `jmix.sse.max-connections-per-user` | `5` | Streams per user on one node |
| `jmix.sse.max-queued-events` | `256` | Queue per stream; a slower client is disconnected |

## Demo Application

See **[digitilius/jmix-addons-demo](https://github.com/digitilius/jmix-addons-demo)** — a complete Jmix 3.1.1 Petclinic showcase integrating `jmix-notify` (all 5 channels: In-app, Email/Mailpit, Telegram, Slack, Max), `jmix-sse`, and `digitilius-llm-connection` together in one runnable application.

## Build

```shell
./gradlew build
```

The build checks license headers with Spotless (`./gradlew spotlessApply` fixes them). Integration tests start a minimal Jmix host application from `jmix-sse-starter/src/test` and a PostgreSQL container (Docker required).

## License

Apache License 2.0, see [LICENSE](LICENSE) and [NOTICE](NOTICE).

Independent community add-on, not affiliated with, endorsed by, or sponsored by Haulmont or the Jmix project.
