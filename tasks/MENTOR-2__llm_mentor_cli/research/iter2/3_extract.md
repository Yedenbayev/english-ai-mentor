# Extract — Iteration 2

> **Mindset:** Аналитик. Сырые findings из Gather есть — стрóим структуру, ищем взаимодействия рекомендаций. Делаем видимыми проблемы, которые не видны в изоляции.
> **Test:** «Раскрывает ли мой synthesis минимум одну interaction-проблему, которую Gather в изоляции не показал?»
> Parent: [HL MENTOR-2](../../HL-MENTOR-2__llm_mentor_cli.md)
> Predecessor: [RES iter1](../iter1/RES.md)
> Goal (HL §1): «Научиться вызывать LLM API и осмысленно управлять сессиями обсуждений».

## Adapted Mode (no Configuration Space)

Iter2 Gather использовал **comparison matrix mode** (2 узких вопроса, не 3+ dimensions). Per template: «Extract and Challenge adapt accordingly» — здесь Extract:
1. **Synthesizes** 4 Gather рекомендации в единый Phase A TS guidance package.
2. **Surfaces interactions** между рекомендациями (особенно опасные).
3. **Делает видимыми** проблемы, которые в изоляции (Gather) не видны.

Configuration Space-таблицы нет — вместо неё **Synthesis matrix** + **Interaction analysis**.

## Synthesis matrix — Phase A TS guidance package

| # | Рекомендация (из Gather) | Phase A TS implication | Кем имплементируется |
|---|--------------------------|--------------------------|----------------------|
| **S1** | Liquibase generic types: `BIGINT` (id, FK), `VARCHAR(N)` (короткие строки), `CLOB` (content), `DATETIME` (timestamps), `INT` (position) | Changeset `db/changelog/01-init-sessions-and-messages.xml` использует эти типы. **Исключение** для primary key — см. S2. | Phase A executor |
| **S2** | **❗ ПЕРЕСМОТРЕНО:** для SQLite primary key — **НЕ использовать `autoIncrement="true"`**. Использовать `<column name="id" type="INTEGER"><constraints primaryKey="true" nullable="false"/></column>` (без autoIncrement). SQLite автоматически делает это rowid alias. | Changeset PK column declaration без `autoIncrement="true"`. Гарантированно генерирует валидный SQL `INTEGER PRIMARY KEY NOT NULL`. См. E2.1 — Liquibase autoIncrement bug. | Phase A executor |
| **S3** | FK enforcement через `spring.datasource.hikari.connection-init-sql: PRAGMA foreign_keys=ON` | `application.yml` содержит эту строку под `spring.datasource.hikari` блоком. | Phase A executor |
| **S4** | Явно добавить `spring-boot-starter-jdbc` в pom.xml | pom.xml dependency block расширяется на 1 starter. | Phase A executor |
| **S5** | `JdbcClient` autoconfigured (Spring Boot 4) — внедряется через constructor `private final JdbcClient jdbcClient`. | Repositories конструктор-инжектят `JdbcClient`. Никаких `@Bean` для JdbcClient (только дефолтный). | Phase A executor |

## Findings

### E2.1 — 🚨 Critical interaction: Liquibase `autoIncrement="true"` × SQLite (rewrites Gather S2)

**Discovered in Extract (не в Gather):** Поиск verification вскрыл **известный bug Liquibase под SQLite**.

При `<column ... autoIncrement="true"><constraints primaryKey="true"/></column>` Liquibase генерирует **невалидный SQL**:
```sql
CREATE TABLE log (
  logid INTEGER CONSTRAINT logid PRIMARY KEY AUTOINCREMENT AUTOINCREMENT NOT NULL,
  ...
)
```
**`AUTOINCREMENT` появляется дважды** — SQLite парсер либо отвергает, либо ведёт себя непредсказуемо.

Это означает:
- Phase A TS не может полагаться на Liquibase generic `autoIncrement="true"` под SQLite.
- Необходим **workaround**.

**Comparison: workarounds:**

| Approach | Описание | Trade-off |
|----------|----------|-----------|
| **A. Drop `autoIncrement="true"` attribute** | Просто `<column name="id" type="INTEGER"><constraints primaryKey="true" nullable="false"/></column>`. SQLite автоматически делает column rowid alias → auto-increment работает without keyword. | ✅ Cleanest — нет workaround-комментариев в changeset. ✅ Совпадает с SQLite-recommended pattern (Gather G2.2). ⚠️ Не cross-database (но проект SQLite-only — не блокер). |
| B. `<sql dbms="sqlite">` raw block | Полный CREATE TABLE как raw SQL для SQLite, отдельный changeset для других DBMS. | Полный контроль, но teryает Liquibase generic-преимущества. Overkill для SQLite-only проекта. |
| C. `<modifySql dbms="sqlite">` post-processing | Post-replace generated SQL чтобы удалить дубликат `AUTOINCREMENT`. | Rely on string-replace, хрупко. Не recommended. |

