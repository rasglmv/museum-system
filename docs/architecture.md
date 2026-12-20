# Архитектура: Музей: экскурсии

## 1. Что делает система
Музей бронирует экскурсии для посетителей.

**Основной сценарий:** посетитель создаёт запись «бронь экскурсии» → Gateway передаёт запрос в excursion-bookings-service → сервис проверяет посетителя в visitors-service, сохраняет запись в PostgreSQL и отправляет уведомление.

## 2. C4 Level 1 — Context
```mermaid
C4Context
  title Уровень 1. Context — Музей: экскурсии
  Person(user, "Посетитель", "Пользуется системой через браузер или приложение")
  System(sys, "Музей: экскурсии", "Музей бронирует экскурсии для посетителей")
  System_Ext(ext, "Платёжный сервис", "Внешняя система для уведомлений")
  Rel(user, sys, "Создаёт и просматривает брони экскурсий", "HTTPS")
  Rel(sys, ext, "Отправляет уведомления", "HTTPS")
  UpdateLayoutConfig($c4ShapeInRow="3", $c4BoundaryInRow="1")
```

## 3. C4 Level 2 — Container
```mermaid
C4Container
  title Уровень 2. Container — Музей: экскурсии
  Person(user, "Посетитель")
  System_Boundary(sys, "Музей: экскурсии") {
    Container(gw, "API Gateway", "nginx 1.27", "Единая точка входа: маршруты, лимит, балансировка")
    Container(people, "visitors-service", "Java 21, Spring Boot", "Посетители: CRUD")
    Container(main, "excursion-bookings-service", "Spring Boot, 2 экземпляра", "Брони экскурсий: CRUD, кэш")
    Container(notify, "notify-service", "Java 21, Spring Boot", "Уведомления, пишет в лог")
    ContainerDb(db, "PostgreSQL", "postgres:16", "Таблицы visitors и excursion_bookings")
    ContainerDb(cache, "Redis", "redis:7", "Кэш списка, TTL 30 с")
  }
  System_Ext(ext, "Платёжный сервис")
  Rel(user, gw, "Запросы", "HTTP :8080")
  Rel(gw, people, "/api/visitors", "HTTP :8080")
  Rel(gw, main, "/api/excursion-bookings", "HTTP :8080")
  Rel(gw, notify, "/api/notifications", "HTTP :8080")
  Rel(main, people, "Проверяет, что посетитель существует", "HTTP :8080")
  Rel(main, notify, "POST /notify", "HTTP :8080")
  Rel(people, db, "SQL", "TCP :5432")
  Rel(main, db, "SQL", "TCP :5432")
  Rel(main, cache, "GET / SET", "TCP :6379")
  Rel(notify, ext, "Уведомление (имитация)", "HTTPS")
  UpdateLayoutConfig($c4ShapeInRow="3", $c4BoundaryInRow="1")
```

## 4. C4 Level 3 — Component
```mermaid
C4Component
  title Уровень 3. Component — excursion-bookings-service
  Container(gw, "API Gateway", "nginx")
  Container_Boundary(api, "excursion-bookings-service") {
    Component(ctrl, "ExcursionBookingController", "Spring Web", "Маршруты /health и /excursion-bookings")
    Component(jdbc, "JdbcTemplate", "Spring JDBC", "SQL-запросы к таблице")
    Component(cache, "StringRedisTemplate", "Spring Data Redis", "Кэш списка")
    Component(client, "RestClient", "Spring Web", "Вызовы других сервисов")
  }
  ContainerDb(db, "PostgreSQL", "postgres:16")
  ContainerDb(redis, "Redis", "redis:7")
  Container(people, "visitors-service", "Spring Boot")
  Container(notify, "notify-service", "Spring Boot")
  Rel(gw, ctrl, "HTTP")
  Rel(ctrl, jdbc, "Читает и пишет")
  Rel(ctrl, cache, "Проверяет кэш")
  Rel(ctrl, client, "Вызывает")
  Rel(jdbc, db, "SQL")
  Rel(cache, redis, "GET / SET")
  Rel(client, people, "GET /visitors/{id}")
  Rel(client, notify, "POST /notify")
  UpdateLayoutConfig($c4ShapeInRow="3", $c4BoundaryInRow="1")
```

## 5. Путь запроса
```mermaid
sequenceDiagram
  actor U as Посетитель
  participant G as Gateway (nginx)
  participant M as excursion-bookings-service
  participant P as visitors-service
  participant D as PostgreSQL
  participant R as Redis
  participant N as notify-service
  U->>G: POST /api/excursion-bookings
  G->>M: POST /excursion-bookings
  M->>P: GET /visitors/1
  P->>M: 200 (найден)
  M->>D: INSERT INTO excursion_bookings
  M->>R: DEL кэш списка
  M->>N: POST /notify
  M->>G: 201 Created
  G->>U: 201 + JSON
```


## 6. Роли компонентов
| Компонент | Технология | Роль |
|---|---|---|
| API Gateway | nginx 1.27 | единая точка входа :8080, маршруты, лимит, балансировка |
| visitors-service | Java 21, Spring Boot | посетители: CRUD |
| excursion-bookings-service | Java 21, Spring Boot | брони экскурсий: CRUD, кэш, вызовы других сервисов |
| notify-service | Java 21, Spring Boot | уведомления, пишет в лог |
| PostgreSQL | postgres:16 | хранение данных |
| Redis | redis:7-alpine | кэш списка броней, TTL 30 с |

## 7. Почему Redis
Список броней читают чаще, чем меняют. Кэш в Redis на 30 секунд снижает нагрузку на PostgreSQL; при любом изменении ключ удаляется, поэтому устаревшие данные не показываются.

## 8. Безопасность
1. Секреты — только в `.env`, файл с правами 600 и не попадает в git.
2. Наружу открыт только порт gateway 8080; сервисы, БД и Redis — во внутренней сети `backend` (`internal: true`).
3. В nginx включён `server_tokens off` — версия сервера скрыта.
4. Лимит запросов `limit_req` (5 r/s) — защита от перегрузки, ответ 429.
5. В SQL используются параметры `?` — защита от SQL-инъекций.
