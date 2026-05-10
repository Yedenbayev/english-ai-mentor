# Extract — Iteration 1

> **Mindset:** Аналитик. Сырые findings есть — стрóим структуру. Сделать видимыми комбинации, которых никто не предлагал.
> **Test:** «Раскрывает ли моя Configuration Space минимум одну комбинацию, не предложенную в Briefing?»
> Parent: [HL MENTOR-2](../../HL-MENTOR-2__llm_mentor_cli.md)
> Goal (HL §1): «Научиться вызывать LLM API и осмысленно управлять сессиями обсуждений».

## Configuration Space

**Сетка:** D1 (Persistence) × D2 (CLI) × D3 (LLM Schema). Полное декартово = 27. Отсекаем D3=C (Provider-extended) как **прямой conflict** с user-direction Q2 («OpenAI cloud target») и Principle 2 («provider-agnostic — без provider-only полей»). Остаётся 3×3×2 = **18** конфигураций.

Picocli-строки оставлены в таблице несмотря на слабый fit (Gather G8) — Extract не оценивает, только структурирует. Picocli-судьба решается в Challenge.

| Config | D1: Persistence | D2: CLI | D3: LLM Schema |
|--------|-----------------|---------|----------------|
| C01 | JPA + Hibernate community SQLite dialect | Vanilla `BufferedReader` | Strict OpenAI |
| C02 | JPA + Hibernate community SQLite dialect | Vanilla `BufferedReader` | Common subset |
| C03 | JPA + Hibernate community SQLite dialect | Spring Shell 4.0.0 | Strict OpenAI |
| C04 | JPA + Hibernate community SQLite dialect | Spring Shell 4.0.0 | Common subset |
| C05 | JPA + Hibernate community SQLite dialect | Picocli | Strict OpenAI |
| C06 | JPA + Hibernate community SQLite dialect | Picocli | Common subset |
| C07 | Spring Data JDBC + `@MappedCollection` | Vanilla `BufferedReader` | Strict OpenAI |
| C08 | Spring Data JDBC + `@MappedCollection` | Vanilla `BufferedReader` | Common subset |
| C09 | Spring Data JDBC + `@MappedCollection` | Spring Shell 4.0.0 | Strict OpenAI |
| C10 | Spring Data JDBC + `@MappedCollection` | Spring Shell 4.0.0 | Common subset |
| C11 | Spring Data JDBC + `@MappedCollection` | Picocli | Strict OpenAI |
| C12 | Spring Data JDBC + `@MappedCollection` | Picocli | Common subset |
| C13 | Plain `JdbcClient` | Vanilla `BufferedReader` | Strict OpenAI |
| C14 | Plain `JdbcClient` | Vanilla `BufferedReader` | Common subset |
| C15 | Plain `JdbcClient` | Spring Shell 4.0.0 | Strict OpenAI |
| C16 | Plain `JdbcClient` | Spring Shell 4.0.0 | Common subset |
| C17 | Plain `JdbcClient` | Picocli | Strict OpenAI |
| C18 | Plain `JdbcClient` | Picocli | Common subset |

## Findings

### E1 — Кластеризация по D2 (CLI) и сопоставление с user-direction

| Кластер D2 | Конфигурации | Комментарий |
|------------|--------------|-------------|
| **Vanilla** (Q1: рекомендован пользователем) | C01, C02, C07, C08, C13, C14 | Лидеры по user-direction. 6 candidates. |
| **Spring Shell** | C03, C04, C09, C10, C15, C16 | Противоречит Q1. Остаются для full-honesty pairwise сравнения в Challenge — особенно для случая «вдруг trade-off против vanilla окажется компромиссом, который пользователь готов принять». |
| **Picocli** | C05, C06, C11, C12, C17, C18 | Per Gather G8 — Picocli не для long-running REPL. В Challenge будут отбракованы как «архитектурный mismatch» (не «пользователь сказал нет»). |

> **Briefing-implicit candidate:** в HL §10 H3 неявно рассматривался выбор из {Vanilla, Spring Shell}. Picocli попал в Configuration Space как третья альтернатива по требованию Gather (≥3 alternatives per dimension), но эмпирически слабый. Это не «не предложенная новинка», но **формальная триангуляция** показывает, что D2 эффективно бинарный.

### E2 — Кластеризация по D1 (Persistence)

