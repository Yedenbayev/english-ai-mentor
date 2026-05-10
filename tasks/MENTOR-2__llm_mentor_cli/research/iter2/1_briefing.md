# Briefing — Iteration 2

> **Mindset:** Strategist. Iter1 закрыл архитектуру. Iter2 — узкая верификация production-деталей перед Phase A TS, чтобы избежать REVISE-цикла.
> **Test:** «Могу ли я объяснить, какой production-вопрос закрывает iter2 и что изменится в Phase A TS при разных исходах?»
> Parent: [HL MENTOR-2](../../HL-MENTOR-2__llm_mentor_cli.md)
> Predecessor: [RES iter1](../iter1/RES.md)
> Goal (HL §1): «Научиться вызывать LLM API и осмысленно управлять сессиями обсуждений».

## Predecessor Context (from iter1)

**Decisions to build on (RES iter1):**
- **D-R1**: D1 = Plain `JdbcClient` (primary, C13/C14). Spring Data JDBC eliminated for SQLite.
- **D-R2**: D2 = Vanilla `ApplicationRunner + BufferedReader`.
- **D-R3**: D3 = Strict OpenAI DTO (primary, C13).
- **D-R4**: Top configuration = C13 (JdbcClient + Vanilla + Strict).
- **D-R5**: `spring.main.web-application-type=none` — канонический pattern.

**Open Threads carried over:**
1. SQLite-specific Liquibase changeset DDL — типы данных (`INTEGER`/`TEXT`/`TIMESTAMP`-as-TEXT), FK pragma `foreign_keys=ON`, `INTEGER PRIMARY KEY` vs `AUTOINCREMENT`.
2. Транзитивность `spring-jdbc` через `spring-boot-starter-liquibase` в Spring Boot 4.0.6 — нужно ли явно добавлять `spring-boot-starter-jdbc`.
3. _(Низкий приоритет, исключён по user-direction в Plan iteration gate)_ System-prompt template best practices — НЕ входит в iter2.

**No new hypotheses** in this iteration — закрываем Open Threads из iter1, не открываем новые.

## Research Plan

**Gather (comparison matrix mode — fewer than 3 dimensions):**
Iter2 рассматривает 2 узких вопроса, поэтому Configuration Space не имеет смысла. Используем **comparison matrix** для каждого Open Thread:

- **Thread #1 (SQLite Liquibase DDL):**
  - Подтвердить безопасные/портабельные типы для Liquibase changeset под SQLite: какой `<column type="...">` корректно мапится в SQLite storage class.
  - Зафиксировать выбор: `INTEGER PRIMARY KEY` (rowid alias) vs `INTEGER PRIMARY KEY AUTOINCREMENT` (требует `sqlite_sequence` table) — для нашей schema (sessions.id, messages.id).
  - SQLite FK enforcement: `PRAGMA foreign_keys = ON` нужен per-connection (по умолчанию SQLite его не включает). Проверить — где устанавливать в Spring Boot контексте: HikariCP `connectionInitSql`, JDBC URL parameter, или иное.
  - TIMESTAMP-эквивалент: SQLite не имеет native, мапится в TEXT (ISO-8601) или INTEGER (epoch). Что Liquibase автоматически выбирает.

- **Thread #2 (`spring-jdbc` transitivity):**
  - Проверить транзитивные зависимости `spring-boot-starter-liquibase` 4.0.6 — попадает ли `spring-jdbc` (нужный для `JdbcClient`) автоматически.
  - Если **да** — `spring-boot-starter-jdbc` не нужен, минус один pom-edit.
  - Если **нет** — Phase A TS должна добавить `spring-boot-starter-jdbc` явно.
  - Также: где в Spring Boot 4.0 BOM зафиксировано auto-config для `JdbcClient` (через `JdbcClientAutoConfiguration` либо `JdbcTemplateAutoConfiguration`).

**Extract (production-detail synthesis):**
- Свести findings в comparison matrix: для каждого вопроса — рекомендация + обоснование + Phase A TS implications.
- Если есть multiple acceptable answers — отметить best default + acceptable alternatives.

**Challenge (counter-evidence):**
- Stress-test финальные рекомендации: что может пойти не так в Phase A?
- Особое внимание: SQLite-specific gotchas (типы данных, FK, AUTOINCREMENT side-effects).

## Hypotheses (from HL §10)

| # | Hypothesis | HL Status |
|---|-----------|-----------|
| _(none — iter2 closes Open Threads from iter1, не открывает новых гипотез)_ | | |

## Scope Intent

**In scope:**
- Liquibase XML changeset для двух таблиц (sessions + messages) с FK — **минимально валидный** под SQLite на Spring Boot 4.0.6.
- Поведение Liquibase mapping для `TIMESTAMP`/`DATETIME`/`BIGINT`/`VARCHAR(n)` под SQLite.
- `foreign_keys` pragma — где и как устанавливать в Spring Boot autoconfig'е.
- `spring-jdbc` транзитивность через `spring-boot-starter-liquibase` BOM 4.0.6.
- Координаты `spring-boot-starter-jdbc` (если нужен) — version managed by BOM.

**Out of scope:**
- Spring Data JDBC (eliminated в iter1).
- JPA fallback configuration (нерелевантно для primary path).
- System-prompt template best practices (Open Thread #3, исключён user-direction).
- Performance tuning SQLite (WAL mode, cache_size — Phase A TS может рекомендовать дефолт).
- Migration / rollback strategies (single-changeset для MVP).
- Multi-database compatibility (SQLite-only для MVP).

## Guiding Questions

_(none — scope и направление iter2 полностью зафиксированы предшественником и user-direction в Plan iteration gate; нет новых неопределённостей, требующих user input)_

## User Direction

_(prerecorded in iterations.yaml + iter1 RES; iter2 не вводит новых вопросов)_

---
Stage complete: YES _(no guiding questions to wait on)_
