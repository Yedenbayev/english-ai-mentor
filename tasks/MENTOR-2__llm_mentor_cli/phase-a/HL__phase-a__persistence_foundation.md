# HL — MENTOR-2 / Phase A: Persistence Foundation

> **Date**: 2026-05-10
> **Author**: Coordinator (AI)
> **Status**: 📝 HL_DRAFT — Awaiting review (вместе с Phase A TS)
> **Parent HL**: [HL MENTOR-2](../HL-MENTOR-2__llm_mentor_cli.md) §4 Phase A
> **Research base**: [RES iter1](../research/iter1/RES.md) D-R1, D-R4 + [RES iter2](../research/iter2/RES.md) D-R7..D-R13

---

## 1. Vision

Phase A создаёт **persistence foundation** для CLI-ментора: SQLite + Liquibase + Plain `JdbcClient` репозитории и доменные классы для сессий и сообщений. После Phase A приложение НЕ запускает HTTP-листенер, БД создаётся автоматически Liquibase'ом при первом старте, integration-тест на реальном SQLite доказывает CRUD + FK enforcement + ordering.

**Impact:**
- **Phase B (LLM Client)** получает рабочее `application.yml` для добавления `app.llm.*` секции.
- **Phase C (Orchestration)** получает готовые `SessionRepository` / `MessageRepository` и доменные классы — может строить `ChatService` поверх них без переделок persistence.
- **Учебная цель (HL §1):** ученик видит 1:1 SQL → JDBC → repository pattern, без ORM-магии (Principle 1).

> «Запустил `./mvnw test` — два integration-теста зелёные на реальном SQLite. Один из них (`shouldEnforceForeignKey`) явно ловит cross-session-leak попытку. Persistence доказан».

## 2. Current State (As-Is)

| Компонент | State | Файлы |
|-----------|-------|-------|
| Spring Boot bootstrap | Минимальный класс | `EnglishAiMentorApplication.java` |
| `pom.xml` dependencies | `webmvc` + `restclient` + `liquibase` (starter) + `sqlite-jdbc` (runtime) — **НЕТ** `spring-boot-starter-jdbc` | `pom.xml` |
| Persistence config | `application.properties` пустой | `src/main/resources/application.properties` |
| Liquibase | Стартер подключён, **`db/changelog/` пуста** | `src/main/resources/db/` |
| Доменная модель | Отсутствует | — |
| Репозитории | Отсутствуют | — |
| Integration-тесты | Отсутствуют | — |

**Constraints (carry from Master HL §2):**
- Java 21, Spring Boot 4.0.6, SQLite-only.
- xerial sqlite-jdbc (runtime) — известный issue с `getGeneratedKeys()` (master HL §11 S11).
- Никаких JPA-аннотаций в primary path (D-A1).

## 3. Target State (To-Be)

