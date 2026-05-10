# TS — MENTOR-2 / Phase A: Persistence Foundation

> **Date**: 2026-05-10
> **Author**: Coordinator (AI)
> **Status**: 🟡 TS_DRAFT — Awaiting approval
> **Parent HL**: [Phase A HL](HL__phase-a__persistence_foundation.md) → [Master HL](../HL-MENTOR-2__llm_mentor_cli.md)
> **Research base**: [RES iter1](../research/iter1/RES.md) + [RES iter2](../research/iter2/RES.md)

---

## 1. Objective

Phase A создаёт persistence-слой MVP: SQLite БД (`./data/mentor.db`), Liquibase changelog с двумя таблицами (`sessions`, `messages` + FK + index), доменные классы (`Session`, `Message` с nested `MessageRole` enum) и репозитории на Plain `JdbcClient` (CRUD + ordered history). Включает 2 integration-теста на **file-based** SQLite, обязательно ловящих cross-session-leak (FK enforcement) и проверяющих ordering. После Phase A приложение запускается как CLI без HTTP-листенера; код этого слоя — фундамент для Phase B (LLM client) и Phase C (orchestration).

## 2. Scope

### In Scope
- Добавить **`spring-boot-starter-jdbc`** в `pom.xml` (явно, per iter2 D-R9).
- Создать **`application.yml`** с datasource SQLite, Liquibase config, `web-application-type=none`, FK pragma init-sql.
- Создать Liquibase **`db.changelog-master.xml`** с **inline** `<changeSet>` (без отдельного `01-init.xml`, per D-A8 grouping).
- Создать доменные типы: `Session` (record), `Message` (record) с **nested** `MessageRole` enum (per D-A8).
- Создать `SessionRepository` и `MessageRepository` на `JdbcClient`. INSERT-id — через `SELECT last_insert_rowid()` (D-A5).
- Создать 2 integration-теста на file-based SQLite (D-A7), обязательный `shouldEnforceForeignKey()` (D-A6).
- Удалить пустой `src/main/resources/application.properties` (заменён на `application.yml`) — это считается modification, не добавляет к new-files count.

### Out of Scope
- LLM-клиент, DTO, `LlmProperties` — Phase B.
- `ChatService`, `SessionService`, CLI runner, command parser — Phase C.
- WAL mode, `synchronous` tuning, multi-database support, migration/rollback strategies (iter2 G2.5 — out-of-scope для MVP).
- JPA fallback path (C01/C02) — выбираем primary C13 (JdbcClient + Strict OpenAI).
- `system_prompt` поле в `sessions` (Phase C решает: derive из topic+style при отправке, либо store — фиксируется в Phase C TS).
- `LiquibaseConfig` Java-класс — НЕ создавать, Spring Boot autoconfig достаточен.

## 3. Principles Check

| # | Principle (from HL §7) | Enforced by | Gate |
|---|------------------------|-------------|------|
| P1 | Обучение > удобство (явный SQL, без ORM-магии) | AC-5, AC-6, AC-7 | Code review: `JdbcClient.sql(...)` строки видны; нет `@Repository`/`@Query` |
| P2 | OpenAI-compatible через env vars | N/A | Применяется в Phase B |
| P3 | Сессия = system prompt + история | AC-3 | Schema хранит topic, style, role, content, position |
| P4 | Persistence first-class | AC-1, AC-2, AC-3, AC-8 | SQLite + Liquibase + integration-тесты |
| P5 | CLI без web | AC-2 | `web-application-type=none` в `application.yml` |
| P6 | Конструкторная инжекция | AC-5, AC-6 | Repository constructors инжектят `JdbcClient`; нет `@Autowired` на полях |
| P7 | Verify before RF | AC-9 | `./mvnw clean install` зелёный |
| P8 | Артефакты RU, идентификаторы EN | AC-4 | Имена пакетов/классов/колонок — английский; комментарии при необходимости — русские |

## 4. Affected Files

