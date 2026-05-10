# Map — "What was done?"

> **Mindset:** Experienced newcomer. You arrived after someone else's work. Understand before you judge. No opinions yet — only comprehension.
> **Test:** "Can I explain what was done to someone who hasn't read the RF?"
> RF: [RF Phase A](../RF__phase-a__persistence_foundation.md)
> TS: [TS Phase A](../TS__phase-a__persistence_foundation.md)
> Mode: code

## Understanding

Executor создал persistence-фундамент CLI-ментора: добавил `spring-boot-starter-jdbc` в `pom.xml`, заменил пустой `application.properties` на полноценный `application.yml` (datasource SQLite, Liquibase, web=none, FK pragma init-sql, docker-compose disabled), создал Liquibase changelog с inline `<changeSet>` для двух таблиц (`sessions`, `messages` + FK + index `(session_id, position)`), реализовал доменные records `Session`/`Message` (с nested enum `MessageRole`) и репозитории `SessionRepository`/`MessageRepository` на `JdbcClient` (constructor injection через `@RequiredArgsConstructor`, `@Transactional` на mutating-методах, INSERT-id через `SELECT last_insert_rowid()`), плюс 3 integration-теста на file-based SQLite (включая обязательный `shouldEnforceForeignKey()` D-A6 test-guard). Два значимых отклонения от TS: (1) timestamps сериализуются через ISO-8601 String (`Instant.toString()` / `Instant.parse()`), а не `Timestamp.from(Instant)` — обусловлено xerial sqlite-jdbc two-way mismatch (RF §2 D2, FC15); (2) `@Transactional` обязателен на всех save/update/delete (RF §2 D1, mitigation Risk #1 из ONB). Build зелёный 8/8 тестов, generated DDL подтверждает отсутствие AUTOINCREMENT (Q-R4 closed empirically).

## TS ↔ RF Alignment

| TS requirement | RF claim | Aligned? |
|----------------|----------|----------|
| AC-1 build with new dep, no version conflicts | RF §3 AC-1 + §4 `BUILD SUCCESS` | ✅ |
| AC-2 app starts as CLI (no Tomcat) | RF §3 AC-2 + Liquibase log без Tomcat-упоминаний | ✅ |
| AC-3 schema valid + DDL без AUTOINCREMENT | RF §3 AC-3 + DDL probe output | ✅ |
| AC-4 domain records без JPA, MessageRole nested | RF §3 AC-4 + grep empty | ✅ |
| AC-5 SessionRepository через last_insert_rowid (no KeyHolder) | RF §3 AC-5 + D1 `@Transactional` | ✅ |
| AC-6 MessageRepository ordered query | RF §3 AC-6 + index используется | ✅ |
| AC-7 FK pragma + shouldEnforceForeignKey() pass | RF §3 AC-7 + test зелёный | ✅ |
| AC-8 file-based test DB | RF §3 AC-8 + grep `:memory:` empty | ✅ |
| AC-9 verify gate green | RF §3 AC-9 + 8/8 tests | ✅ |
| DoD §8 file budget | RF §1 totals 11 touched / 8 new exactly | ✅ (boundary) |
| DoD §9 no JPA | RF §3 AC-4 grep | ✅ |
| DoD §10 constructor injection production | RF §3 AC-5/AC-6 `@RequiredArgsConstructor` | ✅ |
| DoD §11 no extra deps | RF §1 modified pom.xml только starter-jdbc | ✅ |

## Deviations from TS

1. **Timestamp serialization (RF §2 D2):** TS §6 Tech Guidance показывал `Timestamp.from(Instant)` в pseudocode (`.param("createdAt", now)`), но executor выбрал ISO-8601 String (`Instant.toString()` + `Instant.parse()`). Обоснование в RF: первый прогон тестов выявил xerial двунаправленный mismatch (FC15). Согласуется с iter2 D-R12 «`DATETIME → TEXT (ISO-8601)`» — это formal alignment, не отклонение от research findings. **Net deviation:** только от TS §6 примера, не от исследовательских решений.
2. **`@Transactional` на всех mutating-методах (RF §2 D1):** TS §6 Tech Guidance отмечал «executor decides, RF deviation» для `@Transactional` на `save()`. Executor применил `@Transactional` на save/update/delete систематически — **расширение** относительно «может быть нужно» в TS. Документировано в RF §2.
3. **Liquibase XSD `dbchangelog-4.27.xsd` (RF §2 D3):** TS §6 примере был `dbchangelog-4.31.xsd`. Executor выбрал 4.27 как стабильную forward-compatible версию. Build-validated.
4. **Q1=a applied via `application.yml`:** `spring.docker.compose.enabled: false` добавлен (per ONB Q1=a Coordinator approval). Не было в TS изначально — добавлено как Coordinator answer.
5. **Q3=b applied:** `EnglishAiMentorApplicationTests.java` модифицирован для file-based test DB. Был в TS только как «not in §4 file list» — стал legitimate modification per Coordinator approval.

## Checkpoint

**Self-check:**
- [x] Read RF §1-§5 completely? (also §6-§8)
- [x] Read TS DoD and matched each item to RF §3? (см. TS↔RF table выше — 13 items aligned)
- [x] Read HL §7 Principles — can I state the design philosophy? Принципы P1 (явный код > магия), P3 (сессия = system prompt + история), P4 (persistence first-class), P5 (CLI без web), P6 (constructor injection), P7 (verify before RF), P8 (RU artefacts / EN code) — все применимы к Phase A.
- [x] Read ONB — were blocking questions resolved? Q1=a, Q2=d, Q3=b — все три approved Coordinator (запись в ONB §3); see RF D4-D6.

Stage complete: YES