| Аспект | As-Is | To-Be |
|--------|-------|-------|
| `pom.xml` | Без jdbc starter | + `spring-boot-starter-jdbc` |
| Конфиг | `application.properties` пустой | `application.yml` с datasource, Liquibase, `web-application-type=none`, `connection-init-sql: PRAGMA foreign_keys=ON` |
| Schema | Пустая | 2 таблицы (`sessions`, `messages`) + FK + index `(session_id, position)` |
| Domain | Нет | `Session` record, `Message` record (с nested `MessageRole` enum) |
| Repos | Нет | `SessionRepository`, `MessageRepository` на `JdbcClient` |
| Tests | Нет | `SessionRepositoryIntegrationTest`, `MessageRepositoryIntegrationTest` (file-based SQLite) |
| `./mvnw clean install` | Зелёный (без changelog'а) | Зелёный (с двумя integration-тестами) |

### 3.1 Result Visualization

**Outcome preview — что увидит executor после Phase A:**

```
$ ./mvnw clean install
[INFO] --- liquibase-maven-plugin: validate schema...
[INFO] --- maven-surefire-plugin: 
[INFO] Running kz.mentor.englishaimentor.session.SessionRepositoryIntegrationTest
[INFO] Tests run: 1, Failures: 0, Errors: 0, Skipped: 0
[INFO] Running kz.mentor.englishaimentor.session.MessageRepositoryIntegrationTest
[INFO]   shouldPersistMessagesAndQueryByPosition ...... PASSED
[INFO]   shouldEnforceForeignKey ........................ PASSED   ← FK pragma proof
[INFO] Tests run: 2, Failures: 0, Errors: 0, Skipped: 0
[INFO] BUILD SUCCESS

$ sqlite3 data/mentor.db ".schema sessions"
CREATE TABLE sessions (
    id INTEGER NOT NULL PRIMARY KEY,           ← rowid alias, БЕЗ AUTOINCREMENT
    topic VARCHAR(255) NOT NULL,
    style VARCHAR(255),
    created_at TIMESTAMP NOT NULL,
    updated_at TIMESTAMP NOT NULL
);

$ sqlite3 data/mentor.db ".schema messages"
CREATE TABLE messages (
    id INTEGER NOT NULL PRIMARY KEY,
    session_id BIGINT NOT NULL,
    role VARCHAR(16) NOT NULL,
    content CLOB NOT NULL,
    position INT NOT NULL,
    created_at TIMESTAMP NOT NULL,
    CONSTRAINT fk_messages_sessions FOREIGN KEY (session_id) REFERENCES sessions(id)
);
CREATE INDEX idx_messages_session_position ON messages(session_id, position);
```

**Sample integration test flow:**

```java
// SessionRepositoryIntegrationTest
Session saved = sessionRepository.save(new Session(null, "Past Simple drills", "strict", now, now));
assertThat(saved.id()).isNotNull();           // last_insert_rowid() returned id

// MessageRepositoryIntegrationTest::shouldEnforceForeignKey
Message orphan = new Message(null, 999_999L, MessageRole.USER, "hi", 1, now);
assertThatThrownBy(() -> messageRepository.save(orphan))
    .hasMessageContaining("FOREIGN KEY constraint failed");   // FK pragma proof
```

### 3.2 Value Flow

```
        ┌──────────────────────────────────────────────┐
        │  pom.xml (+spring-boot-starter-jdbc)         │
        └──────────────┬───────────────────────────────┘
                       │
                       ▼
        ┌──────────────────────────────────────────────┐
        │  application.yml                             │
        │   spring.datasource.url: jdbc:sqlite:./data/mentor.db
        │   spring.datasource.hikari.connection-init-sql: PRAGMA foreign_keys=ON
        │   spring.main.web-application-type: none     │
        └──────────────┬───────────────────────────────┘
                       │
                       ▼
        ┌──────────────────────────────────────────────┐
        │  Liquibase (auto-config'd) reads changelog:  │
        │   db/changelog/db.changelog-master.xml       │
        │   inline changeSet → CREATE sessions, messages
        │                       + FK + index           │
        └──────────────┬───────────────────────────────┘
                       │
                       ▼
        ┌──────────────────────────────────────────────┐
        │  JdbcClient (auto-config'd) injected into:   │
        │   SessionRepository (CRUD + findAll)         │
        │   MessageRepository (CRUD + findBySessionId  │
        │                       OrderByPosition)       │
        │  INSERT → SELECT last_insert_rowid() (D-A5)  │
        └──────────────┬───────────────────────────────┘
                       │
                       ▼
        ┌──────────────────────────────────────────────┐
        │  Integration tests on file-based SQLite      │
        │   (target/test-data/test-${random}.db)       │
        │   shouldEnforceForeignKey ← test-guard D-A6  │
        └──────────────────────────────────────────────┘
```

| Step | Input | Transformation | Value |
|------|-------|---------------|-------|
| 1 | Phase A start, empty `db/` | pom + application.yml | DataSource + JdbcClient + Liquibase ready |
| 2 | Liquibase changelog | First app start runs changeSet | Tables created with FK + index |
| 3 | Domain + repository code | JdbcClient queries | CRUD + ordered history retrieval |
| 4 | Integration tests | `./mvnw test` | Verify FK enforcement, ordering, last_insert_rowid behavior |

## 4. Phases

> N/A — это **сама** Phase A в multi-phase MENTOR-2. Полная схема фаз — в [Master HL §4](../HL-MENTOR-2__llm_mentor_cli.md).

**Зависимости:**
- **Requires:** Independent. Master research iter1+iter2 закрыт.
- **Blocks:** Phase B (shared `application.yml`, `pom.xml`), Phase C (зависит от RF Phase A).
- **Shared files с Phase B:** `application.yml` (Phase B добавит `app.llm.*` секцию), `pom.xml` (Phase B добавит DTO-related зависимости — actually только если нужны; restclient уже есть).
- **Cascade dependency:** Phase B/C TS пишутся **после RF Phase A** — фактический интерфейс репозиториев берётся из RF, не из этого HL.

## 5. Definition of Done (DoD)

- ✅ 1. `./mvnw clean install` зелёный (без новых тестовых регрессий).
- ✅ 2. После `./mvnw spring-boot:run` (без env vars) приложение НЕ открывает 8080 (`web-application-type=none`).
- ✅ 3. Liquibase changelog при первом запуске создаёт таблицы `sessions`, `messages` с FK и индексом (verify через `sqlite3 data/mentor.db ".schema"` — задокументировано в RF §6).
- ✅ 4. Generated DDL для PK columns содержит `INTEGER PRIMARY KEY NOT NULL` **БЕЗ** `AUTOINCREMENT` (verify smoke-test, RF §6 fact candidate Q-R4 closed).
- ✅ 5. `SessionRepository.save()` и `MessageRepository.save()` возвращают `Session/Message` с присвоенным `id` через `SELECT last_insert_rowid()` (D-A5; не через `KeyHolder`).
- ✅ 6. Integration-тест `MessageRepositoryIntegrationTest.shouldEnforceForeignKey()` проходит — INSERT с несуществующим `session_id` падает с FK violation (D-A6 test-guard).
- ✅ 7. Integration-тесты используют **file-based** SQLite в `target/test-data/test-${random}.db`, не `:memory:` (D-A7).
- ✅ 8. Файловый бюджет: 1 modified (`pom.xml`) + 8 new = 9 touched (`max_files_per_phase=14`, `max_new_files=8`).
- ✅ 9. Никаких JPA-аннотаций в `Session`/`Message` (D-A1 primary path).
- ✅ 10. Никаких `@Autowired` на полях; конструкторная инжекция везде (CLAUDE.md Code Standards).
- ✅ 11. Никаких новых зависимостей кроме `spring-boot-starter-jdbc` (нет Spring AI / LangChain4j / data-jpa в primary path).

## 6. Definition of Failure (DoF)

- ❌ 1. `./mvnw clean install` падает.
- ❌ 2. Liquibase changeset невалиден (`CREATE TABLE ... AUTOINCREMENT AUTOINCREMENT` или подобное) — generated DDL отвергается SQLite.
- ❌ 3. `shouldEnforceForeignKey` test зелёный (т.е. FK pragma не применилась → silent regression).
- ❌ 4. `KeyHolder` использован для retrieving generated id (нарушение D-A5, может бросить `SQLFeatureNotSupportedException` в production).
- ❌ 5. Integration-тест на `:memory:` SQLite (нарушение D-A7).
- ❌ 6. Tomcat / 8080 поднимается при `./mvnw spring-boot:run` (нарушение D-R5 / DoF 2 master).
- ❌ 7. Использован высокоуровневый ORM (JPA primary, Spring Data JDBC) — нарушение D-A1 / Principle 1.
- ❌ 8. Файловый бюджет нарушен без явного override от Coordinator.

**On failure:**
- DoF 1, 2, 4, 5, 6, 7 → **REVISE Phase A** в той же фазе (исправить и повторить RF).
- DoF 3 → **REVISE Phase A** + добавить regression-test для pragma в RF (root cause: pragma misconfigured).
- DoF 8 → коммуникация с Coordinator до RF (либо grouping, либо override с justification).

## 7. Principles

Carry from Master HL §7 (все 8 принципов применимы) + phase-specific:

1–8. См. [Master HL §7](../HL-MENTOR-2__llm_mentor_cli.md). Особо для Phase A:
- **P1 (Обучение > удобство):** SQL и `JdbcClient.sql(...)` явные; никаких `@Query` / `@Repository` Spring Data магии.
- **P4 (Persistence first-class):** SQLite + Liquibase, file-based.
- **P6 (Конструкторная инжекция):** все репозитории через `@RequiredArgsConstructor` Lombok или manual constructor.
- **P7 (Verify before RF):** `./mvnw clean install` обязателен для RF (DoD §1).

### 7.1 Quality Contract (carry from master HL §7.1)

Применяются 1:1:
- Секреты только через env var → `${...}` (для Phase A — `${SQLITE_DB_PATH:./data/mentor.db}` если нужен override).
- Никаких `@Autowired` на полях. Lombok `@RequiredArgsConstructor` приветствуется.
- Никакого `ddl-auto=update` — только Liquibase.
- Никаких добавлений `spring-ai`, `langchain4j`, `openai-java`, `spring-boot-starter-data-jpa`, `spring-boot-starter-data-jdbc`.
- Никакого расширения scope «по дороге». Tech debt → Observations в RF.
- Тесты persistence — на реальном **file-based** SQLite.

### 7.2 Knowledge Citations

| # | Source | Item | How it applies |
|---|--------|------|----------------|
| 1 | [Master HL §4 Phase A](../HL-MENTOR-2__llm_mentor_cli.md) | D-A1..D-A8 | Все архитектурные решения уже зафиксированы — Phase A executor применяет 1:1 |
| 2 | [RES iter2 §Findings Map](../research/iter2/RES.md) | Concrete schema table | Phase A TS scoping использует эти типы и constraints |
| 3 | [RES iter2 D-R10](../research/iter2/RES.md) | `last_insert_rowid()` pattern | Конкретный код-паттерн в репозиториях (см. iter2 4_challenge.md CH2.2 sample) |
| 4 | [RES iter2 D-R8 + CH2.3](../research/iter2/RES.md) | FK pragma + test-guard | DoD §6 test mandatory |
| 5 | [KNOWLEDGE.md §1 D4](../../../KNOWLEDGE.md) | Verify command `./mvnw clean install` | DoD §1 |
| 6 | [CLAUDE.md Code Standards](../../../CLAUDE.md) | Конструкторная инжекция, file-based SQLite tests, Lombok rules | Quality Contract §7.1 |
| 7 | [conventions.md §6](../../../.tfw/conventions.md) | Scope budgets | DoD §8 |

## 8. Dependencies

| Dependency | Status |
|------------|--------|
| Spring Boot 4.0.6 starter parent | ✅ (в `pom.xml`) |
| `spring-boot-starter-liquibase` | ✅ |
| `org.xerial:sqlite-jdbc` (runtime) | ✅ |
| `spring-boot-starter-jdbc` | ⬜ — Phase A delivers (D-A1 / iter2 D-R9) |
| Lombok | ✅ (в `pom.xml`) |
| Master HL approved | ✅ |
| RES iter1+iter2 complete | ✅ |

## 9. Risks

> Master HL §9 покрывает все strategic risks. Phase A specific:

| Risk | Probability | Impact | Mitigation |
|------|-------------|--------|------------|
| Empirical-verify (Q-R4): Liquibase generates `AUTOINCREMENT AUTOINCREMENT` под xerial 3.51.x несмотря на drop-attribute | Low | Medium | Phase A executor выполнит smoke-test после первого `./mvnw clean install`; fallback — `<sql dbms="sqlite">` raw block (документируется в RF deviations) |
| HikariCP `connection-init-sql` не применяется (например, custom DataSource overrides default) | Low | High (silent FK regression) | DoD §6 test-guard `shouldEnforceForeignKey()` ловит regression — fail loud |
| Integration-тест leaves `target/test-data/*.db` после прерванного run → next test видит leftover | Medium | Low | `@AfterAll` cleanup + random-suffix per test class; `./mvnw clean` удалит `target/` |
| Phase A executor добавляет лишний `LiquibaseConfig.java` или подобное → file budget overflow | Medium | Low | DoD §8 explicit; Phase A executor обязан коммуницировать с Coordinator до РФ если близко к 8 new files |

## 10. RESEARCH Case

**Research complete** — iter1 (D-R1..D-R6) + iter2 (D-R7..D-R13) закрыли все архитектурные и production вопросы для Phase A.

### Blind Spots (closed)
- ~~SQLite Liquibase DDL specifics~~ — closed by iter2 D-R7, D-R8, D-R12.
- ~~spring-jdbc transitivity~~ — closed by iter2 D-R9 (explicit starter).
- ~~`getGeneratedKeys()` reliability~~ — closed by iter2 D-R10 (`last_insert_rowid()`).
- ~~`:memory:` SQLite test isolation~~ — closed by iter2 D-R11 (file-based).

### Hypotheses

| # | Hypothesis | Status |
|---|------------|--------|
| _(closed by Master research — none open for Phase A)_ | — | — |

### Empirical-Verify (handled by executor, NOT next research iteration)

- **Q-R4 (iter2):** verify generated DDL для PK через `.schema` после первого `./mvnw clean install`. Записать в RF §6 как fact candidate.
- **Q-R5 (iter2):** opportunistically verify xerial 3.51.x `getGeneratedKeys()` поведение — записать в RF §6, но НЕ refactor на `KeyHolder` (Principle 1 + D-A5 standing).

### Risks of Not Researching
N/A — research complete.

### Why Not Just...?
- **Why not skip Phase A and start with Phase B?** — Phase B (LLM client) не зависит от persistence напрямую, но Phase C (Orchestration) полностью завязан на репозитории. Параллельный Phase A+B приемлем (master HL §4), но Phase A проще и быстрее проверяемо в одиночку.
- **Why not in-memory storage сначала, persistence потом?** — DoF 3 master HL: «история сессии теряется после рестарта» = провал DoF, нарушение учебной цели.
- **Why not file-based SQLite через Spring Data JDBC?** — research iter1 D-R1: SQLite dialect отсутствует, app не стартует.

## 11. Strategic Insights (Planning)

> Carry forward от Master HL §11 (S1-S12). Phase A specific дополнения — нет (iter2 уже зафиксировал S10-S12 на master-уровне). Никаких новых human-sourced insights в этой phase planning сессии.

| # | Insight | Category | Source |
|---|---------|----------|--------|
| _(none new — все актуальные carried from [Master HL §11](../HL-MENTOR-2__llm_mentor_cli.md))_ | — | — | — |

---

*HL — MENTOR-2 / Phase A: Persistence Foundation | 2026-05-10*
