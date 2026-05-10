# Challenge — Iteration 1

> **Mindset:** Критик. Конфигурации построены — теперь атакую. Каждый survivor нуждается в доказательстве, каждое исключение — в причине.
> **Test:** «Устоят ли мои Surviving Configurations, если другой researcher будет атаковать их?»
> Parent: [HL MENTOR-2](../../HL-MENTOR-2__llm_mentor_cli.md)
> Goal (HL §1): «Научиться вызывать LLM API и осмысленно управлять сессиями обсуждений».

## Consistency Check

### Incompatible pairs

| Dimension A | Alternative | Dimension B | Alternative | Why incompatible |
|-------------|-------------|-------------|-------------|------------------|
| **D1** | **Spring Data JDBC + `@MappedCollection`** | **(Stack/Project)** | **SQLite as target DB** | **🚨 Structural elimination.** Spring Data JDBC distribution не содержит SQLite-dialect (поддерживаются только HSQL/H2/Derby out-of-box). При отсутствии dialect-а приложение **не стартует**. Решения: (a) third-party dialect (maintenance-риск, низкий коммьюнити-stars); (b) implement own `JdbcDialect`. Оба варианта — overhead для учебного MVP без выигрыша. → Все строки с D1=B (C07, C08, C09, C10, C11, C12) **выбывают**. |
| **D2** | **Spring Shell 4.0.0** | **(User direction Q1)** | **«Явный цикл stdin»** | Shell прячет `while(readLine())` за component-scan + `@ShellMethod`. Прямой conflict с user-direction. → C03, C04, C09, C10, C15, C16 выбывают. |
| **D2** | **Picocli** | **(Use case)** | **Long-running interactive REPL** | Picocli оптимизирован под one-shot CLI tools, не под REPL. Чтобы сделать REPL на Picocli — потребуется hand-rolled while-loop с парсингом каждой строки через Picocli, что становится hybrid и теряет преимущества. Из Gather G8. → C05, C06, C11, C12, C17, C18 выбывают. |
| **D3** | **Provider-extended (Ollama-only поля)** | **(Principle 2 + user Q2 OpenAI cloud)** | provider-agnostic + cloud target | Уже отсечено в Extract. |

### Surviving Configurations

После применения incompatible pairs от 18 кандидатов остаётся **4**:

| Config | D1: Persistence | D2: CLI | D3: LLM Schema | Notes |
|--------|-----------------|---------|----------------|-------|
| **C01** | JPA + Hibernate community SQLite dialect | Vanilla `BufferedReader` | Strict OpenAI | JPA + max telemetry |
| **C02** | JPA + Hibernate community SQLite dialect | Vanilla `BufferedReader` | Common subset | JPA + minimal LLM |
| **C13** | Plain `JdbcClient` | Vanilla `BufferedReader` | Strict OpenAI | Max transparency на обоих слоях (Extract surprise) |
| **C14** | Plain `JdbcClient` | Vanilla `BufferedReader` | Common subset | Min boilerplate |

### Unexpected survivors

- **C13** уцелел и стал серьёзным контендером — никто не предлагал его в Briefing, но Principle 1 («обучение > удобство») + structural elimination Spring Data JDBC поднимают его на топ.
- **C01, C02** уцелели вопреки изначальному скептицизму к Hibernate community dialect (HL §9 Risk «Hibernate community SQLite dialect не работает на Spring Boot 4.0.6»). Внешняя проверка показала: dialect стабилен начиная с Hibernate 6+, Hibernate 7 (входит в Spring Boot 4 BOM) — поддерживается. Риск из HL §9 **снижается с Medium-High до Low-Medium**.

## Findings

### CH1 — Pairwise ranking финалистов

Критерии (взвешено по HL Principles):