| D1 alt | LOC overhead | ORM-magic | Соответствие aggregate-модели Session ↔ Set<Message> | Зависимости в pom.xml |
|--------|--------------|-----------|----------------------------------------------------|------------------------|
| **JPA + community dialect** | Низкий (annotations) | Высокий (proxies, persistence context, lazy-loading, кеши) | Хорошо при `cascade=ALL` + bidirectional `@OneToMany`/`@ManyToOne` | + `data-jpa` + `hibernate-community-dialects` |
| **Spring Data JDBC** | Низкий-средний (annotations) | Низкий (нет proxies, нет L1-кеша) | **Идеальный fit** — aggregate root model совпадает с нашей доменной моделью | + `data-jdbc` |
| **JdbcClient** | Высокий (RowMapper'ы вручную, KeyHolder для id, ручной UPDATE/INSERT) | **Нулевой** | Aggregate загрузки/сохранения требуют 2 SQL-вызова и ручную сборку | + `spring-jdbc` (либо транзитивно через liquibase) |

**Inversion analysis:** для проекта «**научиться вызывать LLM API**» уровень ORM-magic в **persistence-слое** не имеет учебной ценности. То есть выбор D1 не должен максимизировать «учебность» — учебная цель сидит в D3 и в Phase B (LLM client). D1 должен **минимизировать друзей и отвлечения**. По этому критерию:
- JPA — overhead скрытый, но риск дебага если SQLite dialect поведёт себя нестандартно.
- DataJDBC — низкий overhead, прямой aggregate-mapping, нет dialect-проблем.
- JdbcClient — самый прозрачный, но требует больше boilerplate.

### E3 — Кластеризация по D3 (LLM Schema strictness)

| D3 alt | DTO-поля запроса | DTO-поля ответа | Учебная ценность для «научиться LLM API» |
|--------|-------------------|-----------------|------------------------------------------|
| **Strict OpenAI** | `model`, `messages`, `temperature?`, `top_p?`, `max_tokens?`, `stream?` | `id`, `choices[]` (`index`, `message{role,content}`, `finish_reason`), `usage{prompt_tokens, completion_tokens, total_tokens}`, `model`, `created` | **Высокая** — ученик видит метаданные, которые модель возвращает (usage, finish_reason). Полезно для логирования. |
| **Common subset** | `model`, `messages` | `choices[].message.content` | Достаточно для MVP. Но прячет от ученика часть наблюдаемой реальности API. |

**Surprise:** более-развёрнутая Strict-схема не противоречит Principle 2 (provider-agnostic), потому что все упомянутые поля (`temperature`, `usage`, `finish_reason`) поддерживаются и Ollama-compat-слоем (хотя `usage` у Ollama может быть приближённым). Значит «Strict OpenAI» не делает код cloud-only — это просто более полное описание схемы.

### E4 — Не предложенная в Briefing комбинация: **C13** (JdbcClient + Vanilla + Strict OpenAI)

Это «**максимум прозрачности всех слоёв**» — нет ORM-магии, нет shell-магии, видна вся schema OpenAI. Для учебного проекта это самая «открытая» конфигурация: ученик читает SQL через `JdbcClient`, читает HTTP через `RestClient`, видит все поля LLM-ответа.
- **Trade-off:** больше LOC в Phase A (≈2× против JPA), требует точного RowMapper'а.
- **Не была предложена** ни в HL §10, ни в Briefing — Briefing рассматривал H1 как бинарную дилемму JPA vs DataJDBC, исключая JdbcClient как «слишком низкоуровневый».
- **Ценность для учебной цели:** высокая — pedagogical clarity > developer convenience.

### E5 — Не предложенная комбинация: **C08** vs **C14** (default tension)

Briefing неявно фаворитировал **C08** (DataJDBC + Vanilla + Common subset) как «обвышней default». Но Extract показывает, что **C14** (JdbcClient + Vanilla + Common subset) более явно соответствует Principle 1 («обучение > удобство»):
- В C08 mapping Session ↔ Messages скрыт за `@MappedCollection` — ученик видит магию, а не SQL.
- В C14 ученик пишет `INSERT INTO messages ...` руками — видит каждый шаг.

Это противоречит интуиции «больше абстракции = лучше». Для product-grade приложения C08 предпочтительнее; для учебного MVP — спорно. Решается в Challenge.

### E6 — D3 как ортогональная ось

Любая D1 alternative совместима с любой D3 alternative — это полностью независимые слои. Значит D3 можно решить **последним** (в Phase B TS, после того как research зафиксирует D1+D2). Это даёт гибкость: если в Phase B обнаружим неожиданное (например, OpenAI поведение), можно скорректировать.

### E7 — Verification: `web-application-type=none` в Spring Boot 4

Подтверждено множеством источников. Канонический pattern: добавить `spring.main.web-application-type=none` в `application.yml`, не удаляя `spring-boot-starter-webmvc` из pom (изменение pom потребует отдельного обоснования и повышает blast radius).

> Источник: [howtodoinjava — Spring Boot Non-web Application](https://howtodoinjava.com/spring-boot/non-web-application-example/), [Baeldung — Spring Boot Without A Web Server](https://www.baeldung.com/spring-boot-no-web-server), [zetcode — WebApplicationType](https://zetcode.com/springboot/webapplicationtype/).

## Checkpoint

| Found | Remaining |
|-------|-----------|
| Configuration Space из 18 конфигураций (D3=Provider-extended отсечён по Principle 2). | — |
| Picocli (D2) — формально присутствует, но эмпирически выбывает в Challenge (G8). | — |
| **C13 (JdbcClient + Vanilla + Strict OpenAI)** — комбинация, не предложенная в Briefing; кандидат в финалисты по pedagogical clarity. | Pairwise consistency check vs C07/C08/C14 — в Challenge. |
| **C14 (JdbcClient + Vanilla + Common subset)** — конкурент implicit-default-у C08 по Principle 1. | Pairwise check vs C08 — в Challenge. |
| D3 ортогонален D1+D2 — может быть решён последним (в Phase B TS). | — |
| `web-application-type=none` — канонический pattern, верифицирован. | Гап Briefing закрыт. |

**Sufficiency:**
- [x] External source used? — да: 4 источника по Spring Boot non-web pattern + переиспользование Gather sources.
- [x] Briefing gap closed? — да: вопрос «как отключить web» закрыт; вопрос «есть ли неожиданная конфигурация» — закрыт через C13.
- [x] Configuration Space built from Gather dimensions? — да, 18 cells явно.

Stage complete: YES
→ User decision: предлагаю closing Extract → переход к Challenge (pairwise consistency, ranking финалистов). Если хочется добавить альтернативу или рассмотреть что-то иначе — скажи.
