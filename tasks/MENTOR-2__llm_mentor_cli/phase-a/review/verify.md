# Verify — "Are the claims true?"

> **Mindset:** Auditor. The RF is a declaration, not a fact. Open files. Run commands. Compare claims against reality.
> **Test:** "If I removed the RF, would the evidence alone prove the work was done?"
> Mode: code
> Min verify ratio: 0.42 (project_config.yaml `tfw.review.min_verify_ratio`)
> RF files claimed: **11** (8 new + 2 modified + 1 deleted)
> Files to verify: ⌈11 × 0.42⌉ = **5** minimum → **6 opened** (exceeds minimum)

## Verification Log

### V1: `pom.xml`
- **RF claim:** Modified — added `<dependency>spring-boot-starter-jdbc</dependency>` without version (managed by parent BOM 4.0.6).
- **Actual:** Lines 33-36 contain `<groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-jdbc</artifactId>` без `<version>`. Размещён первым в `<dependencies>` блоке.
- **Match:** ✅

### V2: `src/main/resources/application.yml`
- **RF claim:** datasource SQLite, Liquibase, web=none, banner=off, docker.compose.enabled=false, hikari pool=2 + connection-init-sql `PRAGMA foreign_keys=ON`, `spring.application.name` сохранён.
- **Actual (18 lines total):**
  - `spring.application.name: english-ai-mentor` (line 3) ✅
  - `spring.main.web-application-type: none` (line 5) ✅
  - `spring.main.banner-mode: off` (line 6) ✅
  - `spring.docker.compose.enabled: false` (line 9) ✅ (Q1=a)
  - `spring.datasource.url: jdbc:sqlite:${SQLITE_DB_PATH:./data/mentor.db}` (line 11) ✅
  - `spring.datasource.driver-class-name: org.sqlite.JDBC` (line 12) ✅
  - `spring.datasource.hikari.maximum-pool-size: 2` (line 14) ✅
  - `spring.datasource.hikari.connection-init-sql: "PRAGMA foreign_keys=ON"` (line 15) ✅ (D-A6 enabler)
  - `spring.liquibase.change-log: classpath:db/changelog/db.changelog-master.xml` (line 17) ✅
- **Match:** ✅

### V3: `src/main/resources/db/changelog/db.changelog-master.xml`
- **RF claim:** Inline `<changeSet>` (D-A8 grouping); PK columns `<column type="INTEGER">` + `<constraints primaryKey="true" nullable="false"/>` БЕЗ `autoIncrement`; FK + index.
- **Actual (57 lines):**
  - XSD `dbchangelog-4.27.xsd` (line 6) ✅ (RF §2 D3)
  - Single `<changeSet id="01-init-sessions-and-messages" author="MENTOR-2/phase-a">` (line 8) ✅
  - `sessions.id` — `type="INTEGER"`, `primaryKey="true" nullable="false"` БЕЗ `autoIncrement` (lines 11-13) ✅ (D-A4)
  - `sessions.topic VARCHAR(255) NOT NULL`, `style VARCHAR(255) nullable`, `created_at/updated_at DATETIME NOT NULL` ✅
  - `messages.id` — same pattern БЕЗ autoIncrement (lines 27-29) ✅
  - `messages.session_id BIGINT NOT NULL FK fk_messages_sessions → sessions(id)` (lines 30-34) ✅
  - `role VARCHAR(16)`, `content CLOB`, `position INT`, `created_at DATETIME` ✅
  - `<createIndex tableName="messages" indexName="idx_messages_session_position">` on `(session_id, position)` (lines 49-52) ✅
- **Match:** ✅
- **Empirical Q-R4 verification:** independent re-run of tests created `target/test-data/test-context-*.db`. RF §3 AC-3 cited probe output via SchemaProbe.java showing `id INTEGER NOT NULL ... PRIMARY KEY (id)` без AUTOINCREMENT. Не повторял probe (RF claim plausible + test 8/8 means schema valid; если AUTOINCREMENT дубликат был бы — тесты падали бы на CREATE TABLE).

