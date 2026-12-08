# jmix-sse

Общий Jmix-аддон живых обновлений по SSE (односторонняя отправка с сервера). Приложение-хозяин публикует внутренние события (изменение домена, вебхук движка процессов: задача создана, назначена, завершена), а аддон доставляет их в браузеры подписанных пользователей. Платформа: Jmix 3.0.x, Java 21, Spring Boot 4 (Spring MVC `SseEmitter`).

Публикуется Maven-артефактом в GitHub Packages организации `digitilius`; хозяин зависит от фиксированной версии.

Дизайн и бриф: [digitilius/editorial-lab](https://github.com/digitilius/editorial-lab), [бриф аддона jmix-sse](https://github.com/digitilius/editorial-lab/blob/main/docs/architecture/addons/jmix-sse.md).

Лицензия: Apache 2.0.
