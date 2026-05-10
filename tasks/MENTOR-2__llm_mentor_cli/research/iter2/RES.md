# RES — MENTOR-2: LLM Mentor CLI MVP (iter2)

> **Date**: 2026-05-10
> **Author**: Researcher (AI)
> **Status**: 🔬 RES — Synthesis complete
> **Parent HL**: [HL MENTOR-2](../../HL-MENTOR-2__llm_mentor_cli.md)
> **Predecessor**: [RES iter1](../iter1/RES.md)
> **Mode**: Pipeline / focused (`tfw.research.modes.focused`) — comparison-matrix-mode (fewer than 3 dimensions)

---

## Research Context

Iter1 закрыл архитектурный выбор Phase A/B/C (D-R1..D-R6: JdbcClient + Vanilla CLI + Strict OpenAI). Остались два production-вопроса для Phase A TS, фиксированные как Open Threads iter1: (1) SQLite-specific Liquibase changeset DDL — типы данных, FK pragma, AUTOINCREMENT-семантика; (2) транзитивность `spring-jdbc` через `spring-boot-starter-liquibase` 4.0.6. Цель iter2 — узкая верификация этих деталей перед Phase A TS, чтобы не получить REVISE-цикл из-за «известных» SQLite-ловушек.

## Briefing

Reference: [`1_briefing.md`](1_briefing.md). Iter2 не вводит новых гипотез — закрывает Open Threads #1, #2 из iter1 (Open Thread #3 «system-prompt template best practices» исключён user-direction в Plan iteration gate). Mode: comparison matrix (2 узких вопроса вместо 3+ независимых dimensions).

## Decisions