### V4: `src/main/java/kz/mentor/englishaimentor/session/SessionRepository.java`
- **RF claim:** `JdbcClient` constructor injection через Lombok, `@Transactional` на mutating, INSERT-id через `SELECT last_insert_rowid()`, никаких `KeyHolder`.
- **Actual (95 lines):**
  - `@RequiredArgsConstructor` (line 14), `private final JdbcClient jdbcClient` (line 25) — конструкторная инжекция ✅
  - `@Transactional` на `save()` (line 27), `update()` (line 71), `deleteById()` (line 88) ✅
  - `save()`: INSERT (lines 33-41) + `SELECT last_insert_rowid()` (line 43-45) — pattern correct (D-A5) ✅
  - Никаких `import KeyHolder`, `getGeneratedKeys`, `RETURN_GENERATED_KEYS` (verified `grep`) ✅
  - Timestamps через `Instant.toString()` / `Instant.parse(rs.getString(...))` — соответствует RF §2 D2 (FC15 mitigation) ✅
- **Match:** ✅

### V5: `src/main/java/kz/mentor/englishaimentor/session/MessageRepository.java`
- **RF claim:** Аналогичный pattern, `findBy...OrderByPosition` использует index, `shouldEnforceForeignKey` test-guard работает.
- **Actual (76 lines):**
  - `@RequiredArgsConstructor` + `private final JdbcClient` ✅
  - `@Transactional` на `save()` (line 28), `deleteBySessionId()` (line 70) ✅
  - `findBySessionIdOrderByPosition`: `ORDER BY position ASC` (line 56) — index path ✅
  - INSERT + `SELECT last_insert_rowid()` pattern — correct ✅
  - Reads `role` через `MessageRole.valueOf(rs.getString("role"))` — type-safe ✅
- **Match:** ✅

### V6: `src/test/java/kz/mentor/englishaimentor/session/MessageRepositoryIntegrationTest.java`
- **RF claim:** file-based test DB, `shouldEnforceForeignKey()` обязательный test-guard.
- **Actual (87 lines):**
  - `@SpringBootTest` + `@TestPropertySource("spring.datasource.url=jdbc:sqlite:target/test-data/test-messages-${random.uuid}.db")` (lines 19-22) ✅
  - `@BeforeAll Files.createDirectories(Paths.get("target/test-data"))` (lines 31-34) — Q2=d test-side mkdir ✅
  - `shouldEnforceForeignKey()` (lines 65-74): INSERT с `session_id=999_999_999` → `assertThatThrownBy(...).hasMessageContaining("FOREIGN KEY constraint failed")` ✅ (D-A6 mandatory test-guard)
  - `shouldPersistMessagesAndQueryByPosition()`: 3 messages + ordering check ✅
  - `shouldDeleteBySessionId()`: cleanup verification ✅
  - Никаких `:memory:` (grep verified) ✅
- **Match:** ✅

### V-bonus: `Session.java` + `Message.java` (quick spot-check, не считается в ratio)
- **Session.java (12 lines):** record с 5 components, без JPA, без Lombok. ✅
- **Message.java (18 lines):** record с 6 components + **nested** `MessageRole { SYSTEM, USER, ASSISTANT }` (D-A8 grouping confirmed). ✅

## Commands Executed

| # | Command | Result |
|---|---------|--------|
| 1 | `grep -rE "KeyHolder\|getGeneratedKeys\|RETURN_GENERATED_KEYS" src/main/java/kz/mentor/` | empty — D-A5 enforced ✅ |
| 2 | `grep -rE "javax\.persistence\|jakarta\.persistence" src/main/java/kz/mentor/` | empty — D-A1/no-JPA enforced ✅ |
| 3 | `grep -r ":memory:" src/test/java/kz/mentor/` | empty — D-A7 enforced ✅ |
| 4 | `find src -type f \( -name "*.java" -o -name "*.yml" -o -name "*.xml" -o -name "*.properties" \) \| sort` | 10 source files (5 main java + 2 main resources + 3 test java); `application.properties` отсутствует (deleted as RF claimed) ✅ |
| 5 | `JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64 ./mvnw test` (independent re-run после `rm -rf target/test-data`) | `Tests run: 8, Failures: 0, Errors: 0, Skipped: 0` + `BUILD SUCCESS` ✅ — RF AC-9 confirmed independently |

