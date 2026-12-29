# is3backend — ИС управления объектами Route

Лабораторная работа № 3 по дисциплине «Информационные системы», вариант 3.
Стек: Spring Boot 3.3 (Spring MVC), Spring Security + JWT, JPA + EclipseLink 4, Alibaba Druid, Infinispan L2 Cache + Spring AOP, MinIO (S3), PostgreSQL, WebSocket (STOMP), React 19.

## Задание

**ЛР1–ЛР2.** Информационная система для управления объектами `Route`, `Coordinates`, `Location` с JWT-аутентификацией, ролями (`USER`/`ADMIN`), WebSocket-обновлениями, массовым импортом (`.json`, `.yaml`/`.yml`, `.csv`), историей импорта, программной уникальностью имён (`SERIALIZABLE` + retry) и нагрузочным сценарием Apache JMeter.

**ЛР3.** Доработать ИС из ЛР2:

- подключение к БД через Connection Pool **Alibaba Druid** (вместо HikariCP);
- **L2 JPA Cache** на базе **Infinispan** с возможностью включения/отключения логирования статистики (`cache hits`, `cache misses`) через **Spring AOP**;
- сохранение загруженных файлов импорта в S3-совместимом хранилище **MinIO** и их скачивание из таблицы истории импорта;
- **распределённая транзакция** (собственная реализация двухфазного коммита **2PC** на уровне бизнес-логики) между PostgreSQL и MinIO, устойчивая к отказу хранилища, отказу БД, `RuntimeException` между источниками и параллельным запросам (JMeter).

## Запуск

```bash
# 1. Поднять S3/MinIO (порт 9000)
./start-minio.ps1          # Windows
./deploy/start-minio.sh    # Linux / Helios

# 2. Собрать и запустить сервер (со встроенным фронтендом)
./gradlew bootJar
java -jar build/libs/is2backend-1.0.0.jar
./gradlew test             # 28 интеграционных тестов (Embedded PostgreSQL)
```

Схема создаётся и обновляется скриптом `src/main/resources/schema.sql`.

| Переменная | По умолчанию | Назначение |
|---|---|---|
| `DB_URL`, `DB_USER`, `DB_PASSWORD` | — | подключение к PostgreSQL |
| `DB_POOL_INITIAL_SIZE`, `DB_POOL_MIN_IDLE`, `DB_POOL_SIZE`, `DB_POOL_MAX_WAIT` | `5`, `5`, `30`, `10000` | параметры пула Alibaba Druid |
| `PORT` | `8080` | порт сервера |
| `JWT_SECRET` | случайный | ключ подписи JWT (base64, ≥ 256 бит) |
| `JWT_ACCESS_TTL`, `JWT_REFRESH_TTL` | `PT15M`, `P7D` | время жизни токенов |
| `JWT_COOKIE_SECURE` | `true` | флаг `Secure` у куки с refresh-токеном |
| `ADMIN_USERNAMES` | — | логины, получающие роль `ADMIN` при запуске |
| `IMPORT_MAX_FILE_SIZE`, `IMPORT_MAX_RECORDS` | `5MB`, `1000` | ограничения импорта |
| `IMPORT_FAULT_INJECTION_ENABLED` | `true` | разрешение параметра `simulateFailure` для демонстрации 2PC |
| `TX_MAX_ATTEMPTS` | `10` | число попыток сериализуемой транзакции |
| `L2_CACHE_LOGGING_ENABLED` | `true` | начальное состояние AOP-логирования L2-кэша |
| `INFINISPAN_CONFIG` | `infinispan.xml` | файл конфигурации кэшей Infinispan |
| `MINIO_ENDPOINT`, `MINIO_BUCKET` | `http://localhost:9000`, `is3-imports` | адрес S3/MinIO и имя бакета |
| `MINIO_ACCESS_KEY`, `MINIO_SECRET_KEY` | `minioadmin`, `minioadmin` | учётные данные S3/MinIO |

## Пул соединений Druid и L2 JPA Cache (Infinispan + AOP)