| File | Action | Description |
|------|--------|-------------|
| `pom.xml` | MODIFY | + `<dependency>spring-boot-starter-jdbc</dependency>` (managed by parent BOM, без version) |
| `src/main/resources/application.properties` | DELETE | Заменяется на `application.yml` |
| `src/main/resources/application.yml` | CREATE | datasource SQLite, Liquibase config, `web-application-type=none`, `hikari.connection-init-sql: PRAGMA foreign_keys=ON` |
| `src/main/resources/db/changelog/db.changelog-master.xml` | CREATE | Liquibase master с inline `<changeSet id="01-init-sessions-and-messages">` (per D-A8 grouping) |
| `src/main/java/kz/mentor/englishaimentor/session/Session.java` | CREATE | record `Session(Long id, String topic, String style, Instant createdAt, Instant updatedAt)` |
| `src/main/java/kz/mentor/englishaimentor/session/Message.java` | CREATE | record `Message(Long id, Long sessionId, MessageRole role, String content, int position, Instant createdAt)` + **nested** enum `MessageRole { SYSTEM, USER, ASSISTANT }` |
| `src/main/java/kz/mentor/englishaimentor/session/SessionRepository.java` | CREATE | `JdbcClient`-based repository. Methods: `save(Session)`, `findById(Long)`, `findAll()`, `update(Session)`, `deleteById(Long)`. INSERT-id через `last_insert_rowid()`. |
| `src/main/java/kz/mentor/englishaimentor/session/MessageRepository.java` | CREATE | `JdbcClient`-based repository. Methods: `save(Message)`, `findBySessionIdOrderByPosition(Long)`, `countBySessionId(Long)`, `deleteBySessionId(Long)`. INSERT-id через `last_insert_rowid()`. |
| `src/test/java/kz/mentor/englishaimentor/session/SessionRepositoryIntegrationTest.java` | CREATE | `@SpringBootTest` + `@TestPropertySource` с file-based SQLite в `target/test-data/test-sessions-${UUID}.db`. Tests: persist + read back, update bumps `updatedAt`, deleteById. |
| `src/test/java/kz/mentor/englishaimentor/session/MessageRepositoryIntegrationTest.java` | CREATE | Same setup. **Обязательный** `shouldEnforceForeignKey()` + `shouldPersistMessagesAndQueryByPosition()` (3+ messages, разный `position`, проверка ordering). |

**Budget:** 8 new files, 1 modification, 1 delete (replacement). Limits: `max_files_per_phase=14` ✅ (10 touched), `max_new_files=8` ✅ (exactly), `max_loc≤1200` ✅ (estimate ~385), `max_modified_files=12` ✅ (1 modify + 1 delete = 2).

> **Note on delete:** удаление `application.properties` считается «modification» в счёте (file removed = state change). New-files count не затронут.

## 5. Acceptance Criteria

### AC-1: Project builds with new dependency
Maven build проходит с `spring-boot-starter-jdbc` без version conflicts.
- [ ] `./mvnw clean install` зелёный.
- [ ] `mvn dependency:tree` (или Maven log) показывает `spring-boot-starter-jdbc` версии 4.0.6 (managed by parent BOM, не вручную).
- [ ] Никаких WARN'ов о dependency mediation.

Gate: `./mvnw clean install` exit code = 0; глянуть в Surefire reports.

### AC-2: Application starts as CLI (no Tomcat) [depends: AC-1]
После `./mvnw spring-boot:run` Spring Boot стартует, Liquibase запускает changelog, приложение **не открывает 8080**.
- [ ] `application.yml` содержит `spring.main.web-application-type: none`.
- [ ] При старте лог содержит `LiquibaseAutoConfiguration` activation; **НЕ содержит** `Tomcat started on port 8080`.
- [ ] `./data/mentor.db` файл создаётся (или путь из env var).

Gate: ручной запуск executor'ом, лог сохранить в RF §6 fact candidate. Bonus: `lsof -iTCP:8080` пуст.

### AC-3: Liquibase changelog creates valid schema [depends: AC-2]
Schema соответствует [Master HL §4 Phase A → Concrete schema](../HL-MENTOR-2__llm_mentor_cli.md). Generated DDL для PK columns содержит `INTEGER PRIMARY KEY NOT NULL` **БЕЗ** `AUTOINCREMENT`.
- [ ] `db.changelog-master.xml` валидно парсится Liquibase'ом (нет XSD-ошибок).
- [ ] Inline `<changeSet>` создаёт `sessions` (5 колонок), `messages` (6 колонок), FK `messages.session_id → sessions.id`, index `(session_id, position)` на `messages`.
- [ ] PK columns используют `<column type="INTEGER"><constraints primaryKey="true" nullable="false"/></column>` — БЕЗ `autoIncrement="true"`.
- [ ] `sqlite3 ./data/mentor.db ".schema"` после первого старта показывает `INTEGER NOT NULL PRIMARY KEY` (или `PRIMARY KEY NOT NULL`) для PK; **никаких `AUTOINCREMENT`**.
- [ ] Generated DDL fact recorded в RF §6 (Q-R4 closure).

