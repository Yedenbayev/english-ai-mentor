# Gather — Iteration 2

> **Mindset:** Explorer (для верификации тоже актуально). Картируем production-territory: каждое поведение — потенциальная неожиданность.
> **Test:** «Могу ли я перечислить все варианты для каждого Open Thread без подглядывания?»
> Parent: [HL MENTOR-2](../../HL-MENTOR-2__llm_mentor_cli.md)
> Predecessor: [RES iter1](../iter1/RES.md)
> Goal (HL §1): «Научиться вызывать LLM API и осмысленно управлять сессиями обсуждений».

## Comparison Matrix Mode

> Per template: «If fewer than 3 independent dimensions exist, skip Dimensions table and use comparison matrix in Gather instead — Extract and Challenge adapt accordingly.»

Iter2 закрывает **2 узких вопроса** — Configuration Space не имеет смысла. Для каждого Open Thread → comparison matrix (variants × criteria).

## Findings

### G2.1 — Liquibase data types under SQLite (Open Thread #1, sub-question A)

**Liquibase generic data type system:**
- Параметр `convertDataTypes` (default = `true`) включает автоматическое преобразование generic-типов (`timestamp`, `bigint`, `int`, `clob`, `varchar`, etc.) в database-specific.
- Полный список generic-типов: `bigint`, `blob`, `boolean`, `char`, `clob`, `currency`, `datetime`, `date`, `decimal`, `double`, `float`, `int`, `mediumint`, `nchar`, `nvarchar`, `number`, `smallint`, `time`, `timestamp`, `tinyint`, `uuid`, `varchar`.
- SQLite storage classes (5): `NULL`, `INTEGER`, `REAL`, `TEXT`, `BLOB`. **Нет native `DATE`/`DATETIME`/`TIMESTAMP`** — type-affinity routes их в `TEXT` (ISO-8601) или `INTEGER` (epoch).
- SQLite использует «type affinity» — column declared с любым type-name получает аффинность по правилам name-pattern matching.

**Comparison: какие Liquibase types использовать для нашей schema:**

| Поле | Семантика | Liquibase generic | SQLite affinity (через convertDataTypes) | Рекомендация |
|------|-----------|-------------------|------------------------------------------|--------------|
| `id` (sessions, messages) | Auto-increment surrogate | `BIGINT` + `autoIncrement="true"` | `INTEGER` (rowid alias) | `BIGINT autoIncrement="true"` — Liquibase default; verify generated SQL в Phase A |
| `topic`, `style` (sessions) | Короткая строка | `VARCHAR(255)` | `TEXT` (нет ограничения) | `VARCHAR(255)` — портабельно, сохраняет интент |
| `role` (messages) | Enum-like (`SYSTEM`/`USER`/`ASSISTANT`) | `VARCHAR(16)` | `TEXT` | `VARCHAR(16)` |
| `content` (messages) | Длинный текст | `CLOB` или `TEXT` | `TEXT` | **`CLOB`** — Liquibase явно мапит «no length limit», под SQLite = TEXT |
| `created_at` (sessions, messages) | Timestamp | `DATETIME` | `TEXT` (ISO-8601) | `DATETIME` — Liquibase сериализует как ISO-8601 string |
| `updated_at` (sessions) | Timestamp | `DATETIME` | `TEXT` | `DATETIME` |
| `session_id` FK (messages) | Reference | `BIGINT` | `INTEGER` | `BIGINT` |
| `position` (messages, для ordering) | Целое для порядка | `INT` | `INTEGER` | `INT` |

