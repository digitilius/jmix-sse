# jmix-sse

[English version](README.md)

Общий Jmix-аддон живых обновлений по Server-Sent Events (односторонняя отправка с сервера). Хост публикует внутренние события (изменение домена, вебхук движка процессов: задача создана, назначена, завершена), а аддон доставляет их в браузеры подписанных пользователей.

Платформа: Jmix 3.1.1, Java 21, Spring Boot 4.1.2, Jackson 3 (`tools.jackson`), Spring MVC `SseEmitter` (без WebFlux).

Бриф: [бриф аддона jmix-sse](https://github.com/digitilius/editorial-lab/blob/main/docs/architecture/addons/jmix-sse.md) в [digitilius/editorial-lab](https://github.com/digitilius/editorial-lab).

## Статус

В работе, цель — версия 0.1.0. Артефакт публикуется в GitHub Packages организации `digitilius`; хост зависит от фиксированной версии.

## Модули

| Модуль | Артефакт | Назначение |
|---|---|---|
| `jmix-sse` | `com.digitilius:jmix-sse` | Jmix-модуль (`JmixSseConfiguration`, `@JmixModule`): журнал, публикация, эндпоинт потока |
| `jmix-sse-starter` | `com.digitilius:jmix-sse-starter` | автоконфигурация Spring Boot; хост подключает именно его |

## Сборка

```shell
./gradlew build
```

Сборка проверяет заголовки лицензии через Spotless (`./gradlew spotlessApply` их исправляет). Интеграционные тесты поднимают минимальное Jmix-приложение-хост из `jmix-sse-starter/src/test`.

## Лицензия

Apache License 2.0, см. [LICENSE](LICENSE) и [NOTICE](NOTICE).