Gate: ручной `sqlite3 ... ".schema"` после первого старта; вывод копируется в RF §6.

### AC-4: Domain classes match schema [depends: AC-3]
`Session` и `Message` — Java record'ы (или Lombok-классы), без JPA-аннотаций. `MessageRole` — nested enum в `Message`.
- [ ] `Session(Long id, String topic, String style, Instant createdAt, Instant updatedAt)` (record OR Lombok с `@Builder` + `@Getter`).
- [ ] `Message(Long id, Long sessionId, MessageRole role, String content, int position, Instant createdAt)`.
- [ ] `MessageRole { SYSTEM, USER, ASSISTANT }` — **nested** в `Message` (file budget D-A8).
- [ ] Никаких `@Entity`, `@Table`, `@Id`, `javax.persistence.*`, `jakarta.persistence.*` — **запрещено**.
- [ ] Имена полей и классов на английском (P8); русские комментарии допустимы.

Gate: code review — `grep -r "javax.persistence\|jakarta.persistence" src/main/java/kz/mentor` пуст.

### AC-5: SessionRepository works with last_insert_rowid [depends: AC-4]
`SessionRepository` реализует CRUD через `JdbcClient`. INSERT возвращает entity с присвоенным `id` через **`SELECT last_insert_rowid()`** (D-A5), не через `KeyHolder`.
- [ ] Конструкторная инжекция `JdbcClient` (Lombok `@RequiredArgsConstructor` или явный constructor); никаких `@Autowired` на полях.
- [ ] `save(Session)`: INSERT, затем `SELECT last_insert_rowid()` в той же transaction/connection scope, возвращает `Session` с `id`.
- [ ] `findById(Long)`, `findAll()`: SELECT + `RowMapper`.
- [ ] `update(Session)`: UPDATE по `id`, bumps `updated_at`.
- [ ] `deleteById(Long)`: DELETE.
- [ ] **Запрещено:** `KeyHolder`, `getGeneratedKeys()`, `RETURN_GENERATED_KEYS` где-либо в `SessionRepository`.

Gate: `grep -E "KeyHolder|getGeneratedKeys|RETURN_GENERATED_KEYS" src/main/java/kz/mentor/englishaimentor/session/SessionRepository.java` пуст; ручное чтение showing `last_insert_rowid()`.

### AC-6: MessageRepository supports ordered history [depends: AC-4]
`MessageRepository` реализует CRUD + ordered query. INSERT через `last_insert_rowid()` (D-A5).
- [ ] Конструкторная инжекция `JdbcClient`.
- [ ] `save(Message)`: INSERT + `SELECT last_insert_rowid()`.
- [ ] `findBySessionIdOrderByPosition(Long sessionId)`: SELECT с `ORDER BY position ASC` (использует index `(session_id, position)`).
- [ ] `countBySessionId(Long)`: SELECT COUNT.
- [ ] `deleteBySessionId(Long)`: DELETE (для cleanup в Phase C `:delete` команды).
- [ ] **Запрещено:** `KeyHolder`/`getGeneratedKeys`.

Gate: `grep` как в AC-5; ручное чтение method bodies.

### AC-7: FK pragma is enforced (test-guard) [depends: AC-5, AC-6]
`spring.datasource.hikari.connection-init-sql: PRAGMA foreign_keys=ON` корректно применяется к каждой connection из pool. **Mandatory** test `MessageRepositoryIntegrationTest.shouldEnforceForeignKey()` проходит.
- [ ] `application.yml` содержит `spring.datasource.hikari.connection-init-sql: PRAGMA foreign_keys=ON` (точная строка).
- [ ] `MessageRepositoryIntegrationTest.shouldEnforceForeignKey()`: `messageRepository.save(new Message(null, 999_999_999L, MessageRole.USER, "orphan", 1, now))` бросает `DataAccessException`/`SQLException` с message содержащим `FOREIGN KEY constraint failed` (или эквивалент xerial).
- [ ] Test **проходит** (assertion succeeds — exception caught).
- [ ] Если test не проходит (exception НЕ брошен) → DoF 3 → REVISE.