| Critical aspect | Weight | C01 (JPA, Strict) | C02 (JPA, Common) | C13 (Jdbc, Strict) | C14 (Jdbc, Common) |
|-----------------|--------|-------------------|-------------------|---------------------|---------------------|
| Principle 1 «обучение > удобство» (LLM API явность) | High | + (Strict видно полностью) | − (Common прячет) | **++** | + |
| Principle 1 (persistence явность) | Medium | − (JPA скрывает) | − | **++** (SQL руками) | **++** |
| LOC overhead Phase A | High | low (annotations) | low | high (RowMapper/KeyHolder) | high |
| Risk: Hibernate community dialect | Medium | low-medium | low-medium | **0 (no dialect needed)** | **0** |
| Risk: ALTER TABLE limits SQLite в Liquibase | Low | low | low | low | low |
| Тестируемость (real SQLite per CLAUDE.md) | Medium | ok (`@DataJpaTest`) | ok | **better** (можно `@JdbcTest` или просто `JdbcClient` smoke) | better |
| Учебная ценность Phase B (LLM telemetry в DB) | Medium | + (логируем `usage`) | − | **++** | − |
| Соответствие Principle 2 (provider-agnostic) | Hard | ✓ | ✓ | ✓ | ✓ |
| Phase Roman scope budget (max_loc=1200, max_files=14) | Hard | ✓ | ✓ | ✓ (≤1200, ≤14) | ✓ |

**Score (Principles-weighted):**
- C01: 4 — JPA tax на учебности, плюс LLM-telemetry компенсирует частично.
- C02: 2 — слабее всего по Principle 1 на обоих слоях.
- **C13: 8** — выигрывает по обоим Principles на обоих слоях, но дороже в LOC.
- C14: 6 — выигрывает по Principle 1 в persistence, теряет в LLM.

### CH2 — Counter-evidence: «Может, JPA + Strict (C01) лучше из-за LOC бюджета?»

Расчёт LOC для Phase A (минимальный набор файлов для двух таблиц):
- C01/C02 (JPA): `Session` (entity, ~25 LOC), `Message` (entity, ~20 LOC), `SessionRepository extends JpaRepository<Session, Long>` (5 LOC), `MessageRepository` (5 LOC), Liquibase changeset (xml, ~30 строк), `application.yml` дополнения (8 строк) = ~93 LOC. Тест: `@DataJpaTest` + 1 метод (~30 LOC). Итого ≈120 LOC.
- C13/C14 (JdbcClient): `Session` (record/POJO, ~15 LOC), `Message` (record, ~15 LOC), `SessionRepository` (~80 LOC: insert с keyholder, find, list, delete), `MessageRepository` (~60 LOC: insert, findBySessionId), `RowMapper`'ы (~30 LOC), Liquibase changeset (~30 LOC), `application.yml` (~8 LOC) = ~238 LOC. Тест с `JdbcClient` или `@JdbcTest` (~40 LOC). Итого ≈278 LOC.

**Trade-off:** JdbcClient ≈+150 LOC в Phase A. **Бюджет фазы — 1200 LOC**, остаётся ~920 для Phase B+C — более чем достаточно. LOC не блокер.

### CH3 — Counter-evidence: «Strict OpenAI добавляет много DTO-boilerplate в Phase B?»

Расчёт LOC для Phase B (LLM client):
- D3=Common: `ChatCompletionRequest` (~12 LOC), `ChatCompletionResponse` (~15 LOC: только `choices`+`message.content`), `ChatMessage` (~8 LOC), `OpenAiChatClient` (~40 LOC) ≈ 75 LOC.
- D3=Strict: `ChatCompletionRequest` (~25 LOC: + `temperature`/`top_p`/`max_tokens`), `ChatCompletionResponse` (~35 LOC: + `usage`/`finish_reason`/`id`/`created`), `ChatUsage` DTO (~15 LOC), `OpenAiChatClient` (~45 LOC) ≈ 120 LOC.

**Дельта Strict vs Common: +45 LOC.** В пределах budget Phase B (~1200 LOC, реальное usage ≈250). **Не блокер.**

### CH4 — Stress test: «Что ломает C13 в production-like прогоне?»

Гипотетические сценарии:
1. **SQLite WAL mode при concurrent writes** — JdbcClient не управляет транзакциями автоматически, нужно `@Transactional` на сервисном слое. **Mitigation:** добавить `@EnableTransactionManagement` (auto-config от Spring Boot 4 — должен быть включён). Документировать в Phase A TS как чек-лист.
2. **Auto-generated id для SQLite** — `SELECT last_insert_rowid()` или `ResultSet.getGeneratedKeys()`. SQLite + xerial driver поддерживает оба. Стандартный `KeyHolder`/`SimpleKeyHolder` Spring работает корректно. Нет блокеров.
3. **Дата/время:** SQLite не имеет native TIMESTAMP — хранится как ISO-8601 строка или unix epoch INTEGER. Liquibase `TIMESTAMP` маппится в TEXT. Spring `JdbcClient` + `RowMapper` должен парсить через `LocalDateTime.parse(rs.getString(...))`. Trivial, фиксируется в `RowMapper`.
4. **Большие тексты в `messages.content`** — SQLite TEXT не имеет ограничения. Нет блокера.