| # | Decision | Rationale |
|---|----------|-----------|
| **D-R7** | **PK column для SQLite — `<column type="INTEGER"><constraints primaryKey="true" nullable="false"/></column>` БЕЗ `autoIncrement="true"`.** SQLite автоматически делает `INTEGER PRIMARY KEY` rowid-alias, INSERT без значения id присваивает `MAX(rowid)+1`. | External: [Liquibase Issue #2362](https://github.com/liquibase/liquibase/issues/2362) + [Liquibase forum #1208](https://forum.liquibase.org/t/autoincrement-for-primarykey-of-type-int-in-sqlite-generates-incorrect-sql-statements/1208) — известный bug: Liquibase под SQLite генерирует **`AUTOINCREMENT AUTOINCREMENT`** (дубликат) при `autoIncrement="true"`. Workaround «drop attribute» — single-line, без overhead. SQLite docs ([sqlite.org/autoinc](https://sqlite.org/autoinc.html)) подтверждают, что `AUTOINCREMENT` keyword не нужен для авто-инкремента и прямо рекомендуется его избегать. Challenge CH2.1 confirmed. |
| **D-R8** | **FK enforcement: `spring.datasource.hikari.connection-init-sql: PRAGMA foreign_keys=ON` в `application.yml`.** Pragma per-connection; HikariCP применяет init-sql на каждом acquire из pool. Не дублировать в Liquibase changeset через `<sql>` (ту же pragma Hikari уже применит к Liquibase-connection-у). | Gather G2.3, Extract E2.3, Challenge CH2.3 verified. SQLite по умолчанию **НЕ** enforces FK ([sqlite.org/foreignkeys](https://sqlite.org/foreignkeys.html)). Альтернативы (JDBC URL parameter, custom DataSource, SQL в changeset) — менее идиоматичны или не работают per-connection. Mandatory test-guard: `MessageRepositoryIntegrationTest.shouldEnforceForeignKey()` — INSERT с несуществующим `session_id` должен fail. Если test зелёный — pragma не применилась (regression detected). |
| **D-R9** | **Добавить `spring-boot-starter-jdbc` явно в pom.xml.** Не полагаться на транзитив через `spring-boot-starter-liquibase` 4.0.6. | Web search не дал однозначного ответа на транзитивность (Maven Central truncate'ит dependency tree). Decision-rule: при неоднозначности — explicit starter. Cost = 1 строка, Maven dedup'ает дубликаты транзитивных зависимостей без negative effect. Documents intent в pom.xml. Source: [Spring Boot 4 jdbc autoconfigure docs](https://docs.spring.io/spring-boot/api/java/org/springframework/boot/jdbc/autoconfigure/package-summary.html) — `JdbcClient` autoconfigured при наличии starter-jdbc + driver + DataSource bean. |
| **D-R10** | **Получение auto-generated id — через `SELECT last_insert_rowid()` после INSERT, НЕ через `KeyHolder` / `getGeneratedKeys()`.** | Challenge-derived (CH2.2). xerial sqlite-jdbc исторически бросает `SQLFeatureNotSupportedException` на `getGeneratedKeys()` ([xerial issue #996](https://github.com/xerial/sqlite-jdbc/issues/996)) — fragile contract; xerial 3.51.0.0 (Nov 2025) могла исправить, но полагаться — хрупкость. `last_insert_rowid()` per-connection, гарантированно последний `id` в той же transaction (Spring `JdbcClient` + TransactionAware DataSource обеспечивает single-connection scope). Pedagogically clearer (Principle 1): ученик видит SQLite-specific pattern, не Spring magic. Cost: 1 extra round-trip к БД per save() — приемлемо для CLI MVP с одиночными INSERT'ами. |
| **D-R11** | **Integration-тесты — на file-based SQLite (`target/test-data/test-${random}.db`), НЕ `:memory:`.** | Challenge-derived (CH2.4). `:memory:` SQLite — **per-connection** database ([sqlite.org/inmemorydb.html](https://www.sqlite.org/inmemorydb.html)): каждая connection в Hikari pool видит свою отдельную БД, таблицы созданные Liquibase в одной connection невидны в другой. Это anti-pattern для тестов с pool. Альтернативы: (a) `jdbc:sqlite::memory:?cache=shared` — shared in-memory, но subtle; (b) file-based с `@AfterAll`-cleanup. Выбран (b): поведенчески идентично production, проще объяснить, надёжнее тестирует FK enforcement. Согласуется с CLAUDE.md «integration с реальным SQLite (не моки)». |
| **D-R12** | **Concrete schema для двух таблиц зафиксирована** (см. §Findings Map → schema table). Liquibase generic types: `BIGINT` (FK), `VARCHAR(N)` (короткие строки), `CLOB` (content), `DATETIME` (timestamps), `INT` (position), `INTEGER` (primary key, без autoIncrement per D-R7). Index `(session_id, position)` на `messages` для query history в порядке. | Gather G2.1 — Liquibase `convertDataTypes=true` (default) корректно мапит generic-типы в SQLite storage classes (NULL/INTEGER/REAL/TEXT/BLOB через type-affinity). `DATETIME` сериализуется как ISO-8601 TEXT — стандартный SQLite-pattern. Extract E2.2 schema validated против Phase A use-cases (CRUD сессий + history retrieval по `session_id` + ordering). |
| **D-R13** | **Phase A grouping: `MessageRole` nested enum в `Message` + Liquibase master changelog inline (master + initial changeset в одном файле) → 8 new files exactly (`max_new_files` budget).** | Extract E2.6 — без grouping deliverables дают 10 new files (overflow на 2 от budget=8). Опции: (a) `MessageRole` enum как nested type в record `Message` — структурно валидно (Java 21 records поддерживают); (b) inline `<changeSet>` в `db.changelog-master.xml` без отдельного `01-init.xml` — Liquibase позволяет, для MVP с одним changeset — естественно. Combined: 8 new files exactly. Альтернатива — Coordinator override budget с justification (backup option). |

## Open Questions

| # | Question | Status | Answer |
|---|----------|--------|--------|
| Q-R4 | Какой именно SQL генерирует Liquibase для `<column type="INTEGER"><constraints primaryKey="true" nullable="false"/></column>` под xerial sqlite-jdbc 3.51.x на Spring Boot 4.0.6? | empirical | Phase A executor выполнит smoke-test после первого `./mvnw clean install` (ожидаем `INTEGER PRIMARY KEY NOT NULL` без AUTOINCREMENT-дубликата). Если получит дубликат — fallback на `<sql dbms="sqlite">` raw block. Не блокирует архитектуру. |
| Q-R5 | xerial 3.51.0.0 (Nov 2025) — `getGeneratedKeys()` всё ещё бросает `SQLFeatureNotSupportedException` или fixed? | empirical (Phase A optional) | D-R10 уже выбрал `last_insert_rowid()` независимо от xerial-fix-status. Если Phase A executor захочет упростить — может смоук-тестировать KeyHolder; если работает — допустимый refactor (но D-R10 предпочтительнее по pedagogical clarity). Не блокер. |
| Q-R-iter1 (Q-R2 carried) | `spring-jdbc` транзитивность через `spring-boot-starter-liquibase` 4.0.6 | answered (косвенно) | D-R9: добавляем `spring-boot-starter-jdbc` явно — вопрос транзитивности становится не релевантен, контракт явный. |
| Q-R-iter1 (Q-R3 carried) | Liquibase XML changeset формат для SQLite | answered | D-R12: concrete schema fix'ed; types: `BIGINT`/`VARCHAR(N)`/`CLOB`/`DATETIME`/`INT`/`INTEGER` (PK). |

## Hypotheses (from HL §10)

| # | Hypothesis | HL Status | RES Status (iter2) | Evidence |
|---|-----------|-----------|---------------------|----------|
| _(none — iter2 закрывает Open Threads из iter1, не открывает новых гипотез)_ | — | — | — | — |

## HL Update Recommendations

| # | What to update | Source |
|---|---------------|--------|
| U11 | §4 Phase A «Key decisions»: добавить **D-A4: PK column без `autoIncrement="true"` (Liquibase + SQLite generates duplicate AUTOINCREMENT — known bug)** | D-R7 |
| U12 | §4 Phase A «Key decisions»: добавить **D-A5: retrieve generated id через `SELECT last_insert_rowid()`, не KeyHolder** | D-R10 |
| U13 | §4 Phase A «Key decisions»: добавить **D-A6: FK pragma через `spring.datasource.hikari.connection-init-sql` + integration test guard** (`shouldEnforceForeignKey()`) | D-R8 |
| U14 | §4 Phase A «Key decisions»: добавить **D-A7: integration-тесты на file-based SQLite в `target/test-data/test-${random}.db`, не `:memory:`** | D-R11 |
| U15 | §4 Phase A Deliverables: refine «verify транзитивность через liquibase-starter в iter2» → «**добавить `spring-boot-starter-jdbc` явно** в pom.xml» | D-R9 |
| U16 | §4 Phase A Deliverables: заменить общий «changeset, создающий таблицы sessions и messages» на **concrete schema table** (см. §Findings Map → schema table iter2) | D-R12 |
| U17 | §4 Phase A Deliverables: добавить guidance «**file count target = 8 new files**» с grouping (`MessageRole` nested в `Message`, master changelog inline) | D-R13 |
| U18 | §11 Strategic Insights: добавить **S10** «Liquibase + SQLite + `autoIncrement="true"` = duplicate AUTOINCREMENT bug — известная ловушка, не использовать в SQLite-проектах» (constraint, для tfw-knowledge) | D-R7 |
| U19 | §11 Strategic Insights: добавить **S11** «xerial sqlite-jdbc `getGeneratedKeys()` исторически ненадёжен → `SELECT last_insert_rowid()` — preferred pattern для SQLite» (constraint, для tfw-knowledge) | D-R10 |
| U20 | §11 Strategic Insights: добавить **S12** «`:memory:` SQLite — per-connection database, в Hikari pool каждая connection видит свою БД → file-based test DB обязательна для integration-тестов с pool» (constraint, для tfw-knowledge) | D-R11 |
| U21 | §9 Risks: понизить «Длинная история превышает context window LLM» — без изменений (вне scope iter2). Добавить новый Low/Medium **«Liquibase autoIncrement bug под SQLite»** — mitigation: D-R7 (resolved-incompatibility, для трейс-целостности). | D-R7 |
| U22 | §10 RESEARCH Case → Hypotheses table: добавить пометку «iter2 не открывал новых H — закрывал Open Threads» с pointer на iter2 D-R7..D-R13. | iter2 scope |

## Fact Candidates

> **Cognitive mode:** Pure reporting — record factual observations without interpretation.
> **Scope:** Agent-observed project patterns, surfaced during research and applicable to THIS project.
> Iter2 не имел человеческих briefing-turn'ов (scope полностью предзаписан в iter1 RES + Plan iteration gate), поэтому новые stakeholder/philosophy candidates отсутствуют. Constraint-candidates ниже выведены из external sources, но применимы к проекту как «не-делать» правила.

| # | Category | Candidate | Source | Confidence |
|---|----------|-----------|--------|------------|
| FC8 | constraint | Для SQLite-проектов в этом репозитории НЕ использовать Liquibase `autoIncrement="true"` для primary key — Liquibase генерирует дубликат `AUTOINCREMENT AUTOINCREMENT`. Использовать `<column type="INTEGER">` + `<constraints primaryKey="true" nullable="false">`; SQLite автоматически сделает rowid alias. | iter2 D-R7, [Liquibase Issue #2362](https://github.com/liquibase/liquibase/issues/2362) | ★★★ |
| FC9 | constraint | Для SQLite-проектов в этом репозитории получение auto-generated id — через `SELECT last_insert_rowid()` после INSERT, не через Spring `KeyHolder` (xerial sqlite-jdbc исторически бросает `SQLFeatureNotSupportedException` на `getGeneratedKeys()`). | iter2 D-R10, [xerial issue #996](https://github.com/xerial/sqlite-jdbc/issues/996) | ★★☆ |
| FC10 | constraint | Для integration-тестов с реальным SQLite в Hikari pool ОБЯЗАТЕЛЬНО file-based DB (`target/test-data/test-${random}.db`), не `:memory:` — последняя per-connection, каждый pool acquire даёт пустую БД. | iter2 D-R11, [sqlite.org/inmemorydb](https://www.sqlite.org/inmemorydb.html) | ★★★ |
| FC11 | convention | FK enforcement в SQLite на Spring Boot — через `spring.datasource.hikari.connection-init-sql: PRAGMA foreign_keys=ON` (per-connection pragma). Дублировать в Liquibase changeset не нужно. | iter2 D-R8 | ★★★ |
| FC12 | convention | Decision-rule для проекта: «при неоднозначной транзитивности зависимостей — добавлять starter явно». Применено к `spring-boot-starter-jdbc` в pom.xml. | iter2 D-R9 | ★★☆ |
| FC13 | convention | Phase scope budget overflow — first option = grouping (nested types, inline changesets), backup = Coordinator override с justification. Iter2 для Phase A: `MessageRole` nested в `Message`, master+initial changeset inline → 8 new files exactly. | iter2 D-R13 | ★★☆ |

> ★★★ = uses tier; ★★☆ = strong indication; ★☆☆ = weak/needs corroboration.

## Strategic Insights (Research)

> Iter2 had no human briefing turns — scope, направление и ответы на user-direction Q1-Q3 предзаписаны в iter1. Per RES template: «If no human interaction occurred — write 'No strategic insights.'»

**No strategic insights** — все user-derived insights уже зафиксированы в RES iter1 §Strategic Insights (SS1 explicit-stdin philosophy, SS2 OpenAI cloud as schema reference, SS3 fail-fast offline behavior). Iter2 только закрыл production gotchas.

## Findings Map

**Phase A guidance package — flow от Open Threads к финальным D-records:**

```
   ┌────────────────────────────────────────┐
   │  Open Thread #1 (iter1):               │
   │  SQLite Liquibase DDL specifics        │
   └────────┬───────────────────────────────┘
            │
            ├── Gather G2.1 → types: BIGINT/VARCHAR/CLOB/DATETIME/INT
            │   ↓
            ├── Gather G2.2 → INTEGER PK без AUTOINCREMENT recommended
            │   ↓
            ├── Extract E2.1 🚨 Liquibase bug (duplicate AUTOINCREMENT)
            │   ↓
            ├── Challenge CH2.1 ✅ S2 confirmed
            │   ↓
            └─→ D-R7: drop autoIncrement attribute, INTEGER PK only
            │
            ├── Gather G2.3 → FK pragma via connection-init-sql
            │   ↓
            ├── Challenge CH2.3 ✅ + test-guard recommended
            │   ↓
            └─→ D-R8: hikari.connection-init-sql + shouldEnforceForeignKey()

   ┌────────────────────────────────────────┐
   │  Open Thread #2 (iter1):               │
   │  spring-jdbc transitivity              │
   └────────┬───────────────────────────────┘
            │
            ├── Gather G2.4 → ambiguous web evidence
            │   ↓
            ├── Decision rule: explicit starter at ambiguity
            │   ↓
            └─→ D-R9: add spring-boot-starter-jdbc explicitly

   ┌────────────────────────────────────────┐
   │  Production gotchas surfaced in iter2  │
   │  (NOT in iter1 Open Threads)           │
   └────────┬───────────────────────────────┘
            │
            ├── Challenge CH2.2 🚨 xerial getGeneratedKeys fragile
            │   ↓
            └─→ D-R10: SELECT last_insert_rowid() pattern
            │
            ├── Challenge CH2.4 🚨 :memory: SQLite per-connection
            │   ↓
            └─→ D-R11: file-based test DB
            │
            ├── Extract E2.6 → 10 new files > budget=8
            │   ↓
            ├── Challenge CH2.5 → grouping plan
            │   ↓
            └─→ D-R13: MessageRole nested + inline changelog → 8 files

   ┌────────────────────────────────────────┐
   │  Concrete schema (D-R12)               │
   │  Extract E2.2                          │
   └────────────────────────────────────────┘
```

**Phase A schema table (final):**

| Table | Column | Liquibase type | Constraints | SQLite affinity | Notes |
|-------|--------|----------------|-------------|-----------------|-------|
| sessions | id | `INTEGER` | primaryKey, NOT NULL, **БЕЗ autoIncrement** | INTEGER (rowid alias) | D-R7 |
| sessions | topic | `VARCHAR(255)` | NOT NULL | TEXT | from system prompt input |
| sessions | style | `VARCHAR(255)` | NULL allowed | TEXT | from system prompt input |
| sessions | created_at | `DATETIME` | NOT NULL | TEXT (ISO-8601) | default `now()` |
| sessions | updated_at | `DATETIME` | NOT NULL | TEXT | bumped on message append |
| messages | id | `INTEGER` | primaryKey, NOT NULL, **БЕЗ autoIncrement** | INTEGER | D-R7 |
| messages | session_id | `BIGINT` | FK → `sessions.id`, NOT NULL | INTEGER | enforced via D-R8 |
| messages | role | `VARCHAR(16)` | NOT NULL | TEXT | app-level enum SYSTEM/USER/ASSISTANT |
| messages | content | `CLOB` | NOT NULL | TEXT (no length limit) | full LLM message body |
| messages | position | `INT` | NOT NULL | INTEGER | ordering within session |
| messages | created_at | `DATETIME` | NOT NULL | TEXT | for chronological tie-break |

Index: `(session_id, position)` on `messages` — query history by session in order.

**Decision lineage (iter1 → iter2):**

```
iter1 D-R1 (JdbcClient primary)
        │
        ├─→ iter2 D-R7  (PK без autoIncrement)
        ├─→ iter2 D-R8  (FK pragma)
        ├─→ iter2 D-R9  (explicit starter-jdbc)
        ├─→ iter2 D-R10 (last_insert_rowid)
        ├─→ iter2 D-R11 (file-based test DB)
        ├─→ iter2 D-R12 (concrete schema)
        └─→ iter2 D-R13 (8 new files via grouping)

iter1 D-R5 (web-application-type=none)
        │
        └─→ iter2 E2.4 (no conflict с jdbc/liquibase/webmvc starters) → no new D
```

## Iteration Status

- **Iteration:** 2 of 2 (min) / 5 (max)
- **Hypotheses tested:** none new — iter2 закрыл Open Threads из iter1 (no H-driven scope).
- **Hypotheses deferred:** None.
- **Gaps discovered:** 1 — empirical smoke-test для Liquibase generated SQL под xerial sqlite-jdbc 3.51.x (выполняется Phase A executor через `./mvnw clean install` + проверка `sqlite_master` / `.schema`). Не блокирует архитектуру (есть fallback `<sql dbms="sqlite">` raw block). Зафиксировано как Q-R4.
- **Superseded decisions:** None. Iter1 не фиксировал stance на autoIncrement / FK pragma / generated-id retrieval (оставлял Phase A TS) — iter2 эти gaps закрывает, не отменяя iter1 D-records.

### Open Threads (for next iteration)

**No open threads.**

Iter2 закрыл оба Open Threads из iter1 (#1 SQLite Liquibase DDL, #2 spring-jdbc transitivity). Дополнительно surface'ились 2 production gotchas (xerial KeyHolder, `:memory:` SQLite) — обработаны stress-тестом и зафиксированы D-R10, D-R11. Open Thread #3 iter1 (system-prompt template) — out-of-scope per user-direction. Дальнейший research для Phase A/B/C нерелевантен; вопросы Q-R4, Q-R5 — empirical-verify в Phase A, не research-questions.

### Recommendation

- [x] **SUFFICIENT** — proceed to `/tfw-plan` to update HL (U11..U22) and write Phase A TS.
- [ ] **MORE NEEDED** — N/A (min iterations gate=2 reached; нет open threads; дальнейшие итерации = diminishing returns).
- [ ] **BLOCKED** — нет блокеров.

> ⚠️ Coordinator decides whether to continue or proceed. Researcher recommends but does NOT decide.

**Researcher's honest read:** Архитектурно iter1+iter2 покрывают Phase A полностью. Phase B/C не нуждаются в дополнительном research (D-B1..D-B3, D-C1..D-C4 уже зафиксированы iter1). Coordinator может перейти к `/tfw-plan` для HL update + Phase A TS. Финальные empirical-verify (Q-R4, Q-R5) — выполняются в Phase A `./mvnw clean install` smoke-test, fallback'и описаны.

## Conclusion

Iter2 (focused mode, 1 OODA loop per stage, comparison-matrix-mode) закрыл оба Open Threads iter1 и дополнительно вскрыл 2 production gotcha, которые без stress-тестирования всплыли бы в Phase A executor работе и стоили бы REVISE-цикла: (a) **Liquibase + SQLite generates duplicate `AUTOINCREMENT AUTOINCREMENT`** для PK с `autoIncrement="true"` — known bug, mitigated D-R7 (drop attribute, использовать `INTEGER` rowid alias); (b) **xerial sqlite-jdbc `getGeneratedKeys()` исторически бросает `SQLFeatureNotSupportedException`** — mitigated D-R10 (`SELECT last_insert_rowid()`), что также pedagogically clearer (Principle 1 «явный код > магия»). Дополнительно зафиксированы D-R8 (FK pragma per-connection), D-R9 (explicit starter-jdbc), D-R11 (file-based test DB вместо `:memory:`), D-R12 (concrete schema) и D-R13 (8 new files via grouping = в budget). Без research эти 5 production-deталей всплыли бы в момент `./mvnw clean install` после написания первого репозитория — стоимость переделки ~+0.5 фазы. Self-critique: focused mode + 1 loop per stage не дал более глубокой counter-evidence на D-R8 (в production может быть Hikari custom config где init-sql не применяется — упомянуто в CH2.3, но не verified другим источником) — для MVP риск low. Phase A guidance package полный; Coordinator → `/tfw-plan` для HL update + TS.

---

*RES — MENTOR-2: LLM Mentor CLI MVP (iter2) | 2026-05-10*