Gate: `./mvnw test -Dtest=MessageRepositoryIntegrationTest#shouldEnforceForeignKey` зелёный.

### AC-8: Integration tests use file-based SQLite [depends: AC-5, AC-6]
Оба integration-теста используют **file-based** SQLite в `target/test-data/test-${type}-${UUID}.db`, не `:memory:`. Cleanup в `@AfterAll` или JVM shutdown.
- [ ] `@TestPropertySource(properties = "spring.datasource.url=jdbc:sqlite:target/test-data/test-sessions-${random.uuid}.db")` (или эквивалент через `DynamicPropertySource`).
- [ ] Никаких `:memory:` URL'ов в test source code.
- [ ] `@AfterAll` удаляет test DB файл; либо `@BeforeAll` создаёт уникальное имя, `@AfterAll` cleans `target/test-data/` of created file.
- [ ] Tests выполняются изолированно — два test class'а не пересекают данные.

Gate: `grep -r ":memory:" src/test/java/kz/mentor` пуст; manual review test setup.

### AC-9: Verify gate green [depends: AC-1..AC-8]
`./mvnw clean install` зелёный без skipped tests, без warning'ов о dependency conflicts.
- [ ] Maven Surefire report: 2 test classes, ≥4 tests passed (минимум 2 в каждом class), 0 failures, 0 errors.
- [ ] Никаких WARN/ERROR в Liquibase log при первом запуске changelog'а.
- [ ] Build logs сохранены в RF §6 (или ссылка на CI run).

Gate: `./mvnw clean install` exit code = 0; tail of build log copied/referenced в RF.

## 6. Technical Guidance

### `application.yml` — minimal pattern

```yaml
spring:
  main:
    web-application-type: none
    banner-mode: off
  datasource:
    url: jdbc:sqlite:${SQLITE_DB_PATH:./data/mentor.db}
    driver-class-name: org.sqlite.JDBC
    hikari:
      maximum-pool-size: 2
      connection-init-sql: "PRAGMA foreign_keys=ON"
  liquibase:
    change-log: classpath:db/changelog/db.changelog-master.xml
```

**Notes:**
- `maximum-pool-size: 2` — SQLite single-writer; больший pool без WAL даёт contention. Для CLI MVP достаточно.
- `${SQLITE_DB_PATH:./data/mentor.db}` — opciональный override через env (CLAUDE.md secrets policy).
- НЕ добавлять `spring.jpa.hibernate.ddl-auto` — Liquibase эксклюзивен.

### `db.changelog-master.xml` — inline changeSet (per D-A8)

```xml
<?xml version="1.0" encoding="UTF-8"?>
<databaseChangeLog
    xmlns="http://www.liquibase.org/xml/ns/dbchangelog"
    xmlns:xsi="http://www.w3.org/2001/XMLSchema-instance"
    xsi:schemaLocation="http://www.liquibase.org/xml/ns/dbchangelog
        http://www.liquibase.org/xml/ns/dbchangelog/dbchangelog-4.31.xsd">

  <changeSet id="01-init-sessions-and-messages" author="MENTOR-2/phase-a">
    <createTable tableName="sessions">
      <column name="id" type="INTEGER">
        <constraints primaryKey="true" nullable="false"/>     <!-- D-A4: NO autoIncrement -->
      </column>
      <column name="topic" type="VARCHAR(255)">
        <constraints nullable="false"/>
      </column>
      <column name="style" type="VARCHAR(255)"/>
      <column name="created_at" type="DATETIME">
        <constraints nullable="false"/>
      </column>
      <column name="updated_at" type="DATETIME">
        <constraints nullable="false"/>
      </column>
    </createTable>

    <createTable tableName="messages">
      <column name="id" type="INTEGER">
        <constraints primaryKey="true" nullable="false"/>
      </column>
      <column name="session_id" type="BIGINT">
        <constraints nullable="false"
                     foreignKeyName="fk_messages_sessions"
                     references="sessions(id)"/>
      </column>
      <column name="role" type="VARCHAR(16)">
        <constraints nullable="false"/>
      </column>
      <column name="content" type="CLOB">
        <constraints nullable="false"/>
      </column>
      <column name="position" type="INT">
        <constraints nullable="false"/>
      </column>
      <column name="created_at" type="DATETIME">
        <constraints nullable="false"/>
      </column>
    </createTable>

    <createIndex tableName="messages" indexName="idx_messages_session_position">
      <column name="session_id"/>
      <column name="position"/>
    </createIndex>
  </changeSet>
</databaseChangeLog>
```