**Recommendation: Approach A.** Изменяет Gather S2 рекомендацию. Phase A TS должен явно указать «**НЕ использовать `autoIncrement="true"` для primary key в SQLite-changeset**».

> Источники: [Liquibase forum — Sqlite3 Integer primary key with auto increment](https://forum.liquibase.org/t/sqlite3-integer-primary-key-with-auto-increment/1197), [Liquibase Issue #2362 — wrong CREATE TABLE for auto increment](https://github.com/liquibase/liquibase/issues/2362), [Liquibase forum — autoIncrement primaryKey int sqlite incorrect sql](https://forum.liquibase.org/t/autoincrement-for-primarykey-of-type-int-in-sqlite-generates-incorrect-sql-statements/1208).

### E2.2 — Interaction: PK type для FK совместимости

Поскольку `messages.session_id` — FK на `sessions.id` (rowid alias = `INTEGER`), оба должны быть compatible типов. Если `sessions.id` — `INTEGER` (rowid alias), то `messages.session_id` тоже должен быть `INTEGER` (или `BIGINT`, который под SQLite type affinity routes в `INTEGER`).

**Concrete schema:**

| Table | Column | Liquibase type | SQLite affinity | Notes |
|-------|--------|----------------|-----------------|-------|
| sessions | id | `INTEGER` (без autoIncrement) | `INTEGER` (rowid alias) | Primary key |
| sessions | topic | `VARCHAR(255)` | `TEXT` | NOT NULL |
| sessions | style | `VARCHAR(255)` | `TEXT` | NULL allowed |
| sessions | created_at | `DATETIME` | `TEXT` (ISO-8601) | NOT NULL, default `now()` |
| sessions | updated_at | `DATETIME` | `TEXT` | NOT NULL |
| messages | id | `INTEGER` (без autoIncrement) | `INTEGER` (rowid alias) | Primary key |
| messages | session_id | `BIGINT` | `INTEGER` | FK → sessions.id, NOT NULL |
| messages | role | `VARCHAR(16)` | `TEXT` | NOT NULL, app-level enum SYSTEM/USER/ASSISTANT |
| messages | content | `CLOB` | `TEXT` | NOT NULL |
| messages | position | `INT` | `INTEGER` | NOT NULL, ordering within session |
| messages | created_at | `DATETIME` | `TEXT` | NOT NULL |

Index recommendation: `(session_id, position)` для query history по сессии в порядке.

### E2.3 — Interaction: FK pragma × Liquibase changeset выполнение

**Subtle interaction:** Liquibase запускается на старте application через `LiquibaseAutoConfiguration`, использует **HikariCP-managed connection**. Если `connection-init-sql: PRAGMA foreign_keys=ON` корректно сконфигурирован — pragma применяется и к Liquibase-connection-у.

**Однако:** на момент **первого запуска** (когда таблицы ещё не существуют), pragma applied на пустой схеме — без эффекта. После Liquibase создаёт таблицы — pragma уже active для следующих SQL'ов в той же connection. Поведение корректно.

**Что важно:** в Liquibase changeset не нужно дублировать `PRAGMA foreign_keys=ON;` через `<sql>` — pragma per-connection, и Liquibase + Hikari уже её установит.

**Не обнаружено проблемы.** Compatible.

### E2.4 — Interaction: `spring-boot-starter-jdbc` × `spring-boot-starter-liquibase` × `spring-boot-starter-webmvc`

Все три starter'а в pom.xml — конфликтов нет:
- `webmvc` запускает Tomcat по умолчанию → отключён через `spring.main.web-application-type=none` (D-R5 iter1).
- `liquibase` авто-запускает changelog при старте.
- `jdbc` предоставляет `JdbcClient` autoconfigure.

**Subtle:** при `web-application-type=none` Spring Boot не поднимает Tomcat, но classpath всё равно содержит servlet API. Это не проблема — auto-config'и `web` просто не активируются.

**Не обнаружено проблемы.** Compatible.

### E2.5 — Surface: тестирование стратегия

**Извлекается из synthesis (не было в Gather):** для integration-теста на реальном SQLite (per CLAUDE.md):
- Использовать file-based SQLite БД в `target/test-data/test-mentor-${random}.db` (либо `:memory:`, но FK enforcement в `:memory:` может вести себя иначе — verify в Phase A или использовать file-based для безопасности).
- `@SpringBootTest` + `@TestPropertySource` overriding `spring.datasource.url`.
- Очистка: удалить test db файл в `@AfterAll`.

**Test names** (suggested):
- `SessionRepositoryIntegrationTest.shouldPersistSessionWithMessagesInOrder()`
- `MessageRepositoryIntegrationTest.shouldEnforceForeignKey()` — INSERT with non-existent session_id должен fail (доказывает что FK pragma работает).

### E2.6 — Surface: deliverables count для Phase A budget check

**Files (estimated):**
1. `pom.xml` — modified (+1 dep)
2. `application.yml` — created (datasource, liquibase, web-application-type, hikari init-sql)
3. `db/changelog/db.changelog-master.xml` — created
4. `db/changelog/01-init-sessions-and-messages.xml` — created
5. `kz.mentor.englishaimentor.session.Session` — created
6. `kz.mentor.englishaimentor.session.MessageRole` — created (enum)
7. `kz.mentor.englishaimentor.session.Message` — created
8. `kz.mentor.englishaimentor.session.SessionRepository` — created
9. `kz.mentor.englishaimentor.session.MessageRepository` — created
10. `SessionRepositoryIntegrationTest` — created (test)
11. `MessageRepositoryIntegrationTest` — created (test)

**Counts:**
- Total touched: 11
- New files: 10
- Modified: 1 (pom.xml)
- LOC estimate: domain ~50 + repos ~150 + changesets ~80 + application.yml ~25 + tests ~80 = **~385 LOC**

**Budget check (per `.tfw/project_config.yaml`, scope_budgets):**
- max_files_per_phase: 14 → ✅ 11 ≤ 14
- max_new_files: 8 → ⚠️ **10 > 8** (overflow на 2)
- max_loc: 1200 → ✅ 385 ≤ 1200
- max_modified_files: 12 → ✅ 1 ≤ 12

**Overflow analysis:** `max_new_files` нарушен на 2. Опции:
- (a) Объединить `Session` + `Message` + `MessageRole` в один `model.java` файл (Java 21 supports records + enum в одном file через top-level — но конвенция CLAUDE.md «по фичам, не по слоям» позволяет grouping. Однако `MessageRole` enum можно положить как nested в `Message` record — это уберёт 1 файл).
- (b) Объединить `db.changelog-master.xml` и `01-init-sessions-and-messages.xml` в один файл: master.xml с inline changeset (Liquibase позволяет). Уберёт 1 файл.
- (c) Document override в Phase A TS: «11 new files (включая test/changelog) — обоснованно, потому что domain split is structural».

**Recommendation:** (a) + (b) даёт 8 new files exactly = в budget без override. Phase A TS должен это учесть. **Альтернатива:** оставить 10 new files и явно override в TS preamble с justification.

## Checkpoint

| Found | Remaining |
|-------|-----------|
| 🚨 Liquibase + `autoIncrement="true"` × SQLite — known bug. **Меняет Gather S2 recommendation.** Workaround: drop attribute, использовать `INTEGER` + `<constraints primaryKey>` без autoIncrement. | — |
| Concrete schema для двух таблиц зафиксирована (E2.2). | — |
| FK pragma × Liquibase × Hikari × webmvc-disabled — нет конфликтов (E2.3, E2.4). | — |
| Тестовая стратегия: file-based SQLite, integration test через `@SpringBootTest`. | Verify в Phase A: поведение FK pragma в `:memory:` (если используется в test'е). |
| Phase A scope budget — `max_new_files=8` нарушен (10 new), решается grouping или override. | Phase A TS: либо grouping (recommended), либо override с обоснованием. |

**Sufficiency:**
- [x] External source used? — да: один targeted query вскрыл critical Liquibase + SQLite bug + Liquibase forum + GitHub issues.
- [x] Briefing gap closed? — да: 4 Gather рекомендации synthesizes + одна revised (S2 переписан).
- [x] Synthesis matrix построен (вместо Configuration Space, per comparison-matrix-mode)? — да.

Stage complete: YES
→ User decision: рекомендую closing Extract → Challenge (counter-evidence на пересмотренные рекомендации, особенно S2 workaround).
