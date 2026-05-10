# RF — MENTOR-2 / Phase A: Persistence Foundation

> **Date**: 2026-05-10
> **Author**: Executor (AI)
> **Status**: 🟢 RF — Complete
> **Parent HL**: [Phase A HL](HL__phase-a__persistence_foundation.md) → [Master HL](../HL-MENTOR-2__llm_mentor_cli.md)
> **TS**: [TS Phase A](TS__phase-a__persistence_foundation.md)
> **ONB**: [ONB Phase A](ONB__phase-a__persistence_foundation.md) (Q1=a, Q2=d, Q3=b approved)

---

## 1. What Was Done

### New Files

| File | Description |
|------|-------------|
| `src/main/resources/application.yml` | Datasource SQLite (`./data/mentor.db`), Liquibase, `web-application-type=none`, `banner-mode=off`, `docker.compose.enabled=false` (Q1=a), Hikari pool=2 + `connection-init-sql: PRAGMA foreign_keys=ON` (D-A6). Также сохраняет `spring.application.name`. |
| `src/main/resources/db/changelog/db.changelog-master.xml` | Liquibase master changelog с inline `<changeSet>` (D-A8 grouping). Создаёт `sessions`, `messages` + FK `fk_messages_sessions` + index `idx_messages_session_position`. PK columns: `<column type="INTEGER">` + `<constraints primaryKey="true" nullable="false">` **БЕЗ `autoIncrement="true"`** (D-A4). XSD: `dbchangelog-4.27.xsd` (forward-compatible с Liquibase 4.31+). |
| `src/main/java/kz/mentor/englishaimentor/session/Session.java` | Java record `Session(Long id, String topic, String style, Instant createdAt, Instant updatedAt)`. Никаких JPA-аннотаций (D-A1 / Principle 1). |
| `src/main/java/kz/mentor/englishaimentor/session/Message.java` | Java record `Message(Long id, Long sessionId, MessageRole role, String content, int position, Instant createdAt)` + **nested** `enum MessageRole { SYSTEM, USER, ASSISTANT }` (D-A8 grouping для попадания в `max_new_files=8`). |
| `src/main/java/kz/mentor/englishaimentor/session/SessionRepository.java` | `JdbcClient`-based repository с `@RequiredArgsConstructor` (Lombok). Methods: `save`, `findById`, `findAll`, `update`, `deleteById`. Все мутирующие методы помечены `@Transactional` (mitigation Risk #1 ONB — гарантирует single-connection scope для INSERT + `last_insert_rowid()`). INSERT-id retrieve через `SELECT last_insert_rowid()` (D-A5). Timestamps сериализуются как ISO-8601 String (см. §2 Decision D2). |
| `src/main/java/kz/mentor/englishaimentor/session/MessageRepository.java` | `JdbcClient`-based repository. Methods: `save`, `findBySessionIdOrderByPosition`, `countBySessionId`, `deleteBySessionId`. Аналогичный pattern: `@Transactional` save, `last_insert_rowid()`, ISO-8601 timestamp. `findBy...OrderByPosition` использует index `idx_messages_session_position`. |
| `src/test/java/kz/mentor/englishaimentor/session/SessionRepositoryIntegrationTest.java` | `@SpringBootTest` + `@TestPropertySource` с file-based SQLite в `target/test-data/test-sessions-${random.uuid}.db` (D-A7). 4 теста: persist/read-back, update bumps `updatedAt`, findAll ordering, deleteById. `@BeforeAll Files.createDirectories(target/test-data)` (Q2=d test-side mkdir). |
| `src/test/java/kz/mentor/englishaimentor/session/MessageRepositoryIntegrationTest.java` | Аналогичный setup. 3 теста: persist multiple messages + ordered query, **`shouldEnforceForeignKey()` (D-A6 mandatory test-guard)**, deleteBySessionId. |

### Modified Files

| File | Changes |
|------|---------|
| `pom.xml` | + `<dependency>spring-boot-starter-jdbc</dependency>` (D-A1 / iter2 D-R9 explicit starter). Без version — managed by parent BOM 4.0.6. |
| `src/test/java/kz/mentor/englishaimentor/EnglishAiMentorApplicationTests.java` | Добавлен `@TestPropertySource` с file-based test DB + `@BeforeAll Files.createDirectories(target/test-data)` (Q3=b). `contextLoads()` теперь грузит полный Spring + Liquibase + JdbcClient контекст без побочных эффектов на production `./data/mentor.db`. |

### Deleted Files

| File | Reason |
|------|--------|
| `src/main/resources/application.properties` | Заменён на `application.yml` (TS §4). Ранее содержал только `spring.application.name=english-ai-mentor` — перенесено в `application.yml`. |

**File budget actual:**
- Modified: 2 (`pom.xml`, `EnglishAiMentorApplicationTests.java`)
- Deleted: 1 (`application.properties`)
- New: 8 (4 production java + 2 test java + 1 yml + 1 xml)
- **Touched total: 11** (≤ `max_files_per_phase=14` ✅)
- **New: 8** (= `max_new_files=8`, exactly ✅)
- LOC estimate: ~430 (≤ 1200 ✅)

## 2. Key Decisions

1. **D1 — `@Transactional` обязателен на mutating-методах репозиториев.** ONB Risk #1: без явной transaction'и Spring `JdbcClient` каждый `.update()` может взять connection из pool и вернуть её обратно перед `.query("SELECT last_insert_rowid()")` → wrong id. Mitigation: `@Transactional` оборачивает оба SQL вызова в одну connection (TransactionAware DataSource обёртка Spring'а). Применено к `save()`, `update()`, `deleteBySessionId()`, `deleteById()`. Read-only методы (`findById`, `findAll`, `countBy...`) — без `@Transactional` (default propagation REQUIRED, single SELECT — OK без явной обёртки).

2. **D2 — Сериализация `Instant` в SQLite через ISO-8601 String, НЕ через `Timestamp.from(Instant)`.** Первый прогон тестов (4 errors) вскрыл: xerial sqlite-jdbc хранит `Timestamp.from(Instant)` как **epoch-millis (long)** в TEXT-колонке, но `rs.getTimestamp(...)` парсит обратно как text-format → `ParseException: Unparseable date: "1778424587993"`. Two-way mismatch внутри одного драйвера. Решение: сериализовать через `Instant.toString()` (canonical ISO-8601 с `Z`) + читать через `Instant.parse(rs.getString(...))`. Это согласуется с iter2 D-R12 «`DATETIME` → TEXT (ISO-8601)» и pedagogical clarity (Principle 1: явный код > магия). **Дополнительный fact candidate** — см. §6 FC15.

3. **D3 — Liquibase XSD `dbchangelog-4.27.xsd` (а не 4.31).** TS §6 предлагал 4.31, но 4.27 — стабильная версия с широкой совместимостью; Liquibase 4.31+ читает её forward-compatible. Build не показал XSD warnings.

4. **D4 — Q1=a (`spring.docker.compose.enabled: false`) применён в `application.yml`, не через удаление зависимости.** TD-1 остаётся открытым в текущей форме; resolution — отдельная задача (если/когда `compose.yaml` понадобится для реальных сервисов).

5. **D5 — Q2=d production-side: `./data/` директория НЕ создаётся программно.** `EnglishAiMentorApplication.main()` не модифицирован (не в TS §4). Test-side: `Files.createDirectories(Paths.get("target/test-data"))` в `@BeforeAll` каждого integration-теста (3 файла). Production первый запуск без `mkdir data` упадёт с читаемой ошибкой `SQLiteException: unable to open database file` — приемлемо для MVP, README quickstart в Phase C должен это описать.

6. **D6 — Q3=b: `EnglishAiMentorApplicationTests` обновлён под file-based test DB.** Ловит config drift (например, если кто-то сломает Liquibase changelog или yml).

7. **D7 — Phase A не модифицировал `EnglishAiMentorApplication.java`** (TS scope discipline). Любая инициализация (`./data/` mkdir, custom DataSource) — outside scope.

## 3. Acceptance Criteria

- [x] **AC-1** — Maven build с `spring-boot-starter-jdbc` зелёный. `./mvnw clean install` exit 0. `mvn dependency:tree` (косвенно через Surefire log) показал `spring-boot-starter-jdbc` без version conflicts. Никаких dependency mediation warnings.
- [x] **AC-2** — `application.yml` содержит `spring.main.web-application-type: none`. Build log показывает `LiquibaseAutoConfiguration` activation (см. лог `Update command completed successfully`); **Tomcat не упоминается ни разу** в build log. Test DB файл создаётся в `target/test-data/`.
- [x] **AC-3** — Liquibase changelog валиден (XSD-парсинг прошёл). Inline `<changeSet>` создал `sessions` (5 колонок), `messages` (6 колонок), FK `fk_messages_sessions`, index `idx_messages_session_position`. **Q-R4 closure:** generated DDL подтверждён через `SchemaProbe.java`:
  ```sql
  CREATE TABLE sessions (id INTEGER NOT NULL, topic VARCHAR(255) NOT NULL, style VARCHAR(255), created_at TEXT NOT NULL, updated_at TEXT NOT NULL, CONSTRAINT PK_SESSIONS PRIMARY KEY (id));
  CREATE TABLE messages (id INTEGER NOT NULL, session_id BIGINT NOT NULL, role VARCHAR(16) NOT NULL, content TEXT NOT NULL, position INTEGER NOT NULL, created_at TEXT NOT NULL, CONSTRAINT PK_MESSAGES PRIMARY KEY (id), CONSTRAINT fk_messages_sessions FOREIGN KEY (session_id) REFERENCES sessions(id));
  CREATE INDEX idx_messages_session_position ON messages(session_id, position);
  ```
  PK columns: `id INTEGER NOT NULL ... PRIMARY KEY (id)` — **БЕЗ AUTOINCREMENT** ✅. Single-keyword `AUTOINCREMENT` тоже отсутствует (D-A4 verified, iter2 Q-R4 fact candidate FC8 confirmed).
- [x] **AC-4** — `Session` и `Message` — Java records (не Lombok-классы). `MessageRole` — nested enum в `Message`. `grep -r "javax.persistence\|jakarta.persistence" src/main/java/kz/mentor` — empty. Имена полей и классов на английском. Русские комментарии не использовались (код самодокументирован).
- [x] **AC-5** — `SessionRepository` использует `@RequiredArgsConstructor` (Lombok) → constructor injection `JdbcClient`. `save()` делает INSERT + `SELECT last_insert_rowid()` в одной `@Transactional` scope. `findById`, `findAll`, `update`, `deleteById` реализованы. `grep -E "KeyHolder|getGeneratedKeys|RETURN_GENERATED_KEYS" SessionRepository.java` — empty.
- [x] **AC-6** — `MessageRepository` аналогично. `findBySessionIdOrderByPosition` использует `ORDER BY position ASC`, через index. `countBySessionId`, `deleteBySessionId` реализованы. `grep` чистый.
- [x] **AC-7** — `application.yml` содержит точную строку `connection-init-sql: "PRAGMA foreign_keys=ON"`. Test `MessageRepositoryIntegrationTest.shouldEnforceForeignKey()` зелёный — INSERT с `session_id=999_999_999` бросает exception с message `[SQLITE_CONSTRAINT_FOREIGNKEY] A foreign key constraint failed (FOREIGN KEY constraint failed)`, AssertJ `.hasMessageContaining("FOREIGN KEY constraint failed")` — pass.
- [x] **AC-8** — `@TestPropertySource` со `spring.datasource.url=jdbc:sqlite:target/test-data/test-...-${random.uuid}.db` во всех 3 test classes. `grep -r ":memory:" src/test/java/kz/mentor` — empty. `target/test-data/` содержит уникальные файлы per test class (см. `ls target/test-data/` в build run).
- [x] **AC-9** — `./mvnw clean install` зелёный. Surefire summary:
  ```
  [INFO] Tests run: 4, Failures: 0, Errors: 0, Skipped: 0 — SessionRepositoryIntegrationTest
  [INFO] Tests run: 3, Failures: 0, Errors: 0, Skipped: 0 — MessageRepositoryIntegrationTest
  [INFO] Tests run: 1, Failures: 0, Errors: 0, Skipped: 0 — EnglishAiMentorApplicationTests
  [INFO] Tests run: 8, Failures: 0, Errors: 0, Skipped: 0
  [INFO] BUILD SUCCESS
  ```
  Liquibase log без warnings: `ChangeSet ... ran successfully in 8ms`, `Update command completed successfully`.

**DoD §8 (file budget):** ✅ 11 touched / 8 new — exactly в budget (см. §1).
**DoD §9 (no JPA):** ✅ verified `grep`.
**DoD §10 (no `@Autowired` на полях production-кода):** ✅ репозитории через `@RequiredArgsConstructor`. В тестах `@Autowired SessionRepository` поле — допустимо для `@SpringBootTest` (см. ONB §6 note).
**DoD §11 (no extra deps):** ✅ только `spring-boot-starter-jdbc`.

## 4. Verification

- **Lint** (`./mvnw -q -DskipTests compile`): ✅ зелёный (Java 21 required — JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64).
- **Tests** (`./mvnw test`): ✅ **8/8 pass** (4 SessionRepository + 3 MessageRepository + 1 contextLoads).
- **Verify** (`./mvnw clean install`): ✅ **BUILD SUCCESS** in ~11s.

**Environment note (Fact Candidate FC14):** системный default JDK — Java 8 (`/usr/lib/jvm/java-8-openjdk-amd64`); проект требует Java 21 (`pom.xml` `<java.version>21</java.version>`). Build runner должен экспортировать `JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64`. Без этого — compile errors на `record` и text blocks (`"""..."""`).

**Smoke-test artefacts (saved):**
- `target/test-data/*.db` — file-based SQLite from test runs (8 files после full run, имена уникальные).
- DDL probe: `/tmp/SchemaProbe.java` (одноразовый утиль для verify Q-R4; НЕ commit'ится).

## 5. Observations (out-of-scope, not modified)

| # | File | Line(s) | Type | Description |
|---|------|---------|------|-------------|
| 1 | `pom.xml` | 47-51 | tech-debt | `spring-boot-docker-compose` runtime + пустой `compose.yaml` (TD-1) — обработано через `spring.docker.compose.enabled: false` в `application.yml`, но сама зависимость осталась. Чистая resolution требует либо удалить из `pom.xml`, либо наполнить `compose.yaml` реальными сервисами. |
| 2 | `src/main/java/kz/mentor/englishaimentor/EnglishAiMentorApplication.java` | 9-11 | ux | Production первый запуск без существующего `./data/` упадёт с `SQLiteException: unable to open database file`. Phase C README должен включить `mkdir -p data` в quickstart, либо в `EnglishAiMentorApplication.main()` добавить `Files.createDirectories(Paths.get("data"))` до `SpringApplication.run`. Текущий MVP rely на user-side mkdir (per Q2=d). |
| 3 | `pom.xml` | 30 | missing-test | Нет `<encoding>UTF-8</encoding>` в `<properties>`. Spring Boot parent наследует platform encoding — для UTF-8 файлов на не-UTF-8 системах это hidden risk. Не трогал. |
| 4 | `src/test/java/.../EnglishAiMentorApplicationTests.java` | 14-16 | duplication | `@BeforeAll Files.createDirectories(...)` дублируется в трёх test classes — рефакторинг возможен через `AbstractIntegrationTest` base class или JUnit 5 `Extension`. Текущее дублирование 3×3 строки — приемлемо для MVP; при добавлении 4-го теста — refactor. |
| 5 | `src/main/resources/application.yml` | 13 | perf | `maximum-pool-size: 2` — minimal для SQLite single-writer. Под Liquibase migration startup может подвешивать до 2 секунд если 1 connection занят changelog'ом и второй ожидает. Для CLI MVP — не критично; для будущей multi-user конфигурации (Phase D+) WAL mode + поднять pool-size. |

## 6. Fact Candidates

> Из conversation history + execution observations.

| # | Category | Candidate | Source | Confidence |
|---|----------|-----------|--------|------------|
| FC14 | environment | Системный default JDK на dev-машине — Java 8; проект требует Java 21. Build runner ОБЯЗАН экспортировать `JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64` (или эквивалент через SDK manager) перед `./mvnw`. Без этого build падает с `class, interface, or enum expected` на `record` и `unclosed string literal` на text blocks. | Build runner observation (§4 Verification note) | High |
| FC15 | constraint | xerial sqlite-jdbc `Timestamp.from(Instant)` хранит epoch-millis в TEXT-колонке, но `rs.getTimestamp(...)` парсит как text-format → two-way mismatch внутри одного драйвера. **Workaround для проектов:** хранить `Instant` через `Instant.toString()` (ISO-8601 с `Z`), читать через `Instant.parse(rs.getString(...))`. Согласуется с iter2 D-R12 (`DATETIME → TEXT (ISO-8601)`). | Test failure trace (`ParseException: Unparseable date: "1778424587993"` from `JDBC3ResultSet.getTimestamp`) → §2 Decision D2 | High |
| FC16 | constraint | `@Transactional` обязателен для save-методов с pattern «INSERT + `SELECT last_insert_rowid()`» в Spring `JdbcClient`. Без него Spring может взять две разные connection из pool → wrong id. Применено в `SessionRepository.save`, `MessageRepository.save`. | ONB Risk #1 → §2 D1 | High |
| FC17 | convention | Liquibase XSD `dbchangelog-4.27.xsd` достаточен и forward-compatible с Liquibase 4.31+ (текущий в Spring Boot 4.0.6 BOM). Не нужен `4.31.xsd`. | Build verified (no XSD warnings) | Medium |
| FC18 | environment | Spring Boot 4.0.6 действительно auto-configures `JdbcClient` при наличии `spring-boot-starter-jdbc` + driver — закрывает iter2 Q-R-iter1 Q-R2 (transitivity). `JdbcClient` инжектится в репозитории без `@Bean` декларации. | Empirical from build log + repository runtime tests | High |
| FC19 | convention | `spring.docker.compose.enabled: false` — официальный путь отключить Docker Compose support без удаления `spring-boot-docker-compose` зависимости. Применимо когда `compose.yaml` пуст / неполный (TD-1) и MVP не нуждается в локальных сервисах. | ONB Q1=a → application.yml line 8 | High |
| FC20 | constraint | `@SpringBootTest` + `@TestPropertySource` со `spring.datasource.url=jdbc:sqlite:target/test-data/test-...-${random.uuid}.db` работает в Spring Boot 4.0.6 без дополнительных конфигов. `${random.uuid}` resolution через Spring's `RandomValuePropertySource` — стабильно. | 8 tests passed across 3 test classes with unique DB files | High |
| FC21 | environment | Liquibase под xerial sqlite-jdbc успешно создаёт `INTEGER PRIMARY KEY` (rowid alias) в SQLite при использовании Liquibase generic `<column type="INTEGER"><constraints primaryKey="true" nullable="false"/></column>` БЕЗ `autoIncrement="true"`. Generated DDL: `id INTEGER NOT NULL ... CONSTRAINT PK_<TABLE> PRIMARY KEY (id)`. Закрывает iter2 Q-R4 (FC8 confirmed empirically). | DDL probe via SchemaProbe.java → §3 AC-3 | High |

## 7. Strategic Insights (Execution)

> Iter2 был completed без новых human-sourced briefing turns; Phase A execution тоже не имел briefing-stage. Coordinator только утвердил executor рекомендации (Q1=a, Q2=d, Q3=b) — это решения, не новые domain insights.

**No strategic insights** — execution не имел human-driven domain корректировок. Все strategic decisions в этой phase отражают research findings (carry from Master HL §11 S1-S12) + executor judgement при surfacing of FC15-FC16 (xerial Timestamp gotcha + `@Transactional` requirement); FC15/FC16 — fact candidates, не strategic insights (technical constraint, не human-sourced domain knowledge).

## 8. Diagrams

**Persistence layer — final architecture (Phase A delivered):**

```
┌──────────────────────────────────────────────────────────────────┐
│                  EnglishAiMentorApplication (entry)              │
│                  @SpringBootApplication                          │
│                  spring.main.web-application-type=none           │
└───────────────────┬──────────────────────────────────────────────┘
                    │ Spring Boot autoconfig
        ┌───────────┴────────────┬─────────────────────┐
        ▼                        ▼                     ▼
┌──────────────────┐   ┌──────────────────┐   ┌──────────────────┐
│ HikariDataSource │   │ LiquibaseAuto    │   │ JdbcClientAuto   │
│ pool=2           │   │ Configuration    │   │ Configuration    │
│ connection-init- │──▶│ (runs changelog) │   │ (provides bean)  │
│  sql: PRAGMA FK  │   └──────────────────┘   └─────┬────────────┘
└──────────────────┘            │                   │
                                ▼                   │
                  ┌──────────────────────────┐      │
                  │ db.changelog-master.xml  │      │
                  │  inline <changeSet>:     │      │
                  │   sessions  + INTEGER PK │      │
                  │   messages  + FK + index │      │
                  └──────────────────────────┘      │
                                                    │
                  ┌─────────────────────────────────┴─────────────┐
                  │              JdbcClient (singleton)           │
                  └──┬──────────────────────────────────────────┬─┘
                     │ constructor inject                        │
                     ▼                                           ▼
       ┌─────────────────────────┐                ┌─────────────────────────┐
       │   SessionRepository     │                │   MessageRepository     │
       │  @RequiredArgsConstr.   │                │  @RequiredArgsConstr.   │
       │  @Transactional         │                │  @Transactional         │
       │   save() →              │                │   save() →              │
       │     INSERT + SELECT     │                │     INSERT + SELECT     │
       │     last_insert_rowid() │                │     last_insert_rowid() │
       │   findById/All          │                │   findBy...OrderBy...   │
       │   update/deleteById     │                │   countBy/deleteBy      │
       └────────────┬────────────┘                └─────────────┬───────────┘
                    │                                           │
                    ▼                                           ▼
       ┌─────────────────────────┐                ┌─────────────────────────┐
       │  RowMapper<Session>     │                │  RowMapper<Message>     │
       │  Instant.parse(getStr)  │                │  Instant.parse + enum   │
       │   (ISO-8601 TEXT)       │                │   .valueOf(role)        │
       └─────────────────────────┘                └─────────────────────────┘

                    SQLite (file: ./data/mentor.db [prod] | target/test-data/test-${UUID}.db [test])
                    DATETIME → TEXT (ISO-8601 via Instant.toString())
                    INTEGER PRIMARY KEY (rowid alias, NO AUTOINCREMENT — D-A4)
                    FK enforced per-connection via PRAGMA (D-A6)
```

**Test architecture:**

```
@SpringBootTest                          │
@TestPropertySource(                     │
  spring.datasource.url=                 │
  jdbc:sqlite:                           │
    target/test-data/                    │
    test-<class>-${random.uuid}.db)      │
                                         │
@BeforeAll Files.createDirectories       │
  (target/test-data/)  ←─────────── Q2=d test-side mkdir (idempotent)
                                         │
   Hikari pool boots                     │
       ↓                                 │
   PRAGMA foreign_keys=ON applied        │
   per connection                        │
       ↓                                 │
   Liquibase runs changelog              │
       ↓                                 │
   tests acquire JdbcClient              │
       ↓                                 │
   shouldPersistAndReadBack    [4 SessionRepository tests]
   shouldEnforceForeignKey  ←─ D-A6 mandatory test-guard
                                 (proves PRAGMA applied)
   shouldPersistMessagesAndQueryByPosition  [3 MessageRepository tests]
   contextLoads               [1 EnglishAiMentorApplicationTests]
                                         │
                              8/8 ✅ BUILD SUCCESS
```

---

*RF — MENTOR-2 / Phase A: Persistence Foundation | 2026-05-10*