**Если smoke-test после первого `./mvnw clean install` покажет `AUTOINCREMENT AUTOINCREMENT` в generated DDL** (Q-R4 fail-case) — fallback на `<sql dbms="sqlite">` raw block:

```xml
<changeSet id="01-init-sessions-and-messages" author="MENTOR-2/phase-a">
  <sql dbms="sqlite">
    CREATE TABLE sessions (
      id INTEGER NOT NULL PRIMARY KEY,
      topic VARCHAR(255) NOT NULL,
      ...
    );
    -- (полный DDL вручную)
  </sql>
</changeSet>
```

Этот fallback документировать в RF §3 (deviations).

### `last_insert_rowid()` pattern (D-A5)

```java
@Repository
@RequiredArgsConstructor
public class SessionRepository {
    private final JdbcClient jdbcClient;

    public Session save(Session session) {
        var now = Instant.now();
        jdbcClient.sql("""
                INSERT INTO sessions (topic, style, created_at, updated_at)
                VALUES (:topic, :style, :createdAt, :updatedAt)
                """)
                .param("topic", session.topic())
                .param("style", session.style())
                .param("createdAt", now)
                .param("updatedAt", now)
                .update();
        Long id = jdbcClient.sql("SELECT last_insert_rowid()")
                .query(Long.class)
                .single();
        return new Session(id, session.topic(), session.style(), now, now);
    }
    // ... findById, findAll, update, deleteById
}
```

`last_insert_rowid()` per-connection — обе SQL должны выполняться в одной transaction. Spring `JdbcClient` использует `TransactionAware` DataSource обёртку: внутри `@Transactional` метода или single-call without explicit transaction обе sql попадут в одну connection (Hikari pool). Для MVP без `@Transactional` это работает потому что Spring Boot enables transaction synchronization через connection-scoped pool acquire. Если поведение нестабильно — обернуть `save()` в `@Transactional` (executor решает в RF, документирует deviation).

### Integration test — file-based SQLite

```java
@SpringBootTest
@TestPropertySource(properties = {
    "spring.datasource.url=jdbc:sqlite:target/test-data/test-sessions-${random.uuid}.db",
    "spring.main.web-application-type=none"
})
class SessionRepositoryIntegrationTest {
    @Autowired SessionRepository sessionRepository;   // OK на тестовом уровне; в production — конструкторная инжекция

    @Test
    void shouldPersistAndReadBack() {
        var saved = sessionRepository.save(new Session(null, "Past Simple", "strict", null, null));
        assertThat(saved.id()).isNotNull();
        var loaded = sessionRepository.findById(saved.id()).orElseThrow();
        assertThat(loaded.topic()).isEqualTo("Past Simple");
    }
    // ...
}
```

> **Note:** test-class `@Autowired` на полях — **допустимо** в Spring `@SpringBootTest` (не нарушает CLAUDE.md «никаких `@Autowired` на полях» — правило для production кода, не для tests). В production-коде (`session/*.java`) — конструкторная инжекция обязательна.

### File listing для self-check (executor использует перед началом)

```
pom.xml                                           [MODIFY]
src/main/resources/application.properties         [DELETE]
src/main/resources/application.yml                [NEW 1]
src/main/resources/db/changelog/db.changelog-master.xml  [NEW 2]
src/main/java/kz/mentor/englishaimentor/session/
  Session.java                                    [NEW 3]
  Message.java  (+ nested MessageRole)            [NEW 4]
  SessionRepository.java                          [NEW 5]
  MessageRepository.java                          [NEW 6]
src/test/java/kz/mentor/englishaimentor/session/
  SessionRepositoryIntegrationTest.java           [NEW 7]
  MessageRepositoryIntegrationTest.java           [NEW 8]
```

