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

## Подключение к хосту

1. Добавьте в зависимости хоста `com.digitilius:jmix-sse-starter`.
2. Подключите changelog аддона в главный Liquibase changelog хоста, рядом с остальными модулями Jmix:

   ```xml
   <include file="/com/digitilius/jmixsse/liquibase/changelog.xml"/>
   ```

   Он создаёт таблицу журнала `JSSE_EVENT`. Аддон работает с ней через обычный JDBC на основном источнике данных, JPA-сущностей нет.

## Публикация событий

```java
@Autowired SseEventPublisher publisher;

publisher.publish(SseEventRequest.builder("article.changed")
        .tenant(officeId)              // адресация: тенант, пользователь и/или топик
        .topic("articles")
        .payload(Map.of("articleId", id)) // сериализуется Jackson 3, или payloadJson("{...}")
        .idempotencyKey(key)           // необязательно: повтор ключа не создаёт дубль
        .build());
```

- Вызов присоединяется к транзакции хоста (или открывает свою). Запись в журнал идёт в этой транзакции, в потоки событие уходит только после коммита (`@TransactionalEventListener`). При откате ничего не сохраняется и не доставляется.
- Вместо вызова хост может опубликовать `SseEventRequest` как Spring-событие внутри своей транзакции.
- `transientEvent(true)`: событие уходит только в открытые потоки, в журнал не пишется и не досылается (например, потоковые дельты).
- При записи берётся транзакционный advisory lock PostgreSQL, поэтому порядок коммитов совпадает с порядком `id`, и повтор по `Last-Event-ID` не теряет запись, которая зафиксировалась позже с меньшим `id`. Записи в журнал поэтому идут по одной во всём кластере. На других СУБД (HSQLDB в тестах) блокировка не берётся.
- `SseJournal` читает записи по `id` (для отладки или своего polling у хоста).

## Настройки

| Свойство | По умолчанию | Смысл |
|---|---|---|
| `jmix.sse.retention` | `24h` | Сколько хранятся записи журнала |
| `jmix.sse.cleanup-interval` | `10m` | Как часто удаляются истёкшие записи (свой поток, `@EnableScheduling` не нужен) |

## Сборка

```shell
./gradlew build
```

Сборка проверяет заголовки лицензии через Spotless (`./gradlew spotlessApply` их исправляет). Интеграционные тесты поднимают минимальное Jmix-приложение-хост из `jmix-sse-starter/src/test`.

## Лицензия

Apache License 2.0, см. [LICENSE](LICENSE) и [NOTICE](NOTICE).
