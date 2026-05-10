# TECH_DEBT — Регистр технического долга

> Открытый список технического долга проекта **english-ai-mentor**.
> Обновляется через workflow `tfw-docs` после каждого REVIEW.

---

## Открытый долг

| # | Заголовок | Severity | Описание | Источник | Дата |
|---|-----------|----------|----------|----------|------|
| TD-1 | Пустой `compose.yaml` | low | `services: { }` — Spring Boot Docker Compose support активируется автоматически. Phase A смягчил через `spring.docker.compose.enabled: false` в `application.yml` (см. TD-2), но pom.xml зависимость остаётся. Resolution: либо удалить зависимость, либо наполнить `compose.yaml` реальным сервисом. | RES MENTOR-1 H2, FC10 | 2026-05-10 |
| TD-2 | `spring-boot-docker-compose` runtime зависимость не используется | low | Phase A workaround: `spring.docker.compose.enabled: false` в `application.yml`. Чистая resolution (удалить из pom.xml) blocked TD-1. Backlog — обработать совместно с TD-1 после Phase C если потребуются shared services. | RF MENTOR-2/phase-a §5 #1 | 2026-05-10 |
| TD-3 | Production `./data/` не создаётся автоматически | medium | Первый запуск без `mkdir -p data` падает `SQLiteException: unable to open database file`. Фикс: либо `Files.createDirectories(Paths.get("data"))` в `EnglishAiMentorApplication.main()` до `SpringApplication.run`, либо README quickstart явно указывает создать директорию. Запланировано на Phase C (README quickstart). | RF MENTOR-2/phase-a §5 #2 | 2026-05-10 |
| TD-4 | `pom.xml` не задаёт `<encoding>UTF-8</encoding>` | low | Наследуется platform encoding — на UTF-8 системах не проблема, hidden risk на Windows / non-UTF-8 окружении. MVP не cross-platform. | RF MENTOR-2/phase-a §5 #3 | 2026-05-10 |
| TD-5 | Дублирование `@BeforeAll Files.createDirectories(...)` в 4 test-classes | low | 3 integration-теста + bootstrap test содержат идентичные 3-line блоки. Рефактор через `AbstractIntegrationTest` base class или JUnit 5 `Extension` — при добавлении 4-го integration-теста (Phase B/C). | RF MENTOR-2/phase-a §5 #4 | 2026-05-10 |
| TD-6 | Hikari `maximum-pool-size: 2` без WAL mode | low | SQLite single-writer + малый pool — приемлемо для CLI MVP, но при будущей multi-user конфигурации (Phase D+) потребуется `PRAGMA journal_mode=WAL` + увеличить pool-size. Out of scope MVP. | RF MENTOR-2/phase-a §5 #5 | 2026-05-10 |
| TD-7 | Логи Liquibase засоряют CLI вывод при старте | low | Liquibase выводит логи инициализации (INFO) прямо в CLI перед выводом приветствия `english-ai-mentor`. В будущем следует настроить уровень логирования Spring Boot на WARN. | RF MENTOR-2/phase-c §5 #1 | 2026-05-10 |
| TD-8 | Отсутствие тестов сборки фабрики RestClient | medium | `MockRestClientConfig` скрывает production логику сборки JdkClientHttpRequestFactory с таймаутами. | RF MENTOR-2/phase-b §5 #2 | 2026-05-10 |
| TD-9 | LlmErrorKind.PARSING используется не по назначению | low | Ошибка PARSING бросается при пустом массиве `choices`, что не является ошибкой парсинга JSON, но оставлено для совместимости с TS. | RF MENTOR-2/phase-b §5 #4 | 2026-05-10 |

---

## Закрытый долг

| # | Заголовок | Closed in | Дата |
|---|-----------|-----------|------|
| _(пусто)_ | — | — | — |

---

## Severity

- **critical** — блокирует прод/билд
- **high** — серьёзно мешает разработке или вызывает риски в проде
- **medium** — заметно увеличивает стоимость изменений
- **low** — мелкие неудобства, легко обойти