- `HikariCP` исключён в `build.gradle`; пул настраивается в `DruidDataSourceConfig` и `DruidPoolProperties`.
- Сущности `Route`, `Location`, `Coordinates`, `AppUser`, `ImportOperation` помечены `@Cacheable(true)` и привязаны к регионам `infinispan.xml` через `InfinispanSessionCustomizer` и `InfinispanCacheInterceptor`.
- `L2CacheLoggingAspect` (Spring AOP) логирует `deltaHits`, `deltaMisses`, `totalHits`, `totalMisses`, `hitRatioPercent`, когда включён флаг `L2CacheStatisticsService.isLoggingEnabled()`. Переключается через `PUT /api/cache/logging` и вкладку **L2 Cache** в интерфейсе.

## Импорт, MinIO и двухфазный коммит (2PC)

`POST /api/imports` (`multipart/form-data`, поле `file`, опциональный параметр `simulateFailure=NONE|AFTER_STORAGE_PREPARE|AFTER_DB_PREPARE|AFTER_STORAGE_COMMIT`):

1. Запись истории `IN_PROGRESS` создаётся в отдельной транзакции (`REQUIRES_NEW`).
2. Файл парсится и валидируется (`ImportFileParser`, Bean Validation).
3. `TwoPhaseCoordinator` выполняет 2PC:
   - **Phase 1 (`PREPARE`)**: `MinioTwoPhaseParticipant` загружает файл в `pending/<txId>/<fileName>`; `DatabaseTwoPhaseParticipant` открывает `SERIALIZABLE`-транзакцию, вставляет объекты, обновляет `ImportOperation` и вызывает `entityManager.flush()`.
   - **Phase 2 (`COMMIT` / `ROLLBACK`)**: MinIO переносит объект в `committed/op-<id>/<txId>/<fileName>` и удаляет `pending/...`; затем PostgreSQL фиксирует транзакцию. При любой ошибке оба участника откатываются в обратном порядке.
4. При ошибке сериализации (`40001`) `RouteImporter` повторяет 2PC-транзакцию с экспоненциальной паузой.
5. `GET /api/imports/{id}/file` — скачивание исходного файла (доступно владельцу или `ADMIN`).

## REST API

| Метод | URL | Описание |
|---|---|---|
| GET/POST/PUT/DELETE | `/api/routes[/{id}]`, `/api/locations[/{id}]`, `/api/coordinates[/{id}]` | CRUD сущностей |
| GET/POST | `/api/special/*` | специальные операции над маршрутами |
| POST/GET | `/api/imports` | импорт файла (2PC) / история импорта |
| GET | `/api/imports/{id}/file` | скачать файл импорта из MinIO/S3 |
| GET | `/api/cache/stats` | статистика L2 JPA Cache (Infinispan) |
| PUT | `/api/cache/logging` | включить/отключить AOP-логирование (`{"enabled": true\|false}`) |
| POST | `/api/cache/clear` | очистить L2-кэш |
| GET/PUT | `/api/users`, `/api/users/{username}/role` | управление ролями (`ADMIN`) |

## Ошибки

Формат: `{"timestamp", "status", "error", "message", "path", "fieldErrors"}`.

| error | HTTP | Когда |
|---|---|---|
| `VALIDATION_FAILED`, `MALFORMED_REQUEST`, `BAD_REQUEST` | 400 | неверные данные или запрос |
| `IMPORT_FAILED` | 400 | ошибки в файле импорта (по записям в `fieldErrors`) |
| `UNAUTHORIZED`, `INVALID_CREDENTIALS`, `INVALID_REFRESH_TOKEN` | 401 | нет входа или неверные данные входа |
| `FORBIDDEN` | 403 | чужой объект или нет прав |
| `NOT_FOUND` | 404 | объект или файл не найден |
| `RESOURCE_IN_USE`, `USERNAME_TAKEN`, `CONSTRAINT_VIOLATION` | 409 | объект используется, логин занят, нарушено ограничение БД |
| `VERSION_CONFLICT`, `UNIQUENESS_VIOLATION`, `TRANSACTION_CONFLICT` | 409 | конфликт версий, уникальности или сериализации |
| `STORAGE_UNAVAILABLE` | 503 | недоступно файловое хранилище MinIO/S3 |
| `INTERNAL_ERROR` | 500 | непредвиденная ошибка (в т. ч. симуляция `RuntimeException` в 2PC) |
