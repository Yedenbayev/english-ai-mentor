# RES — MENTOR-2: LLM Mentor CLI MVP (iter1)

> **Date**: 2026-05-10
> **Author**: Researcher (AI)
> **Status**: 🔬 RES — In progress
> **Parent HL**: [HL MENTOR-2](../../HL-MENTOR-2__llm_mentor_cli.md)
> **Mode**: Pipeline / focused (`tfw.research.modes.focused`)

---

## Research Context

Greenfield Spring Boot 4.0.6 / Java 21 проект (только bootstrap-класс). HL §10 поднял три открытые гипотезы, которые могут переписать архитектуру MVP, если выбраны вслепую: persistence-стек для SQLite, схему OpenAI-compatible Chat Completions API и фреймворк interactive CLI. Цель iter1 — построить Configuration Space по трём независимым dimensions и сузить до набора Surviving Configurations с явным ranking, чтобы Phase A могла стартовать без архитектурных переделок.

## Briefing

Reference: [`1_briefing.md`](1_briefing.md). Ключевые user-direction (Q&A в briefing):
- **Q1 → Vanilla:** «явный цикл stdin» — Spring Shell прячет цикл, что противоречит pedagogical clarity.
- **Q2 → OpenAI cloud:** эталонная схема для DTO; Ollama/LM Studio — sanity-check совместимости.
- **Q3 → Fail-fast при старте:** `LlmProperties` валидируется через `@NotBlank`, приложение не стартует без `OPENAI_API_KEY`.

Scope intent (in/out) — в briefing.

## Decisions

