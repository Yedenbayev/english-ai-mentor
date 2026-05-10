# KNOWLEDGE.md — Индекс знаний проекта

> Центральный индекс архитектуры, решений и эволюции проекта **english-ai-mentor**.
> **Принцип**: индекс, не дубликат — ссылайся на RF/HL/RES, не копируй их содержимое.

---

## 0. Философия и принципы

| # | Принцип | Источник |
|---|---------|----------|
| P1 | TFW: трейсы как побочный продукт работы — каждое решение фиксируется в HL/TS/RES/RF | RES MENTOR-1 |
| P2 | Греенфилд — не повод для кучи placeholder'ов: создаём только то, что обосновано RES | RES MENTOR-1, D6 |

---

## 1. Карта архитектуры

> Высокоуровневое представление компонентов и их связей.

### Компоненты (актуально после MENTOR-2 Phase A)

| Компонент | Описание | Ключевые файлы |
|-----------|----------|----------------|
| Spring Boot App | Entry-point приложения, CLI-режим (`web-application-type: none`) | `src/main/java/kz/mentor/englishaimentor/EnglishAiMentorApplication.java` |
| Конфигурация | `application.yml` — datasource SQLite, Liquibase, web disabled, Hikari FK pragma init-sql, docker-compose disabled | `src/main/resources/application.yml` |
| Persistence | SQLite (`./data/mentor.db`) + Liquibase changelog + Plain `JdbcClient` repository pattern | `src/main/resources/db/changelog/db.changelog-master.xml` |
| Доменная модель | Java records `Session`, `Message`; `MessageRole` — nested enum в `Message` (D-A8 grouping) | `src/main/java/kz/mentor/englishaimentor/session/Session.java`, `Message.java` |
| Репозитории | `SessionRepository`, `MessageRepository` на `JdbcClient`; `@Transactional` save/update/delete; INSERT-id через `SELECT last_insert_rowid()`; ISO-8601 timestamps | `src/main/java/kz/mentor/englishaimentor/session/SessionRepository.java`, `MessageRepository.java` |
| Integration tests | `@SpringBootTest` + file-based SQLite в `target/test-data/test-...-${random.uuid}.db`; обязательный `shouldEnforceForeignKey()` test-guard | `src/test/java/kz/mentor/englishaimentor/session/*IntegrationTest.java` |
| LLM-клиент | `OpenAiChatClient` через Spring `RestClient` (без Starter'ов OpenAI) | `src/main/java/kz/mentor/englishaimentor/llm/*` |
| CLI Runner | Vanilla `Scanner` REPL в `ApplicationRunner`; отключен в тестов через `@Profile("!test")` | `src/main/java/kz/mentor/englishaimentor/cli/CliRunner.java` |
| Оркестрация | `SessionService`, `ChatService` связывают БД и LLM. | `src/main/java/kz/mentor/englishaimentor/service/*` |
| REST API | `spring-boot-starter-webmvc` присутствует в pom, но отключён через `spring.main.web-application-type: none`. Web возвращается отдельной задачей при необходимости. | _dormant_ |
| Static / Templates | `src/main/resources/static`, `templates` | _пусто (web disabled)_ |

### Решения по архитектуре

| # | Решение | Обоснование | Источник |
|---|---------|-------------|----------|
| D1 | TFW v0.8.7 как методология процесса | Свежий starter, нет legacy | RES MENTOR-1 D1 |
| D2 | Префикс задач: `MENTOR` | Совпадает с groupId `kz.mentor` | RES MENTOR-1 D2 |
| D3 | Язык артефактов: русский | По выбору пользователя | RES MENTOR-1 D3 |
| D4 | Verify-команда: `./mvnw clean install` | Maven Wrapper в репо, полный билд+тесты | RES MENTOR-1 D4 |
| D5 | Adapter: Claude Code (`CLAUDE.md`, `.claude/commands/`) | Текущий инструмент пользователя | RES MENTOR-1 D5 |
| D6 | Persistence stack: **Plain `JdbcClient` + Liquibase + xerial sqlite-jdbc**. Spring Data JDBC structurally eliminated (нет SQLite dialect → app не стартует). JPA + community dialect — fallback. | RES iter1 D-R1, RF MENTOR-2/phase-a D-A1 |
| D7 | PK columns в Liquibase XML — `<column type="INTEGER"><constraints primaryKey="true" nullable="false"/></column>` **БЕЗ `autoIncrement="true"`**. Liquibase + SQLite generates `AUTOINCREMENT AUTOINCREMENT` (Issue #2362). SQLite `INTEGER PRIMARY KEY` уже rowid alias. | RES iter2 D-R7, RF MENTOR-2/phase-a D-A4 |
| D8 | Auto-generated id retrieve — через `SELECT last_insert_rowid()` после INSERT, **НЕ** через `KeyHolder` / `getGeneratedKeys()`. xerial issue #996 — fragility. Применяется внутри `@Transactional` для single-connection scope. | RES iter2 D-R10, RF MENTOR-2/phase-a D-A5 + D1 (`@Transactional`) |
| D9 | FK enforcement — `spring.datasource.hikari.connection-init-sql: PRAGMA foreign_keys=ON` (per-connection). **Mandatory test-guard:** `shouldEnforceForeignKey()` ловит regression если pragma не применилась. | RES iter2 D-R8, RF MENTOR-2/phase-a D-A6 |
| D10 | Integration tests на **file-based** SQLite (`target/test-data/test-...-${random.uuid}.db`), не `:memory:` (per-connection database в Hikari pool → таблицы Liquibase невидны другим connections). `@BeforeAll Files.createDirectories(...)`. | RES iter2 D-R11, RF MENTOR-2/phase-a D-A7 |
| D11 | Timestamp serialization (xerial sqlite-jdbc) — через `Instant.toString()` (ISO-8601 String) на INSERT и `Instant.parse(rs.getString(...))` на read. **НЕ** `Timestamp.from(Instant)` — xerial хранит как epoch-millis, но `getTimestamp()` парсит как text → two-way mismatch. | RF MENTOR-2/phase-a D2 (FC15) |
| D12 | `@Transactional` обязателен на всех mutating-методах `JdbcClient` репозиториев (`save`, `update`, `delete*`). Без него Spring может взять две connection из pool для INSERT и `last_insert_rowid()` → wrong id. Read-only методы — без `@Transactional`. | RF MENTOR-2/phase-a D1 (FC16) |
| D13 | LLM-интеграция через легковесный Spring `RestClient` без Starter'ов OpenAI или Spring AI | RF MENTOR-2/phase-b D1. Снижает количество транзитивных зависимостей и упрощает конфигурацию |
| D14 | Отключение CLI (`ApplicationRunner`) в `@SpringBootTest` | RF MENTOR-2/phase-c. Избегает зависания тестов из-за `Scanner.nextLine()` через использование `@Profile("!test")` и отключение свойства `app.cli.enabled`. |

---

## 2. Ключевые артефакты

> Самые важные task-артефакты для понимания проекта. Читай их первыми.

| Task | Заголовок | Артефакт | Почему важно |
|------|-----------|----------|--------------|
| MENTOR-1 | TFW Init | [RES MENTOR-1](tasks/MENTOR-1__tfw_init/RES__MENTOR-1__tfw_init.md) | Стартовое состояние, fact candidates, открытые направления |
| MENTOR-2 | LLM Mentor CLI MVP — Master | [HL MENTOR-2](tasks/MENTOR-2__llm_mentor_cli/HL-MENTOR-2__llm_mentor_cli.md) | Master HL для всего MVP (3 фазы); §4 Phase A/B/C deliverables, §11 strategic insights S1-S12 |
| MENTOR-2 | Research iter1 — architectural pivot | [RES iter1](tasks/MENTOR-2__llm_mentor_cli/research/iter1/RES.md) | Spring Data JDBC eliminated for SQLite; D-R1..D-R6 (JdbcClient + Vanilla CLI + Strict OpenAI) |
| MENTOR-2 | Research iter2 — production gotchas | [RES iter2](tasks/MENTOR-2__llm_mentor_cli/research/iter2/RES.md) | D-R7..D-R13: PK без autoIncrement, last_insert_rowid, FK pragma, file-based test DB, explicit starter-jdbc, concrete schema, 8-files grouping |
| MENTOR-2 / Phase A | Persistence Foundation — RF | [RF Phase A](tasks/MENTOR-2__llm_mentor_cli/phase-a/RF__phase-a__persistence_foundation.md) | Фактический интерфейс репозиториев + concrete schema; **источник правды для Phase B/C TS** (читать RF, не TS) |
| MENTOR-2 / Phase A | Persistence Foundation — REVIEW | [REVIEW Phase A](tasks/MENTOR-2__llm_mentor_cli/phase-a/REVIEW__phase-a__persistence_foundation.md) | Verdict APPROVE; tech debt TD-2..TD-6; FC22-FC23 review-derived |

---

## 3. Legacy & Deprecation

> Что было удалено / заморожено / заменено — и почему.

| Item | Status | When | Replacement | Source |
|------|--------|------|-------------|--------|
| `src/main/resources/application.properties` | Deleted | 2026-05-10 (MENTOR-2 Phase A) | `application.yml` — содержит datasource SQLite, Liquibase, web=none, FK pragma init-sql, docker-compose disabled | [RF Phase A](tasks/MENTOR-2__llm_mentor_cli/phase-a/RF__phase-a__persistence_foundation.md) §1 Deleted Files |
| Spring Data JDBC для SQLite-проектов | Eliminated (research finding) | 2026-05-10 (RES iter1) | Plain `JdbcClient` (рекомендуется) ИЛИ JPA + `hibernate-community-dialects` (fallback) | [RES iter1 D-R1](tasks/MENTOR-2__llm_mentor_cli/research/iter1/RES.md) — distribution не содержит SQLite dialect, app не стартует. **НЕ предлагать** Spring Data JDBC в будущих SQLite-задачах. |
| Spring Boot Docker Compose автозапуск | Disabled (workaround) | 2026-05-10 (MENTOR-2 Phase A) | `spring.docker.compose.enabled: false` в `application.yml` | [TECH_DEBT.md TD-1, TD-2](TECH_DEBT.md). Зависимость в pom.xml остаётся; чистая resolution — отдельная задача. |
| `Timestamp.from(Instant)` для SQLite через xerial sqlite-jdbc | Avoided (anti-pattern для проекта) | 2026-05-10 (MENTOR-2 Phase A) | `Instant.toString()` на INSERT + `Instant.parse(rs.getString(...))` на read (ISO-8601) | [RF Phase A D2 / FC15](tasks/MENTOR-2__llm_mentor_cli/phase-a/RF__phase-a__persistence_foundation.md). Two-way mismatch: xerial хранит как epoch-millis, читает как text → ParseException. |
| Spring `KeyHolder` / `getGeneratedKeys()` для SQLite через xerial | Avoided (fragility) | 2026-05-10 (MENTOR-2 Phase A) | `SELECT last_insert_rowid()` после INSERT внутри `@Transactional` | [D8 / FC9](tasks/MENTOR-2__llm_mentor_cli/research/iter2/RES.md), xerial issue #996 |
| Liquibase `<column ... autoIncrement="true"/>` для SQLite primary key | Avoided (Liquibase bug) | 2026-05-10 (MENTOR-2 Phase A) | Drop attribute — `<column type="INTEGER"><constraints primaryKey="true" nullable="false"/></column>`; SQLite автоматически делает rowid alias | [D7 / FC8](tasks/MENTOR-2__llm_mentor_cli/research/iter2/RES.md), Liquibase Issue #2362 |
| `:memory:` SQLite в integration-тестах | Avoided (anti-pattern) | 2026-05-10 (MENTOR-2 Phase A) | File-based SQLite в `target/test-data/test-...-${random.uuid}.db` | [D10 / FC10](tasks/MENTOR-2__llm_mentor_cli/research/iter2/RES.md). `:memory:` per-connection в Hikari pool → таблицы невидны между connections. |

---

## 4. Project Facts

> Индекс верифицированных знаний. Детали в `knowledge/` topic files.
> Обновляется через `/tfw-knowledge`.

| Category | Count | Topic File |
|----------|-------|------------|
| _(до первой консолидации `/tfw-knowledge`)_ | 0 | — |

---

> **Maintenance**: файл обновляется через workflow `tfw-docs` после каждого REVIEW.
> См. `.tfw/workflows/docs.md`.