> Источники: [Liquibase data-type-handling docs](https://docs.liquibase.com/concepts/data-type-handling.html), [Baeldung — List All Liquibase SQL Types](https://www.baeldung.com/java-liquibase-list-sql-types), [dba-presents Liquibase data types mapping](https://dba-presents.com/liquibase/216-liquibase-3-6-x-data-types-mapping-table).

### G2.2 — `INTEGER PRIMARY KEY` vs `AUTOINCREMENT` (Open Thread #1, sub-question B)

**Critical finding (SQLite docs):**
- **Default behavior без `AUTOINCREMENT`:** `INTEGER PRIMARY KEY` = alias для `rowid`. SQLite автоматически присваивает `MAX(rowid) + 1` при INSERT — то есть **auto-increment работает БЕЗ ключевого слова `AUTOINCREMENT`**.
- **`AUTOINCREMENT` keyword:** меняет алгоритм — гарантирует **никогда не переиспользовать удалённые rowid**. Ценой: создаётся `sqlite_sequence` system table, обновляется на каждом INSERT, +CPU/disk overhead.
- **SQLite team explicitly recommends:** «AUTOINCREMENT keyword imposes extra CPU, memory, disk space, and disk I/O overhead and **should be avoided if not strictly needed**. It is usually not needed.»

**Comparison:**

| Variant | Behavior | Performance | Когда нужно |
|---------|----------|-------------|-------------|
| `INTEGER PRIMARY KEY` (без AUTOINCREMENT) | rowid alias, auto-increment by max+1, **переиспользует** удалённые rowids | Нет overhead | **Default choice** — для подавляющего большинства случаев |
| `INTEGER PRIMARY KEY AUTOINCREMENT` | Создаёт `sqlite_sequence`, **никогда не переиспользует** rowids | Extra CPU/disk на каждый INSERT | Только когда внешние референсы на удалённые ID не должны коллидировать (например, audit-log с external pointer) |

**Применимо к нашему проекту:** нет внешних референсов на ID (это in-process MVP). **Recommendation: `INTEGER PRIMARY KEY` без AUTOINCREMENT** — но это decision о generated SQL, а Liquibase changeset пишется на generic-уровне.

**Liquibase ↔ SQLite mapping для `<column autoIncrement="true">`:**
- Liquibase generic `autoIncrement="true"` под SQLite — generated SQL **скорее всего** будет `INTEGER PRIMARY KEY` (rowid alias), потому что:
  1. SQLite не имеет MySQL-style `AUTO_INCREMENT` keyword.
  2. SQLite `AUTOINCREMENT` keyword — отдельная редко-нужная фича, и Liquibase обычно генерирует базовый rowid-alias паттерн.
- **Однако:** не все источники подтверждают это однозначно. Нужно **verify в Phase A через smoke-test** (запуск Liquibase + проверка `sqlite_master` или `.schema`).
- **Mitigation если Liquibase генерирует `AUTOINCREMENT` нежелательно:** использовать `<sql>` raw block в changeset, либо `<modifySql dbms="sqlite">` для override. Нет блокера.

> Источники: [SQLite Autoincrement docs](https://sqlite.org/autoinc.html), [SQLite Tutorial — Understanding Autoincrement](https://www.sqlitetutorial.net/sqlite-autoincrement/), [Database Guide — How Autoincrement Works in SQLite](https://database.guide/how-autoincrement-works-in-sqlite/).

### G2.3 — `PRAGMA foreign_keys=ON` enforcement (Open Thread #1, sub-question C)

**Critical finding:** SQLite по умолчанию **НЕ enforces FK constraints**. Pragma — per-connection (не per-database).

**Comparison: где включать FK enforcement в Spring Boot:**

| Variant | Configuration | Pros | Cons |
|---------|---------------|------|------|
| **A. HikariCP `connectionInitSql`** | `spring.datasource.hikari.connection-init-sql: PRAGMA foreign_keys=ON` в `application.yml` | ✓ Идиоматичный Spring Boot путь. ✓ Применяется к каждой новой connection в pool. ✓ Конфиг declarative, видим в одном месте. ✓ Тестируемо. | Только для Hikari (но Hikari — default в Spring Boot 4). |
| B. JDBC URL parameter | `jdbc:sqlite:./data/mentor.db?foreign_keys=on` (xerial-jdbc supports) | Минимально, fallback option. | Менее видимо в конфиге, требует verify support в xerial. |
| C. Programmatic `SQLiteConfig` bean | `@Bean DataSource` + `SQLiteConfig.enforceForeignKeys(true)` | Полный контроль, can set multiple pragmas. | Требует replace default DataSource auto-config — больше кода и blast radius. |
| D. SQL в Liquibase changeset (`PRAGMA foreign_keys=ON;`) | Раз при init | Запускается one-shot. | **Не работает per-connection** — pragma слетит для других connection'ов в pool. ❌ Anti-pattern. |

**Recommendation: variant A (`connectionInitSql`).** Многие источники прямо рекомендуют этот путь.

> Источники: [Baeldung — Spring Boot With SQLite](https://www.baeldung.com/spring-boot-sqlite), [copyprogramming — Spring SQLite Foreign Keys](https://copyprogramming.com/howto/sqlite-and-foreign-key-support), [HikariCP zetcode tutorial](https://zetcode.com/articles/hikaricp/), [SQLite Forum — enabling foreign key support](https://sqlite.org/forum/info/fd0b2d53bafc73f888069b3a0a3b15f35982c7e3fa910983b47db3e39ccabe18).

### G2.4 — `spring-jdbc` transitivity through `spring-boot-starter-liquibase` (Open Thread #2)

**Source ambiguity:**
Web search не дал однозначного ответа на «`spring-boot-starter-liquibase` 4.0.6 транзитивно тянет `spring-jdbc` или нет».
- Один источник упомянул «classic starters в Spring Boot 4 exclude all transitive dependencies».
- Другой источник перечислил «spring-jdbc, spring-tx и другие Spring Boot components» как часть liquibase deps.
- Maven Central страница `spring-boot-starter-liquibase 4.0.0-M1` существует, но full dependency tree без `mvn dependency:tree` не получить через web.

**Косвенное доказательство:** `spring-boot-starter-liquibase` нужен `DataSource` для миграций → требует transitive `spring-jdbc` (для `DataSource` инфраструктуры). Если Spring Boot 4 действительно «excludes all transitive deps», это сломало бы liquibase. → значит transitive `spring-jdbc` **есть**.

**Critical finding (`JdbcClient`):**
- В Spring Boot 4 **`JdbcClient` autoconfigured** через `JdbcClientAutoConfiguration` (пакет `org.springframework.boot.jdbc.autoconfigure`).
- Trigger condition: `spring-jdbc` + JDBC driver в classpath + `DataSource` bean.
- Документация: «If you are using Spring Boot, add `spring-boot-starter-jdbc` or `spring-boot-starter-data-jdbc` in the project dependencies and the JdbcClient bean is autoconfigured».

**Comparison: добавлять `spring-boot-starter-jdbc` явно или нет:**

| Variant | Pros | Cons |
|---------|------|------|
| **A. Добавить `spring-boot-starter-jdbc` явно** | ✓ Нулевая неоднозначность — гарантия `JdbcClient` auto-config. ✓ Документирует intent в pom.xml. ✓ Cost = 1 строка. ✓ Maven dedup'ает duplicate transitive — нет negative effect. | — |
| B. Полагаться на транзитив через `spring-boot-starter-liquibase` | На +1 строку меньше. | Скрытый contract: если в будущем `spring-boot-starter-liquibase` поменяет dependencies — `JdbcClient` исчезнет без явного сигнала. Хрупкость. |

**Recommendation: variant A — добавить `spring-boot-starter-jdbc` явно.** Decision-rule: «в случае неоднозначности с транзитивностью — явный starter».

> Источники: [Spring Boot 4.0.2 jdbc autoconfigure API docs](https://docs.spring.io/spring-boot/api/java/org/springframework/boot/jdbc/autoconfigure/package-summary.html), [Spring Boot 4 JdbcClient Medium guide](https://medium.com/@harshal14ahire/spring-boot-4-simplify-data-access-with-the-fluent-jdbcclient-793565817762), [danvega — JdbcClient first look](https://www.danvega.dev/blog/spring-jdbc-client), [spring-projects/spring-boot issue #43987](https://github.com/spring-projects/spring-boot/issues/43987), [Maven Repository: spring-boot-starter-liquibase 4.0.0-M1](https://mvnrepository.com/artifact/org.springframework.boot/spring-boot-starter-liquibase/4.0.0-M1).

### G2.5 — Bonus: SQLite-specific gotchas (drift из Open Threads, релевантно для Phase A TS)

Найдено косвенно при поиске:
- **WAL mode** для concurrent reads/writes: `PRAGMA journal_mode=WAL` — рекомендуется для multi-connection scenarios. Для CLI MVP с одной connection — не критично, дефолт `delete` mode подходит. **Out of scope для iter2** (HL §10 acknowledged limitation).
- **`PRAGMA synchronous=NORMAL` или `FULL`** — поведение fsync. Для MVP оставляем default (`FULL`).
- **`ALTER TABLE` в SQLite (3.35+)** поддерживает `DROP COLUMN` — единственный реальный constraint для будущих changeset'ов. Для первого changeset нерелевантно.

Эти findings документируются как fact candidates, но **не меняют рекомендации iter2**.

## Checkpoint

| Found | Remaining |
|-------|-----------|
| Liquibase `convertDataTypes=true` (default) — generic types корректно мапятся под SQLite. Безопасный набор: `BIGINT`, `VARCHAR(N)`, `CLOB`, `DATETIME`, `INT`. | — |
| `INTEGER PRIMARY KEY` без `AUTOINCREMENT` — recommended SQLite-default. AUTOINCREMENT — overhead без выгоды для нашего use-case. | Verify в Phase A: что Liquibase generic `autoIncrement="true"` генерирует под SQLite (rowid alias или AUTOINCREMENT). Smoke-test обязателен. |
| `PRAGMA foreign_keys=ON` через `spring.datasource.hikari.connection-init-sql` — recommended path. | — |
| `spring-boot-starter-jdbc` **явно** в pom.xml — recommended (decision rule «явный starter при неоднозначности»). | — |
| `JdbcClient` auto-configured в Spring Boot 4 при наличии starter-jdbc + driver. | — |
| Bonus: SQLite WAL mode, synchronous, ALTER TABLE constraints — задокументированы как fact candidates, не меняют iter2 рекомендации. | — |

**Sufficiency:**
- [x] External source used? — да: Liquibase docs, SQLite docs, Baeldung, copyprogramming, HikariCP, Spring Boot API docs, Maven Central, Spring guides — широкая верификация.
- [x] Briefing gap closed? — да: оба Open Thread получили однозначные рекомендации (с явно отмеченным remaining smoke-test для Phase A).
- [x] Comparison matrix used (за неимением 3+ dimensions)? — да, 4 матрицы (data types, primary key, FK enforcement, starter-jdbc inclusion).

Stage complete: YES
→ User decision: рекомендую closing Gather → переход к Extract (synthesis в Phase A TS implications). Если хочешь дополнить (например, WAL mode, perf-tuning) — скажи.