**Вердикт:** C13 устойчив к stress-test. Все edge cases — стандартные.

### CH5 — Counter-evidence: «Может, Researcher переоценивает Principle 1?»

Sanity check: в HL §1 Vision сказано «Учебный результат: на одной кодовой базе видно, как (1) собирать запрос к Chat Completions API, (2) поддерживать многоповоротный контекст, (3) изолировать сессии друг от друга». Все три пункта — про **наблюдаемость учебного процесса**. Если код прячет работу (JPA скрывает SQL, Common subset скрывает усеновое поле API) — VISION страдает. Принцип 1 не переоценён, он buy-in от пользователя через формулировку задачи.

### CH6 — Финальный rank

1. **🥇 C13 (JdbcClient + Vanilla + Strict OpenAI)** — побеждает по Principle 1 на обоих слоях. +150 LOC vs JPA-варианты — в budget. Снимает риск community-dialect (HL §9). **Главный кандидат.**
2. **🥈 C14 (JdbcClient + Vanilla + Common subset)** — компромисс если хочется минимальный код в Phase B. Теряет учебную ценность LLM-telemetry, но всё ещё преобладает над JPA-вариантами по persistence transparency.
3. **🥉 C01 (JPA + Vanilla + Strict OpenAI)** — компромисс если хочется минимальный код в Phase A и максимум LLM-telemetry. Принимает community-dialect risk (Low-Medium per CH).
4. C02 (JPA + Vanilla + Common subset) — слабее всего по Principle 1, но самый минималистичный. Не рекомендуется кроме случая «time pressure».

### CH7 — Что если пользователь хочет компромисс?

Возможные mid-points (не входят в Configuration Space, но могут возникнуть как «можно ли смешать»):
- **Hybrid: JdbcClient + Strict только в `OpenAiChatClient`-логировании, но Common-DTO в request** — допустимо. Не нарушает structure, фактически = C14 + дополнительное логирование raw response.
- **Hybrid: JPA для persistence, JdbcClient для query сессии в `:list`** — anti-pattern (две разные технологии для одной таблицы). Не рекомендуется.

## Checkpoint

| Found | Remaining |
|-------|-----------|
| **Spring Data JDBC structurally элиминирован** для SQLite-проекта (нет встроенного dialect). Снимает D1=B полностью. Это критичный pivot research'а. | — |
| Surviving Configurations: 4 (C01, C02, **C13**, **C14**). | — |
| C13 — топ по Principles 1+2 при допустимом LOC overhead в Phase A. | Финальное решение (C13 vs C14 vs C01) — за пользователем в Plan Step 6c после Synthesis. |
| Hibernate community dialect risk снижается с Medium-High до Low-Medium благодаря verified Hibernate 6+ support. | — |
| Phase A scope для C13: ≈278 LOC + тесты ≈40 = в budget (max 1200). Files ≈ 8-10 (max 14). | Phase B C13 (Strict): ≈120 LOC + тесты — в budget. |

**Sufficiency:**
- [x] External source used? — да: 1 ключевая внешняя проверка ([Spring Data Relational getting started](https://docs.spring.io/spring-data/relational/reference/jdbc/getting-started.html) + повторное использование Gather sources). Эта проверка дала самый важный finding research.
- [x] Briefing gap closed? — да: H1 разрешена (DataJDBC выбывает; реальный выбор JPA vs JdbcClient), H2 разрешена (common vs strict — по учебной ценности), H3 разрешена (Vanilla — единственный survivor).
- [x] Pairwise incompatibility checked? Surviving configurations listed? — да, 3 incompatible pairs зафиксированы, 4 surviving listed.

Stage complete: YES
→ User decision: предлагаю closing Challenge → переход к Synthesis (RES.md). В RES будут HL Update Recommendations, Findings Map (priority matrix финалистов), Iteration Status block.
