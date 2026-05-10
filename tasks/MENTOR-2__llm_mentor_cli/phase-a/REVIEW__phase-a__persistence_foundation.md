# REVIEW — MENTOR-2 / Phase A: Persistence Foundation

> **Date**: 2026-05-10
> **Author**: Reviewer (AI)
> **Verdict**: ✅ **APPROVE**
> **Review Mode**: code
> **RF**: [RF Phase A](RF__phase-a__persistence_foundation.md)
> **TS**: [TS Phase A](TS__phase-a__persistence_foundation.md)
> **Stage files**: [`review/map.md`](review/map.md), [`review/verify.md`](review/verify.md), [`review/judge.md`](review/judge.md)
> Этот файл — синтез stage findings. Сырые свидетельства — в stage files.

---

## 1. Map

Executor реализовал persistence-фундамент CLI-ментора в строгом соответствии с research-зафиксированными решениями (D-A1..D-A8 = iter1+iter2 D-records): добавил `spring-boot-starter-jdbc` явно (D-R9), создал `application.yml` с FK pragma init-sql (D-R8) + `docker.compose.enabled=false` (Q1=a), Liquibase inline `<changeSet>` с `INTEGER PRIMARY KEY БЕЗ AUTOINCREMENT` (D-R7), Java records `Session`/`Message` (с nested `MessageRole`) и репозитории на `JdbcClient` через `@Transactional` save/update/delete (mitigation Risk #1) + `SELECT last_insert_rowid()` (D-R10), плюс 3 integration-теста на file-based SQLite (D-R11) включая обязательный `shouldEnforceForeignKey()` (D-A6 test-guard). Два значимых отклонения от TS — оба обоснованы в RF: (1) timestamps через ISO-8601 String вместо `Timestamp.from(Instant)` (FC15 — xerial two-way mismatch); (2) `@Transactional` систематически на mutating-методах (а не «может быть нужен»). Build зелёный, **8/8 тестов** на independent re-run.

## 2. Verify

| # | Что проверено | Результат | Evidence |
|---|---------------|-----------|----------|
| 1 | `pom.xml` modification | ✅ | [verify.md V1] — `spring-boot-starter-jdbc` без version, managed by parent BOM |
| 2 | `application.yml` структура (9 ожидаемых properties) | ✅ | [verify.md V2] — все 9 properties на правильных строках, `connection-init-sql: "PRAGMA foreign_keys=ON"` line 15 |
| 3 | Liquibase changelog DDL (PK без autoIncrement, FK, index) | ✅ | [verify.md V3] — XSD valid, оба PK columns `<column type="INTEGER"><constraints primaryKey nullable=false/>`, FK + index присутствуют |
| 4 | `SessionRepository` patterns (`@Transactional`, last_insert_rowid, no KeyHolder) | ✅ | [verify.md V4] — `grep KeyHolder` empty; INSERT + `SELECT last_insert_rowid()` corresponds to D-A5 |
| 5 | `MessageRepository` patterns + ordered query | ✅ | [verify.md V5] — same pattern; `ORDER BY position ASC` использует index |
| 6 | `MessageRepositoryIntegrationTest` (FK guard + file-based DB) | ✅ | [verify.md V6] — `shouldEnforceForeignKey()` line 65-74; `${random.uuid}` test DB path |
| 7 | Forbidden patterns absent (KeyHolder, JPA, `:memory:`) | ✅ | [verify.md Commands #1-3] — все три `grep` пустые |
| 8 | File budget compliance | ✅ | [verify.md Commands #4] — 10 source files (8 new + 2 not-in-scope) + 1 modified pom + 1 deleted properties = 11 touched / 8 new = budget exact |
| 9 | Build + tests independent re-run | ✅ | [verify.md Commands #5] — `Tests run: 8, Failures: 0, Errors: 0, Skipped: 0` + `BUILD SUCCESS` после `rm -rf target/test-data` (verifies fresh-state) |
| 10 | Knowledge Citations resolve (HL §7.2 + ONB §7) | ✅ | [verify.md §Knowledge Citations] — 14/14 resolve, 0 hallucinations |
| 11 | KNOWLEDGE.md contradictions | ✅ | [judge.md §Contradictions] — 0/7, Phase A эволюционирует «Persistence (план)» → факт без конфликтов с D1-D5 |

## 3. Judge

### Universal Checklist

| # | Check | Status | Evidence |
|---|-------|--------|----------|
| 1 | DoD met? (все 9 ACs + DoD §8-§11) | ✅ | judge.md §Universal #1: 9/9 ACs verified |
| 2 | Philosophy aligned (HL §7 P1-P8) | ✅ | judge.md §Universal #2: 7 of 8 принципов applied (P2 N/A для Phase A — LLM env vars в Phase B) |
| 3 | Tech debt documented | ✅ | RF §5 — 5 observations с file+line+type+description |
| 4 | Style & standards | ✅ | Lombok policy, Java records, RowMapper static, Spring Data naming convention |
| 5 | Observations collected | ✅ | 5 items, quality bar passed для 5/5 (см. Tech Debt Collected ниже) |
| 6 | RF completeness (§6-§8) | ✅ | §6 8 FCs (FC14-FC21), §7 «No strategic insights» (обоснованно), §8 2 ASCII diagrams |

### Mode-Specific Checklist (code)

| # | Check | Status | Evidence |
|---|-------|--------|----------|
| 7 | Code quality | ✅ | judge.md §Mode #7: Spring Data naming, records, RowMapper типизирован, Optional/List explicit |
| 8 | Test coverage | ✅ | judge.md §Mode #8: 8 тестов покрывают все public methods + edge cases (FK violation, ordering, timestamp bumping) |
| 9 | Security | ✅ | judge.md §Mode #9: env-vars placeholder, named SQL parameters (no injection), test DB через `${random.uuid}` |
| 10 | Breaking changes | ✅ | judge.md §Mode #10: greenfield project, deleted `application.properties` migrated полностью, Liquibase changeset is initial |

## 4. Verdict

### ✅ APPROVE

**Rationale:**
- **DoD complete (judge.md §Universal #1):** все 9 ACs верифицированы; build зелёный на independent re-run (verify.md Commands #5); файловый бюджет точно по лимиту (8 new = max 8); все запреты (KeyHolder, JPA, `:memory:`) подтверждены `grep` отсутствием.
- **Research findings polished (verify.md §Knowledge Citations):** D-A1..D-A8 mapping 1:1 с iter1+iter2 D-records; 14/14 ссылок resolve; никаких research-orphans.
- **Risk mitigation transparent (RF §2 D1, D2):** executor surface'нул две production-issues (xerial Timestamp mismatch + `@Transactional` для `last_insert_rowid()` race), обработал их в-place и задокументировал как FC15-FC16 для tfw-knowledge consolidation. Это образцовый «discover-fix-document» цикл.
- **Test-guard valid (verify.md V6):** `shouldEnforceForeignKey()` фактически бросает `FOREIGN KEY constraint failed` (verified в build log); ловит D-A6 regression если pragma slips.
- **Empirical Q-R4 closed (RF §3 AC-3):** generated DDL `INTEGER NOT NULL ... PRIMARY KEY (id)` без AUTOINCREMENT — confirmed via SchemaProbe.java; iter2 FC8 (Liquibase + SQLite duplicate AUTOINCREMENT bug) не сработал в нашем pattern (drop attribute = working mitigation).
- **No contradictions с KNOWLEDGE.md (judge.md §Contradictions):** 7 cross-checks все aligned.
- **Deviations все обоснованы:** TS §6 псевдокод с `Timestamp.from()` был неточен — RF §2 D2 явно объясняет переход на ISO-8601 String и привязывает к iter2 D-R12. TS §6 пометка «executor decides» для `@Transactional` — RF §2 D1 систематически применил, что — улучшение.

**Phase A передаёт KNW (Knowledge Capture):** RF §6 содержит 8 высококачественных Fact Candidates готовых к консолидации; запуск `/tfw-knowledge` рекомендован для FC8 (iter2) + FC14-FC21 (RF) перед Phase B.

## 5. Tech Debt Collected

> Quality bar applied: each item evaluated for "would the next developer hit this?". 5/5 RF observations promoted (3 high-actionability, 2 medium).

| # | Source | Severity | File | Description | Action |
|---|--------|----------|------|-------------|--------|
| TD-2 | RF §5 #1 | Low | `pom.xml:47-51` | `spring-boot-docker-compose` (runtime, optional) остаётся в pom.xml после Q1=a workaround через `application.yml`. Чистая resolution — либо удалить зависимость, либо наполнить `compose.yaml` реальным сервисом (postgres, redis). Связан с TD-1. | → backlog (вместе с TD-1, after Phase C если будут shared services) |
| TD-3 | RF §5 #2 | Medium | `EnglishAiMentorApplication.java:9-11` | Production первый запуск без `mkdir -p data` упадёт `SQLiteException: unable to open database file`. Фикс: либо `Files.createDirectories(Paths.get("data"))` до `SpringApplication.run`, либо README quickstart явно указывает создать директорию. | → Phase C (README quickstart) |
| TD-4 | RF §5 #3 | Low | `pom.xml:30` | Нет `<encoding>UTF-8</encoding>` в `<properties>` — наследуется platform encoding. На UTF-8 системах не проблема, но hidden risk на Windows / non-UTF-8 окружении. | → backlog (низкий приоритет, MVP не cross-platform) |
| TD-5 | RF §5 #4 | Low | 3× `*IntegrationTest.java` + `EnglishAiMentorApplicationTests.java` — `@BeforeAll Files.createDirectories(...)` | Дублирование 3×3 строк в 3 тестовых классах + 1 в bootstrap test. При добавлении 4-го integration-теста — рефактор через `AbstractIntegrationTest` base или JUnit 5 `Extension`. | → next phase (Phase B/C добавит ещё тесты — рефактор тогда) |
| TD-6 | RF §5 #5 | Low | `application.yml:14` | `maximum-pool-size: 2` — minimal SQLite single-writer. При первом запуске Liquibase migration может подвесить второй startup-acquire на ~1-2 сек. Для CLI MVP не критично; для будущей multi-user конфигурации (Phase D+) → WAL mode (`PRAGMA journal_mode=WAL`) + увеличить pool. | → backlog (out of scope MVP, Phase D+ если масштабирование появится) |

## 6. Traces Updated

- [ ] README Task Board — статус будет обновлён на `📚 KNW` после этого REVIEW (см. Step 7 ниже)
- [ ] HL status — Phase A complete; Master HL status станет: «Phase A done, Phase B/C TODO» (обновляется в Master HL header)
- [ ] project_config.yaml — `initial_seq` не инкрементируется (multi-phase task: MENTOR-2 ещё в работе)
- [ ] Other project files — TECH_DEBT.md → append TD-2..TD-6
- [x] **tfw-docs: Applied** (2026-05-10) — обновлены `KNOWLEDGE.md` §1 (компоненты: Persistence «план» → факт; добавлены 5 новых компонент: Конфигурация, Доменная модель, Репозитории, Integration tests, REST API dormant), §1 Architecture decisions (D6-D12 added: persistence stack + 6 Phase A patterns), §2 Key Artifacts (5 entries для MENTOR-2: Master HL, RES iter1/iter2, RF Phase A, REVIEW Phase A), §3 Legacy & Deprecation (7 entries: `application.properties` deleted; Spring Data JDBC + docker-compose autostart + `Timestamp.from(Instant)` + `KeyHolder` + Liquibase autoIncrement + `:memory:` tests — все avoided для проекта). `TECH_DEBT.md` уже обновлён Reviewer'ом (TD-2..TD-6).
- [ ] **tfw-knowledge: Deferred to batch** — RF §6 + iter1/iter2 RES + REVIEW §7 суммарно 23 Fact Candidate (FC1-FC23). `tfw.knowledge.interval=5` threshold ещё не достигнут (last_consolidation_seq=0, current=1 после MENTOR-1; MENTOR-2 multi-phase ещё в работе). Reviewer recommends: **consolidate один раз после Phase B/C закрытия** для cohesion (Phase B принесёт LLM-client FCs, Phase C — CLI orchestration FCs).

## 7. Fact Candidates

> Reviewer-observed во время review.

| # | Category | Candidate | Source | Confidence |
|---|----------|-----------|--------|------------|
| FC22 | convention | Multi-phase TFW review: при independent re-run тестов перед approve — `rm -rf target/test-data && ./mvnw test` ловит 2 типа regression: (a) state-dependent test bugs (если test полагается на leftover `*.db`); (b) `@BeforeAll` mkdir идемпотентность. Phase A прошёл — pattern проверен. Применять как стандартный verify-step для projects с file-based test fixtures. | Reviewer, [verify.md Commands #5] | Medium |
| FC23 | risk | Phase A scope ходит точно по boundary `max_new_files=8` (8/8 exactly через D-A8 grouping). При любом дополнительном новом файле в Phase A (например, `LiquibaseConfig.java` для programmatic schema overrides) overflow — нужен Coordinator override. **Implication для Phase B/C:** budget-aware planning обязателен; если Phase B хочет добавить `LlmClientFactory` + `LlmProperties` + DTO + exception types — может потребоваться grouping (как с `MessageRole nested`). | Reviewer, RF §1 file budget table | High |

## Knowledge Capture markers

- **tfw-docs:** Applied — обязателен после этого REVIEW (см. Step 8).
- **tfw-knowledge:** Deferred to batch — рекомендую consolidate после Phase B/C закрытия, чтобы FC из всех 3 фаз обработались вместе (cohesion + threshold).

---

*REVIEW — MENTOR-2 / Phase A: Persistence Foundation | 2026-05-10*
