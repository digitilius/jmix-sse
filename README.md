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

## Build

```shell
./gradlew build
```

The build checks license headers with Spotless (`./gradlew spotlessApply` fixes them). Integration tests start a minimal Jmix host application from `jmix-sse-starter/src/test`.

## License

Apache License 2.0, see [LICENSE](LICENSE) and [NOTICE](NOTICE).