| # | Decision | Rationale |
|---|----------|-----------|
| **D-R1** | **D1 (Persistence): рекомендован Plain `JdbcClient`** (top: C13 + C14). Spring Data JDBC структурно несовместим со SQLite (нет встроенного dialect). JPA + `hibernate-community-dialects` — приемлемый fallback, но скрывает SQL → проигрывает по Principle 1. | External source: [Spring Data Relational getting started](https://docs.spring.io/spring-data/relational/reference/jdbc/getting-started.html) — distribution не содержит SQLite dialect, app не стартует. Challenge §CH1, §CH2. |
| **D-R2** | **D2 (CLI): Vanilla `ApplicationRunner` + `BufferedReader`**. Spring Shell отбракован user-direction Q1; Picocli — architectural mismatch для long-running REPL. | Briefing Q1 + Gather G6/G7/G8. Challenge incompatible pair (D2=Shell vs Q1, D2=Picocli vs use-case). |
| **D-R3** | **D3 (LLM Schema): Strict OpenAI** рекомендован (топ: C13). Common subset (C14) приемлем как mid-point если Phase B хочет минимальный код. Provider-extended отбракован Principle 2. | Extract §E3, §E4. Challenge §CH3 — +45 LOC vs Common — в budget. |
| **D-R4** | **Top-recommended configuration: C13 = JdbcClient + Vanilla + Strict OpenAI.** Альтернатива C14 (Common subset) — для time-pressure. | Challenge §CH1 (Score 8 vs 6/4/2). |
| **D-R5** | **`spring.main.web-application-type=none` — канонический pattern.** WebMvc стартер из pom.xml не удаляется (изменение pom.xml — отдельная фаза). | Verified: 4 источника. Extract §E7. |
| **D-R6** | **HL §9 Risk «Hibernate community SQLite dialect не работает» — снижается с Medium/High до Low/Medium.** Применимо только если пользователь выберет fallback C01/C02 (JPA-стек). | Challenge — Hibernate 6+ supports SQLite community dialect, Hibernate 7 (в Spring Boot 4 BOM) — продолжает поддержку. |

## Open Questions

| # | Question | Status | Answer |
|---|----------|--------|--------|
| Q-R1 | Какую финальную конфигурацию выбрать: C13 (recommended) / C14 / C01 / C02? | open | Coordinator решает после approval Synthesis |
| Q-R2 | `spring-boot-starter-jdbc` транзитивно тащится через `spring-boot-starter-liquibase`, или нужно добавлять явно? | open | Verified в Phase A TS — не блокирует архитектурный выбор |
| Q-R3 | Liquibase XML changeset формат для SQLite: какие типы (`INTEGER`, `TEXT`, `TIMESTAMP`) безопасны и портабельны? | open | Минор — Phase A TS уточняет |

## Hypotheses (from HL §10)

| # | Hypothesis | HL Status | RES Status | Evidence |
|---|-----------|-----------|------------|----------|
| H1 | Spring Data JPA + Hibernate community SQLite dialect — самый поддерживаемый ORM-стек для SQLite на Spring Boot 4.0.6; Spring Data JDBC проще, но имеет ограничения по mapping коллекций | open | 🔁 **reframed** | Hypothesis частично верна (JPA stack действительно поддерживается), но альтернатива в формулировке (Spring Data JDBC) оказалась **structurally невозможна** для SQLite — нет dialect. Реальный выбор: JPA vs Plain JdbcClient. Победитель по Principles — **JdbcClient**. |
| H2 | Минимальная схема Chat Completions API (`model`, `messages[{role,content}]` → `choices[0].message.content`) работает идентично у OpenAI cloud, Ollama и LM Studio | open | ✅ **confirmed** | Подтверждено OpenAI docs + Ollama OpenAI-compat docs + Ollama blog. Common subset работает везде. Strict OpenAI superset не ломает provider-agnostic, потому что `usage`/`finish_reason`/`temperature` поддерживаются Ollama-compat. |
| H3 | Vanilla `ApplicationRunner + Scanner + BufferedReader` достаточно для MVP CLI; Spring Shell даёт history/autocompletion ценой большой dependency и сложности тестирования | open | ✅ **confirmed** | Подтверждено user-direction Q1 + Gather G7. Spring Shell 4.0.0 GA доступен и совместим (G6) — но trade-off (hidden dispatcher, framework lifecycle, тесты через `Shell` bean) перевешивает выгоды для MVP. |

## HL Update Recommendations

| # | What to update | Source |
|---|---------------|--------|
| U1 | §4 Phase A «Key decisions D-A1»: рекомендовать **Plain `JdbcClient`** как primary; добавить fallback ranking C14 → C01 → C02 | D-R1, D-R4 |
| U2 | §4 Phase A Deliverables: уточнить, что добавляется `spring-boot-starter-jdbc` (не `data-jpa` и не `data-jdbc`); удалить упоминание JPA/`hibernate-community-dialects` (если только Coordinator выберет C01/C02 fallback) | D-R1 |
| U3 | §4 Phase B «Key decisions D-B1»: явно рекомендовать **Strict OpenAI DTO** (`temperature`, `top_p`, `max_tokens` — optional полях запроса; `usage`, `finish_reason`, `id`, `created` — в response) | D-R3 |
| U4 | §4 Phase C «Key decisions D-C1»: финализировать как **Vanilla `ApplicationRunner + BufferedReader`** (без research-открытости) | D-R2 |
| U5 | §8 Dependencies: заменить «ORM-стартер (JPA / Data JDBC / JDBC)» → «`spring-boot-starter-jdbc` (или транзитив через liquibase-starter — verify в Phase A TS)» | D-R1 |
| U6 | §9 Risks: понизить «Hibernate community SQLite dialect не работает на Spring Boot 4.0.6» до Low/Medium ИЛИ удалить (не релевантно для C13/C14 — JdbcClient не использует dialect). Если C01/C02 выбран — оставить с пониженным severity | D-R6 |
| U7 | §9 Risks: удалить или понизить «Spring Shell перетаскивает много dependencies» (D2 решён в пользу Vanilla) | D-R2 |
| U8 | §9 Risks: добавить новый «**Spring Data JDBC структурно несовместим со SQLite — eliminated в research**» как resolved-incompatibility (для трейс-целостности) | D-R1 |
| U9 | §10 RESEARCH Case: обновить статусы H1=reframed, H2=confirmed, H3=confirmed; добавить outcome-summary | hypotheses table |
| U10 | §11 Strategic Insights: добавить S8 «D2 эффективно бинарный (Vanilla vs Shell), Picocli — формальная триангуляция»; S9 «Spring Data JDBC eliminated for SQLite — research-only finding, никто из авторов briefing'а это не предполагал» | Extract §E1, Challenge incompatible pair |

## Fact Candidates

| # | Category | Candidate | Source | Confidence |
|---|----------|-----------|--------|------------|
| FC1 | stakeholder | Для MENTOR-2 пользователь выбрал CLI вместо HTTP API при наличии `spring-boot-starter-webmvc` в pom.xml | User, Briefing Q (HL planning session) | ★★★ |
| FC2 | environment | Target LLM провайдер для ручной проверки Phase C — OpenAI cloud (`api.openai.com`); Ollama/LM Studio — secondary | User, Briefing Q2 (iter1) | ★★★ |
| FC3 | convention | Поведение при отсутствии `OPENAI_API_KEY` — fail-fast при старте (валидация в `LlmProperties`) | User, Briefing Q3 (iter1) | ★★★ |
| FC4 | philosophy | Проект сознательно избегает high-level фреймворков (Spring AI / LangChain4j) даже там, где они «бесплатно» дают функциональность — учебная цель сидит в явности вызова LLM API | HL §7 Principle 1 + DoF 7 | ★★★ |
| FC5 | convention | `spring-boot-starter-webmvc` остаётся в pom.xml даже при CLI-режиме; web отключается через `spring.main.web-application-type=none`, не через удаление стартера | Extract §E7 + verified external | ★★☆ |
| FC6 | constraint | Spring Data JDBC **не подходит** для SQLite-проектов в этом репозитории — нет встроенного dialect, app не стартует. Не предлагать его в будущих задачах | Challenge incompatible pair | ★★★ |
| FC7 | constraint | CLI-стиль команды в проекте — `:command [args...]` (двоеточие как префикс отличает от свободного текста = сообщения LLM) | HL §3.1 + §4 Phase C | ★★☆ |

> ★★★ = uses tier; ★★☆ = strong indication; ★☆☆ = weak/needs corroboration.

## Strategic Insights (Research)

| # | Category | Insight | Source | Confidence |
|---|----------|---------|--------|------------|
| SS1 | philosophy | Пользователь явно ценит **«явный цикл чтения stdin»** даже когда framework предлагает магию. Это не только CLI-предпочтение — это pedagogical philosophy: видимый код > удобный код. **Implication:** в будущих задачах того же домена (учебных, обучающих) предпочитать explicit-stdin / explicit-SQL / explicit-HTTP паттерны над фреймворками, даже когда последние «бесплатны» | User, Briefing Q1 (iter1) | ★★★ |
| SS2 | constraint | OpenAI cloud выбран как **эталон-схема**, а не как production-провайдер. Это значит: код build'ится против OpenAI spec, локальные провайдеры — secondary compatibility. **Implication:** когда поведение OpenAI cloud расходится с локальным (Ollama), следуем OpenAI. Локальные провайдеры адаптируются через переменные окружения, но не диктуют формат DTO | User, Briefing Q2 (iter1) | ★★★ |
| SS3 | philosophy | Пользователь предпочитает fail-fast offline-utility'и (например, `:list` без ключа). **Implication:** в будущем придётся компенсировать: если хочется CLI-команд без LLM (история, экспорт), это потребует отдельной задачи с offline-mode флагом, а не «дешёвой» добавки в текущий MVP | User, Briefing Q3 (iter1) | ★★☆ |

## Findings Map

```
                    ┌─────────────────────────────────┐
                    │  Configuration Space (27 cells) │
                    │     D1 × D2 × D3                │
                    └────────────┬────────────────────┘
                                 │
                                 ▼
        ┌──────────────────────────────────────────────────┐
        │  Filter 1: Principle 2 + User Q2 (cloud target)  │
        │  Drop D3 = Provider-extended (9 cells)           │
        └──────────────────────────────────────────────────┘
                                 │
                                 ▼  18 cells remain
        ┌──────────────────────────────────────────────────┐
        │  Filter 2: User direction Q1 (explicit stdin)    │
        │  Drop D2 = Spring Shell  (6 cells)               │
        └──────────────────────────────────────────────────┘
                                 │
                                 ▼  12 cells remain
        ┌──────────────────────────────────────────────────┐
        │  Filter 3: Use-case mismatch (G8)                │
        │  Drop D2 = Picocli  (4 cells with overlap)       │
        └──────────────────────────────────────────────────┘
                                 │
                                 ▼  8 cells remain
        ┌──────────────────────────────────────────────────┐
        │  🚨 Filter 4: Structural incompatibility         │
        │  Drop D1 = Spring Data JDBC (4 cells)            │
        │     SQLite has NO dialect in Spring Data JDBC    │
        │     → external source [docs.spring.io]           │
        └──────────────────────────────────────────────────┘
                                 │
                                 ▼  4 SURVIVING CONFIGURATIONS
                ┌────────────────┴───────────────┐
                │                                │
            JdbcClient                          JPA + community
            ┌────┴────┐                       ┌────┴────┐
            ▼         ▼                       ▼         ▼
         Strict     Common                  Strict    Common
        ┌──┴──┐   ┌──┴──┐                 ┌──┴──┐   ┌──┴──┐
        │ C13 │   │ C14 │                 │ C01 │   │ C02 │
        │  🥇  │   │  🥈  │                 │  🥉  │   │  4  │
        │ s=8 │   │ s=6 │                 │ s=4 │   │ s=2 │
        └─────┘   └─────┘                 └─────┘   └─────┘
```

**Priority Matrix (Surviving Configurations × HL Principles):**

| Config | P1 (LLM явность) | P1 (persistence явность) | LOC overhead | Community-dialect risk | Composite |
|--------|:----------------:|:------------------------:|:------------:|:----------------------:|:---------:|
| **C13 (JdbcClient + Strict)** | ★★★ | ★★★ | medium-high | none | **🥇 8** |
| C14 (JdbcClient + Common) | ★★ | ★★★ | medium | none | 🥈 6 |
| C01 (JPA + Strict) | ★★★ | ★ | low | low-medium | 🥉 4 |
| C02 (JPA + Common) | ★★ | ★ | low | low-medium | 2 |

## Iteration Status

- **Iteration:** 1 of 2 (min) / 5 (max)
- **Hypotheses tested:** H1 (🔁 reframed: реальный выбор JPA vs JdbcClient, а не JPA vs DataJDBC), H2 (✅ confirmed), H3 (✅ confirmed)
- **Hypotheses deferred:** None
- **Gaps discovered:**
  1. SQLite Liquibase changeset specifics (типы данных: `INTEGER`/`TEXT`/`TIMESTAMP`-as-TEXT, `INTEGER PRIMARY KEY` vs `AUTOINCREMENT`, pragma `foreign_keys=ON` для FK enforcement в SQLite).
  2. Транзитивность `spring-jdbc` через `spring-boot-starter-liquibase` — нужно проверить эмпирически в Phase A TS, чтобы решить: добавлять `spring-boot-starter-jdbc` явно или нет.
- **Superseded decisions:** None (это первая iteration).

### Open Threads (for next iteration)

| # | Thread | Why it matters | Suggested focus |
|---|--------|---------------|-----------------|
| 1 | SQLite-specific Liquibase DDL detalis (types, FK enforcement, autoincrement) | Phase A может упереться в Liquibase mismatch со SQLite (например, `TIMESTAMP` маппится в `TEXT` или `INTEGER`), вызвать перепроектирование RowMapper'ов | iter2 Gather: проверить Liquibase changeset format для SQLite; зафиксировать минимальный валидный DDL для двух таблиц |
| 2 | `spring-jdbc` транзитивность через liquibase-starter в Spring Boot 4.0.6 | Если нет — Phase A TS должна явно добавить `spring-boot-starter-jdbc` (extra change в pom.xml) | iter2 Gather: `mvn dependency:tree` либо чтение BOM; small effort |
| 3 | Best practices для system-prompt template (тема + стиль) — был отложен в Briefing как «не архитектурный» | Не блокер архитектуры, но напрямую влияет на UX MVP — bad system prompt = плохая демонстрация цели задачи | (низкий приоритет) iter2 Extract: 1-2 паттерна tutoring-промптов (concise, encouraging, иерархия topic→style→behavior) |

### Recommendation

- [x] **SUFFICIENT** — архитектурные вопросы для Phase A разрешены однозначно. Рекомендованная конфигурация C13 имеет verified Surviving status.
- [ ] **MORE NEEDED** — _однако:_ `tfw.research.min_iterations = 2` (hard gate). Min-iterations ещё не достигнут. Coordinator решает: (a) override min_iterations с обоснованием «iter1 дал решающий external pivot, дальнейшие iteration'ы дадут diminishing returns»; (b) запустить iter2 с фокусом на Open Threads #1+#2 (это **производственные детали** для Phase A TS, не архитектура).
- [ ] **BLOCKED** — нет блокеров.

> ⚠️ Coordinator decides whether to continue or proceed. Researcher recommends but does NOT decide.

**Researcher's honest read:** iter1 закрыл архитектурный вопрос. Open Threads #1+#2 — детали Phase A TS, могут быть закрыты быстрым iter2 (focused) или прямо в Phase A TS (if Coordinator overrides min_iterations). Open Thread #3 — низкий приоритет, можно вынести из research scope.

## Conclusion

Iter1 (focused mode, 1 OODA loop per stage) дал **решающий research-driven pivot**: Spring Data JDBC структурно несовместим со SQLite (нет встроенного dialect → app не стартует). Это превратило формулировку H1 из «выбор между JPA и DataJDBC» в «выбор между JPA-стеком и Plain JdbcClient», что меняет рекомендованную архитектуру Phase A. Без RESEARCH этот факт всплыл бы только в момент `./mvnw spring-boot:run` failing после написания DataJDBC-репозиториев — то есть стоил бы переделки целой фазы. H2 и H3 confirmed без сюрпризов: common-subset OpenAI schema работает, vanilla CLI достаточен. Top-recommended configuration — **C13 (JdbcClient + Vanilla + Strict OpenAI)**, выигрывает по обоим Principle 1-метрикам ценой ~+150 LOC в Phase A (в budget). Self-critique: focused mode не дал глубокой counter-evidence на C13 (например, не проверены SQLite Liquibase DDL specifics) — это останется как Open Thread для iter2 либо для Phase A TS на усмотрение Coordinator. Min_iterations gate (=2) — coordinator-decision point.

---

*RES — MENTOR-2: LLM Mentor CLI MVP (iter1) | 2026-05-10*