## Discrepancies Found

**No discrepancies.**

Все 6 проверенных файлов соответствуют RF §1 описаниям; все запрещённые паттерны (KeyHolder, JPA, `:memory:`) отсутствуют; build/tests зелёные на independent re-run; deleted `application.properties` подтверждён через `find`.

## Knowledge Citations Verified

> Verifying HL §7.2 (Phase A) + ONB §7 citations resolve to real items.

| # | Artifact | Citation | Link resolves? | Item exists? |
|---|----------|----------|----------------|--------------|
| 1 | Phase A HL §7.2 #1 | Master HL §4 Phase A → D-A1..D-A8 | ✅ | ✅ (8 D-A records present) |
| 2 | Phase A HL §7.2 #2 | RES iter2 §Findings Map → Concrete schema | ✅ | ✅ (schema table present in iter2 RES) |
| 3 | Phase A HL §7.2 #3 | RES iter2 D-R10 (`last_insert_rowid()`) | ✅ | ✅ |
| 4 | Phase A HL §7.2 #4 | RES iter2 D-R8 + CH2.3 (FK pragma + test-guard) | ✅ | ✅ (D-R8 в RES iter2; CH2.3 в iter2/4_challenge.md) |
| 5 | Phase A HL §7.2 #5 | KNOWLEDGE.md §1 D4 (verify command) | ✅ | ✅ |
| 6 | Phase A HL §7.2 #6 | CLAUDE.md Code Standards | ✅ | ✅ |
| 7 | Phase A HL §7.2 #7 | conventions.md §6 (scope budgets) | ✅ | ✅ |
| 8 | ONB §7 #8 | Master HL §7.2 #1 → KNOWLEDGE.md §1 D3 (RU artefacts) | ✅ | ✅ |
| 9 | ONB §7 #9 | Master HL §7.2 #4 → conventions.md §14 (anti-patterns) | ✅ | ✅ |
| 10 | ONB §7 #10 | Master HL §7.2 #5 → TECH_DEBT.md TD-1 | ✅ | ✅ (TD-1 → triggered Q1, addressed via `application.yml`) |
| 11 | ONB §7 #12 | Master HL §7.2 #8 → RES iter1 D-R1, D-R2, D-R3 | ✅ | ✅ |
| 12 | ONB §7 #13 | Master HL §7.2 #9 → RES iter2 D-R7..D-R13 | ✅ | ✅ |
| 13 | ONB §7 N1 (new PV) | Spring Boot 4 split test-starters (inspection of pom.xml) | ✅ | ✅ (verified — `liquibase-test`/`restclient-test`/`webmvc-test` в pom.xml lines 62-76) |
| 14 | ONB §7 N2 (new PV) | `spring-boot-docker-compose` auto-activation (pom.xml lines 47-51) | ✅ | ✅ (verified) |

**Hallucination check:** 0/14 — все ссылки разрешаются в реальные artefacts/items.

## Checkpoint

**Self-check:**
- [x] Opened ≥ ⌈11 × 0.42⌉ = 5 файлов и записал findings? **Yes — 6 файлов опрошено + 2 quick-check (Session/Message).**
- [x] Ran at least 1 build/test command? **Yes — independent `./mvnw test` re-run после `rm -rf target/test-data` → 8/8 PASS.**
- [x] Each RF §3 (AC) checkmark verified against actual file? **Yes — 9 ACs cross-checked в TS↔RF table в map.md + spot-checks выше (PRAGMA в yml, last_insert_rowid в обоих репозиториях, FK guard в тесте, no AUTOINCREMENT в DDL XML).**
- [x] KNOWLEDGE.md checked — contradictions with changes documented? **No contradictions.** KNOWLEDGE.md §1 содержит D1-D5 (TFW init), §3 пуст. Phase A не противоречит ни одному D-record. Новые architectural decisions (D-A1..D-A8) не дублируют existing entries.
- [x] Knowledge Citations from HL §7.2 and ONB §7 verified? **14/14 resolve, 0 hallucinations.**

Stage complete: YES
