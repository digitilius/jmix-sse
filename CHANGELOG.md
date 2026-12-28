# Changelog

All notable changes to this project are documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

## [0.1.1] - 2026-12-29

### Changed

- POM developer metadata now names Digitilius instead of the personal account.
- README (English and Russian): compatibility table and installation coordinates updated to 0.1.1; trademark disclaimer added; references to internal documents removed; link to the demo application added.

## [0.1.0] - 2026-12-13

First release. Jmix 3.1.1, Spring Boot 4.1.2, Java 21, Jackson 3.

### Added

- Gradle multi-project with the core module `com.digitilius:jmix-sse` (Jmix module with `@JmixModule`) and `com.digitilius:jmix-sse-starter` (Spring Boot auto-configuration).
- Append-only delivery journal `JSSE_EVENT` created by the add-on Liquibase changelog and accessed over JDBC.
- `SseEventPublisher`: publishes inside the host transaction; delivery only after commit; optional idempotency key; transient events delivered to open streams only.
- Transactional PostgreSQL advisory lock on append, so commit order equals id order.
- Journal retention, 24 h by default.
- SSE stream endpoint (`text/event-stream`, Spring MVC `SseEmitter`) at a configurable path: replay by `Last-Event-ID` within 5 min, heartbeat every 25 s, up to 5 connections per user, slow-client disconnect, stream closed at the token `expiresAt`.
- Host SPI `SseHostSpi`: current user and tenant, token expiry, optional topics, visibility check by user id.

### Known limitations

- Live events may arrive out of id order when two after-commit deliveries race; a reconnect may then repeat at most one event. Fixed in 0.2.0 together with `LISTEN`/`NOTIFY` (#6).
- Single application node: delivery between nodes is planned for 0.2.0 (#6).