Total: **1 modify + 1 delete + 8 new = 10 touched files**. New-files count = **8 exactly** (per D-A8).

### References (1:1 mapping для executor)

| Phase A decision | Master HL D-record | iter2 RES D-record |
|------------------|---------------------|---------------------|
| Plain JdbcClient | D-A1 | iter1 D-R1 |
| `./data/mentor.db` default path | D-A2 | — |
| Inline `<changeSet>` в master xml | D-A3 / D-A8 | iter2 D-R12, D-R13 |
| PK без autoIncrement | D-A4 | iter2 D-R7 |
| `SELECT last_insert_rowid()` | D-A5 | iter2 D-R10 |
| FK pragma + test-guard | D-A6 | iter2 D-R8 + CH2.3 |
| File-based test SQLite | D-A7 | iter2 D-R11 + CH2.4 |
| File budget grouping | D-A8 | iter2 D-R13 |

## 7. Definition of Failure

- ❌ `./mvnw clean install` red → REVISE.
- ❌ Generated PK DDL содержит `AUTOINCREMENT` (одиночный или дубликат) — REVISE через fallback `<sql dbms="sqlite">`.
- ❌ `shouldEnforceForeignKey()` test зелёный (FK violation НЕ брошен) → REVISE: проверить `connection-init-sql` строку и подтвердить через лог Hikari (`enableInitSql=true` или эквивалент).
- ❌ Любой `KeyHolder` / `getGeneratedKeys()` / `RETURN_GENERATED_KEYS` в `SessionRepository` или `MessageRepository` → REVISE.
- ❌ `:memory:` URL в test sources → REVISE.
- ❌ Tomcat / 8080 поднимается при запуске → REVISE (проверить `application.yml`).
- ❌ JPA-аннотации (`@Entity`/`@Id`) в domain classes → REVISE (нарушение D-A1).
- ❌ Файловый бюджет нарушен (>8 new files без явного override от Coordinator) → REVISE.
- ❌ TS scope расширен (например, добавлены `app.llm.*` settings, `LlmProperties` и т.п.) → executor должен документировать в RF Observations и НЕ коммитить — это Phase B scope.

## 8. Phase Risks

| Risk | Mitigation |
|------|------------|
| Liquibase generates `AUTOINCREMENT AUTOINCREMENT` несмотря на drop-attribute (Q-R4) | Smoke-test после первого `./mvnw clean install`; fallback `<sql dbms="sqlite">` block задокументирован выше |
| `last_insert_rowid()` возвращает wrong id из-за multi-connection race | Hikari pool с `maximum-pool-size=2` + tests single-thread; если flaky — обернуть `save()` в `@Transactional` (executor decides, RF deviation) |
| `target/test-data/` не очищается между запусками | Random UUID в test DB filename → конфликтов нет; `@AfterAll` cleans up; `./mvnw clean` удаляет `target/` |
| Hikari `connection-init-sql` ignored (если custom DataSource bean появится) | DoD §6 + AC-7 test-guard ловит молчаливо |
| Executor добавляет `LiquibaseConfig.java` под предлогом «cleaner config» | TS Out of Scope явно запрещает; budget overflow → coord notify |
| xerial 3.51.x bug в `getGeneratedKeys` всё ещё активен (Q-R5) | Не влияет: D-A5 не использует этот path |

## 9. Cross-Phase Modifications

| File | Also modified in | Coordination note |
|------|-----------------|-------------------|
| `pom.xml` | Phase B (если потребуется новая dep) | Phase B читает RF Phase A actual `pom.xml` state, добавляет ТОЛЬКО `app.llm.*`-related зависимости (если потребуется — по факту все нужные уже в pom: `restclient` есть). |
| `src/main/resources/application.yml` | Phase B (`app.llm.*`), Phase C (`app.cli.*` опционально) | Phase B/C **не модифицируют** существующие `spring.*` блоки; добавляют свои секции под `app.*` namespace. |

> **Cross-references**: D-A1..D-A8 → see Master HL §4 Phase A. Concrete schema → see Master HL §4 Phase A → Concrete schema table.

---

*TS — MENTOR-2 / Phase A: Persistence Foundation | 2026-05-10*
