# Briefing — Iteration 1

> **Mindset:** Strategist. Планируем investigation, не выполняем. Решаем — почему именно эти три гипотезы критичны и что изменит подход.
> **Test:** «Могу ли я объяснить ПОЧЕМУ исследуем это и ЧТО изменится в подходе при разных исходах?»
> Parent: [HL MENTOR-2](../../HL-MENTOR-2__llm_mentor_cli.md)
> Goal (HL §1): «Научиться вызывать LLM API и осмысленно управлять сессиями обсуждений на одной кодовой базе, провайдер-агностично через env vars».

## Research Plan

**Gather (декомпозиция в независимые Dimensions):**
- D-Persistence: способы интеграции SQLite в Spring Boot 4.0.6 — JPA + Hibernate community SQLite dialect / Spring Data JDBC / Plain `JdbcClient`. Учитываем: совместимость с Hibernate 7, поддержка Liquibase changelog для SQLite, идиоматичность для двух таблиц с FK (sessions ↔ messages).
- D-CLI: фреймворк для interactive REPL в Spring Boot 4 — Spring Shell 3.x / Picocli (`@SpringBootApplication` + Picocli starter) / vanilla `ApplicationRunner` + `Scanner`/`BufferedReader`. Учитываем: поддержка многострочного ввода, history, автодополнение vs объём dependencies и совместимость с `web-application-type=none`.
- D-LlmSchema: общий subset формата `POST /v1/chat/completions` — что обязательно/опционально у OpenAI cloud, Ollama, LM Studio. Поля `model`, `messages[{role, content}]`, `choices[].message.content`, `temperature`, `stream`, `usage`.
- (Кандидат на 4-ю dimension, если всплывёт): D-DbLocation — embedded file (`./data/mentor.db`) vs in-memory для тестов. Скорее всего не достигнет «independent dimension» — закроем в Gather как single-value.

**Extract (Configuration Space):**
- Кросс-таблица 3×3×3: 27 потенциальных конфигураций (Persistence × CLI × LlmSchema). Реально совместимых — меньше: некоторые комбинации (например, plain JdbcClient + Spring Shell) технически возможны, но усложняют тестирование без выгоды.
- Идентифицируем «common subset» LlmSchema, чтобы DTO работали на cloud OpenAI и Ollama без условной логики.

**Challenge (Consistency Checks):**
- Pairwise: какие пары несовместимы или порождают дополнительный риск? (например, JPA + Hibernate community SQLite dialect возможно ломается на Spring Boot 4.0.6 → исключаем; Spring Shell 3.x с unstable API под Spring Boot 4 → проверить).
- Surviving Configurations → ранжирование по критериям: учебная цель (не прятать LLM API), минимум кода, проверяемость в Phase C ручной проверкой.

## Hypotheses (from HL §10)

| # | Hypothesis | HL Status |
|---|-----------|-----------|
| H1 | Spring Data JPA + Hibernate community SQLite dialect — самый поддерживаемый ORM-стек для SQLite на Spring Boot 4.0.6; альтернатива Spring Data JDBC проще, но имеет ограничения по mapping коллекций | open |
| H2 | Минимальная схема Chat Completions API (`model`, `messages[{role, content}]` → `choices[0].message.content`) работает идентично у OpenAI cloud, Ollama и LM Studio | open |
| H3 | Vanilla `ApplicationRunner + Scanner + BufferedReader` достаточно для MVP CLI; Spring Shell даёт history/autocompletion ценой большой dependency и сложности тестирования | open |

## Scope Intent

**In scope:**
- Совместимость зависимостей с Spring Boot 4.0.6 / Java 21 / Hibernate 7 (если применимо).
- Минимальный валидный JSON для multi-turn `chat/completions`, проверяемый на cloud OpenAI и локальном Ollama.
- Объём boilerplate / тестируемость для каждого CLI-варианта.
- Поведение `web-application-type=none` в комбинации с CLI runner'ом.
- Liquibase changelog для SQLite — известные ограничения (например, `dropColumn` не поддерживается SQLite до 3.35).

**Out of scope:**
- Streaming responses (SSE) — non-streaming MVP, согласовано в HL.
- Token counting / context window truncation — HL acknowledged limitation.
- Tool use / function calling — не часть учебной цели.
- Production-grade rate limiting / retries / circuit breakers.
- GraalVM native image / Docker.
- Prompt engineering best practices (отдельный концерн, не архитектурный).
- Авторизация пользователей / multi-user.

## Guiding Questions

1. Есть ли preference по «уровню магии» Spring-фреймворков — то есть допустимо ли что Spring Shell прячет parsing/dispatch за аннотациями (`@ShellMethod`), или хочется видеть явный цикл чтения stdin?
2. Какой LLM-провайдер ты будешь использовать **для ручной проверки в Phase C**: OpenAI cloud, Ollama (локально), LM Studio, что-то ещё? (От этого зависит, какой схемы JSON нужно строго придерживаться, а какие поля — best-effort.)
3. Какое поведение приемлемо при пустой/невалидной env var `OPENAI_API_KEY`: fail-fast при старте приложения (приложение не запустится) или lazy-fail при первом вызове LLM (CLI работает, но LLM-команды падают)?

## User Direction

**Q1 (CLI magic level) → «Явный цикл stdin».**
- **Implication:** H3 фактически предрешён в пользу vanilla. Researcher всё равно проверяет в Gather, нет ли ловушек у vanilla подхода (блокировки `BufferedReader.readLine()` на интерактивном TTY, интеграция с Spring lifecycle, поведение `Ctrl+D`/EOF). Spring Shell и Picocli остаются в Configuration Space для честного pairwise-сравнения, но априорный вес снижен.

**Q2 (target LLM) → OpenAI cloud (`api.openai.com`).**
- **Implication:** DTO и тесты ориентируются на эталонную OpenAI-схему. «Общий subset с Ollama/LM Studio» становится bonus (для DoF #7 и Principle 2 «provider-agnostic»), но не блокирующим критерием. В Gather достаточно зафиксировать поля, которые нужны на OpenAI cloud + проверить, что они не ломаются у локальных провайдеров (light-touch).

**Q3 (missing key) → Fail-fast при старте.**
- **Implication:** Phase B `LlmProperties` валидируется как `@NotBlank` (Spring `Validator`), приложение не стартует без `OPENAI_API_KEY`. Это упрощает Phase C — в `ChatService` не нужны guard-проверки на null-ключ. Но трейд-офф: «offline-просмотр истории» теряется — задокументируем как acknowledged в HL update recommendations.

**Дополнительные scope-уточнения в результате ответов:**
- LlmSchema dimension сужается: исследуем строго OpenAI cloud schema; Ollama/LM Studio — sanity-check на совместимость, не центральная цель.
- В Gather можно сократить D-CLI: vanilla — primary, остальные — для контр-аргументов.
- D-Persistence (H1) — единственная dimension с реальной открытостью; ей уделяем больше веса.

---
Stage complete: YES
