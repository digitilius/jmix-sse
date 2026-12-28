# jmix-sse

[English version](README.md)

Общий Jmix-аддон живых обновлений по Server-Sent Events (односторонняя отправка с сервера). Хост публикует внутренние события (изменение домена, вебхук движка процессов: задача создана, назначена, завершена), а аддон доставляет их в браузеры подписанных пользователей.

Аддон ведёт журнал доставки только на добавление в базе хоста, отправляет события только после коммита транзакции хоста, досылает пропущенные события по `Last-Event-ID`, шлёт пинги и закрывает поток по истечении токена доступа. Основа — Spring MVC `SseEmitter`, без WebFlux.

Изменения перечислены в [CHANGELOG.md](CHANGELOG.md) (на английском).

## Совместимость

| Аддон | Jmix | Spring Boot | Java | Jackson |
|---|---|---|---|---|
| 0.1.1 | 3.1.1 | 4.1.2 | 21 | 3 (`tools.jackson`) |

## Установка

Аддон публикуется в GitHub Packages организации `digitilius`. GitHub Packages требует токен с правом `read:packages` даже для публичных пакетов. Создайте personal access token (classic) с `read:packages` и запишите его в `~/.gradle/gradle.properties`:

```properties
gpr.user=<имя пользователя GitHub>
gpr.key=<токен с read:packages>
```

или задайте переменные окружения `GITHUB_ACTOR` и `GITHUB_TOKEN`.

В `build.gradle` хоста:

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
    implementation 'com.digitilius:jmix-sse-starter:0.1.1'
}
```

| Модуль | Артефакт | Назначение |
|---|---|---|
| `jmix-sse` | `com.digitilius:jmix-sse` | Jmix-модуль (`JmixSseConfiguration`, `@JmixModule`): журнал, публикация, эндпоинт потока |
| `jmix-sse-starter` | `com.digitilius:jmix-sse-starter` | автоконфигурация Spring Boot; хост подключает именно его |

Затем подключите changelog аддона в главный Liquibase changelog хоста, рядом с остальными модулями Jmix:

```xml
<include file="/com/digitilius/jmixsse/liquibase/changelog.xml"/>
```

Он создаёт таблицу журнала `JSSE_EVENT`. Аддон работает с ней через обычный JDBC на основном источнике данных, JPA-сущностей нет.

## Использование

Публикация события внутри транзакции хоста:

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

## Поток событий

`GET` `jmix.sse.path` (по умолчанию `/events`), `text/event-stream` на Spring MVC `SseEmitter`.

- В кадре есть `id:` (id журнала), `event:` (тип события) и `data:` (JSON хоста). У транзитных событий нет `id:`, поэтому `Last-Event-ID` клиента остаётся на последнем сохранённом событии.
- `Last-Event-ID`: досылаются сохранённые события после этого id, адресованные пользователю и видимые ему, если id ещё в окне повтора (5 мин). Неизвестный или слишком старый id — не ошибка: поток идёт с «живых» событий, клиент перечитывает состояние через REST.
- Каждые 25 с — комментарий `:ping`; первый кадр — комментарий `:connected`.
- Поток закрывается в момент истечения токена, который сообщает хост; клиент получает новый токен и переподключается с `Last-Event-ID`.
- До 5 потоков на пользователя на узле: новый сверх лимита закрывает самый старый. У каждого потока свой писатель (виртуальный поток) и ограниченная очередь; клиент, отставший на `max-queued-events`, отключается и добирает события при переподключении.
- Клиент — на fetch с заголовком `Authorization` (например `@microsoft/fetch-event-source`); голый `EventSource` заголовок не шлёт, токен в query не поддерживается.
- Версия 0.1.1 работает на одном узле приложения. Рассылка между узлами (PostgreSQL `LISTEN`/`NOTIFY`) запланирована на 0.2.0.

### SPI хоста

Хост объявляет один бин `SseHostSpi` и защищает путь потока в своей цепочке фильтров безопасности:

```java
@Component
class AppSseHostSpi implements SseHostSpi {

    @Override
    public SseSubscriber resolveSubscriber(HttpServletRequest request) {
        // null -> 401
        return new SseSubscriber(userId, officeId, tokenExpiresAt, null /* все топики */);
    }

    @Override
    public boolean isVisible(SseEvent event, SseSubscriber subscriber) {
        return membershipAllows(subscriber.userId(), event); // вызывается не в потоке запроса: решаем по userId
    }
}
```

До проверки видимости аддон сверяет адресацию: событие с тенантом, пользователем или топиком уходит только подписчикам с тем же тенантом, тем же пользователем или подпиской на этот топик. Без бина `SseHostSpi` эндпоинт отвечает 501.

## Настройки

| Свойство | По умолчанию | Смысл |
|---|---|---|
| `jmix.sse.retention` | `24h` | Сколько хранятся записи журнала |
| `jmix.sse.cleanup-interval` | `10m` | Как часто удаляются истёкшие записи (свой поток, `@EnableScheduling` не нужен) |
| `jmix.sse.path` | `/events` | Путь эндпоинта потока |
| `jmix.sse.replay-window` | `5m` | Насколько назад досылаются события по `Last-Event-ID` |
| `jmix.sse.max-replay-events` | `1000` | Сколько событий досылается за одно переподключение |
| `jmix.sse.heartbeat-interval` | `25s` | Интервал комментариев `:ping` |
| `jmix.sse.max-connections-per-user` | `5` | Потоков на пользователя на одном узле |
| `jmix.sse.max-queued-events` | `256` | Очередь потока; более медленный клиент отключается |

## Демо-приложение

См. **[digitilius/jmix-addons-demo](https://github.com/digitilius/jmix-addons-demo)** — готовое демонстрационное приложение на базе Jmix 3.1.1 Petclinic, объединяющее `jmix-notify` (все 5 каналов: In-app, Email/Mailpit, Telegram, Slack, Max), `jmix-sse` и `digitilius-llm-connection`.

## Сборка

```shell
./gradlew build
```

Сборка проверяет заголовки лицензии через Spotless (`./gradlew spotlessApply` их исправляет). Интеграционные тесты поднимают минимальное Jmix-приложение-хост из `jmix-sse-starter/src/test` и контейнер PostgreSQL (нужен Docker).

## Лицензия

Apache License 2.0, см. [LICENSE](LICENSE) и [NOTICE](NOTICE).

Независимое community-дополнение, не связанное с Haulmont или проектом Jmix, не одобренное и не спонсируемое ими.
