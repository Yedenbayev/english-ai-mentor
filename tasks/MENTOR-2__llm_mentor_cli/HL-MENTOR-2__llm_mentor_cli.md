# HL — MENTOR-2: LLM Mentor CLI MVP

> **Date**: 2026-05-10 (updated 2026-05-10 after [RES iter1](research/iter1/RES.md) + [RES iter2](research/iter2/RES.md))
> **Author**: Coordinator (AI)
> **Status**: 🟡 TS_DRAFT — research complete (iter1+iter2), Phase A TS in progress

---

## 1. Vision

CLI-приложение `english-ai-mentor` запускается из терминала, открывает интерактивную консоль и позволяет вести **несколько параллельных обучающих сессий с LLM**. Тема и стиль общения каждой сессии задаются через системный промпт, история всех сессий переживает рестарты (SQLite), а LLM-провайдер подключается через любой OpenAI-совместимый endpoint (cloud или локальный) — переменными окружения. MVP закрывает учебную цель: научиться вызывать LLM API и осмысленно управлять сессиями обсуждений.

**Impact:**
- **Учебный результат:** на одной кодовой базе видно, как (1) собирать запрос к Chat Completions API, (2) поддерживать многоповоротный контекст, (3) изолировать сессии друг от друга.
- **Демонстрабельность:** запуск `./mvnw spring-boot:run` + три команды CLI = рабочий ИИ-ментор, готов к проверке.
- **Свобода LLM-стека:** один и тот же бинарь работает поверх OpenAI cloud, Ollama, LM Studio — преподаватель проверяет код, а не платный аккаунт.

> «Я задаю тему сессии, через 30 секунд ментор уже задаёт вопросы по теме, я могу выйти, перезапустить и продолжить — он помнит всю переписку».

## 2. Current State (As-Is)

| Компонент | Состояние | Файлы |
|-----------|-----------|-------|
| Spring Boot bootstrap | Минимальный класс, web auto-config активен по умолчанию | `EnglishAiMentorApplication.java` |
| Persistence | **Не выбран** — есть только `sqlite-jdbc` (runtime) и `spring-boot-starter-liquibase`, но нет `data-jpa` / `data-jdbc` / `jdbc` стартеров | `pom.xml` |
| Liquibase | Стартер подключён, но `db/changelog/` пуста | `src/main/resources/db/` |
| LLM-клиент | Нет; есть только `spring-boot-starter-restclient` в pom | — |
| CLI / runner | Нет; `WebMvc` стартер активен, при запуске поднимется HTTP-листенер на 8080 | — |
| Конфигурация | `application.properties` пустой, env vars не используются | `src/main/resources/application.properties` |
| Документация запуска | README описывает стек, но не показывает «как пользоваться приложением» | `README.md` |

**Constraints:**
- Java 21, Spring Boot 4.0.6 (свежий релиз — не все интеграции third-party догнали).
- SQLite — community-grade в Hibernate ORM 7 (только `org.hibernate.community.dialect.SQLiteDialect`); диалект тащится отдельной зависимостью.
- TECH_DEBT TD-1: `compose.yaml` пустой — CLI MVP должен запускаться без Docker Compose.
- Секреты только через env vars (CLAUDE.md §Mandatory Rules).

## 3. Target State (To-Be)

| Аспект | As-Is | To-Be |
|--------|-------|-------|
| Тип приложения | Web auto-config (заглушка) | CLI (`spring.main.web-application-type=none`) |
| Persistence | Стартер без ORM | SQLite + Liquibase changelog + выбранный ORM-подход (см. RESEARCH H1) |
| LLM-клиент | Нет | `OpenAiChatClient` поверх `RestClient` + `LlmProperties` (`@ConfigurationProperties`), env vars: `OPENAI_BASE_URL`, `OPENAI_API_KEY`, `OPENAI_MODEL` |
| Сессии | Нет | Multi-session: каждая хранит system prompt (тема + стиль), список сообщений, timestamps |
| CLI | Нет | Интерактивный REPL: текст = сообщение в активную сессию; команды `:new`, `:list`, `:switch`, `:history`, `:delete`, `:help`, `:exit` |
| Запуск | `./mvnw spring-boot:run` поднимает Tomcat | `./mvnw spring-boot:run` запускает консольный REPL |
| README | Описание стека | + раздел «Quickstart»: env vars + примеры команд |

### 3.1 Result Visualization

**Outcome preview — что увидит пользователь после релиза MVP:**

```
$ export OPENAI_BASE_URL=http://localhost:11434/v1
$ export OPENAI_API_KEY=ollama
$ export OPENAI_MODEL=llama3.1:8b
$ ./mvnw -q spring-boot:run

english-ai-mentor v0.0.1-SNAPSHOT
LLM: llama3.1:8b @ http://localhost:11434/v1
Type :help for commands.

> :new "Past Simple grammar drills" --style "strict but encouraging"
✔ Session #1 created. Topic: Past Simple grammar drills.

> Hi! I want to practice past tense.
[mentor] Great — let's start with a quick warm-up. Translate to English:
"Вчера я ходил в кино".

> Yesterday I go to the cinema.
[mentor] Almost! "Go" needs to switch to its past form. Try again — what
is the past form of "go"?

> :list
ID  Topic                          Messages   Updated
#1  Past Simple grammar drills     4          2026-05-10 14:32
#2  Business email phrases         12         2026-05-09 18:11

> :switch 2
✔ Active session: #2 — Business email phrases.

> :history
[system] You are an English mentor focused on Business email phrases. Style: concise, professional...
[user]   How do I politely follow up after no reply?
[mentor] A clean structure works best: ...
... (12 messages)

> :exit
Bye. State saved to ./data/mentor.db.
```

**Что доказывает finished picture:**
- Тема и стиль из CLI попадают в **system prompt** → видна работа двух параметров (требование задания).
- `:list` / `:switch` показывают **управление сессиями** — учебная цель.
- Перезапуск процесса не теряет переписку (SQLite).
- LLM-провайдер абстрагирован: строки `OPENAI_BASE_URL`/`OPENAI_API_KEY` одинаковы для cloud OpenAI и локального Ollama.

### 3.2 Value Flow

```
                        ┌───────────────────────────────┐
USER  ── tty input ──▶ │  CLI Runner (ApplicationRunner)│
                        │  parse: command vs message    │
                        └────────┬──────────────────────┘
                                 │
              ┌──────────────────┴───────────────────┐
              │                                       │
        :command                              free text
              │                                       │
              ▼                                       ▼
    ┌──────────────────┐                ┌──────────────────────┐
    │  SessionService  │                │     ChatService      │
    │ create/list/     │                │ 1. load session      │
    │ switch/delete/   │                │ 2. assemble messages │
    │ history          │                │    [system, ...hist, │
    │                  │                │     user]            │
    └────────┬─────────┘                │ 3. call LLM          │
             │                          │ 4. persist user+asst │
             ▼                          └──────┬────┬──────────┘
       ┌──────────────────────────────────┐   │    │
       │       SQLite (./data/mentor.db)  │◀──┘    │ HTTP POST
       │  sessions(id, topic, style, ...) │        │ /chat/completions
       │  messages(id, session_id, role,  │        ▼
       │           content, created_at)   │  ┌──────────────────┐
       └──────────────────────────────────┘  │ OpenAi-compatible│
                                             │   LLM endpoint   │
                                             └──────────────────┘
```

| Step | Input | Transformation | Value |
|------|-------|---------------|-------|
| 1 | `:new "topic" --style "..."` | `SessionService.create()` записывает row в `sessions`, генерирует system prompt | Изолированный контекст обучения |
| 2 | Свободный текст | `ChatService` достаёт историю сессии, добавляет новое сообщение, вызывает LLM | Многоповоротный диалог с сохранением контекста |
| 3 | LLM response | Сохраняется как `assistant` сообщение, выводится в tty | Персистентная история |
| 4 | `:switch <id>` | `SessionService` меняет `activeSessionId` в runtime state | Параллельные сессии без перепутывания контекстов |

## 4. Phases

> Multi-phase (3 фазы). Шкала: 🔴 critical-path | 🟡 functional MVP | 🟢 polish.

```mermaid
graph LR
  A[Phase A: Persistence Foundation] --> B[Phase B: LLM Client]
  A --> C[Phase C: Orchestration & CLI]
  B --> C
```

| Phase | Depends on | Shared files | Can run in parallel with |
|-------|-----------|--------------|-------------------------|
| A | Independent | — | — |
| B | Independent (но D1.persistence решение из A читает) | `application.yml`, `pom.xml` | A (после H1 решён) |
| C | A ✅ + B ✅ | `application.yml`, `README.md` | — |

### Phase A: Persistence Foundation 🔴

> **Requires:** Independent (но research H1 должен быть закрыт ДО старта).
>
> **Context for coordinator (Phase TS):**
> 1. `pom.xml` — текущие зависимости; будет добавлен ORM-стартер из решения H1.
> 2. `src/main/resources/application.properties` — заменить на `application.yml` или дополнить datasource.
> 3. Master RES (если RESEARCH запущен) — секция «Persistence stack» с finalised D-record.
> 4. `KNOWLEDGE.md` §1 D4 (verify-команда `./mvnw clean install`).
>
# Решение зафиксировано research'ом (iter1 D-R1, D-R4 + iter2 D-R7..D-R13):
> **Key decisions (зафиксированы research iter1+iter2; iter1 — архитектура, iter2 — production-детали):**
> - **D-A1: Plain `JdbcClient` (рекомендовано)** — Spring Data JDBC structurally eliminated (нет SQLite dialect, [RES iter1 D-R1](research/iter1/RES.md)). Fallback ranking: C14 (JdbcClient + Common LLM) → C01 (JPA + community dialect + Strict) → C02 (JPA + Common). JPA-fallback требует `spring-boot-starter-data-jpa` + `hibernate-community-dialects`.
> - **D-A2:** Имя файла БД и директория (`./data/mentor.db` по дефолту, override через env).
> - **D-A3:** Liquibase changelog-структура: master xml с inline `<changeSet>` (без отдельного `01-init.xml`) — see D-A8 для обоснования.
> - **D-A4 (iter2 D-R7):** PK column для SQLite — `<column type="INTEGER"><constraints primaryKey="true" nullable="false"/></column>` **БЕЗ `autoIncrement="true"`**. Liquibase + SQLite generates duplicate `AUTOINCREMENT AUTOINCREMENT` (known bug, [RES iter2 D-R7](research/iter2/RES.md)). SQLite автоматически делает `INTEGER PRIMARY KEY` rowid alias.
> - **D-A5 (iter2 D-R10):** Получение auto-generated id — через `SELECT last_insert_rowid()` после INSERT, **НЕ** через `KeyHolder` / `getGeneratedKeys()`. xerial sqlite-jdbc исторически бросает `SQLFeatureNotSupportedException` ([RES iter2 D-R10](research/iter2/RES.md)). Pedagogically clearer (Principle 1).
> - **D-A6 (iter2 D-R8):** FK enforcement — `spring.datasource.hikari.connection-init-sql: PRAGMA foreign_keys=ON` в `application.yml`. **Mandatory test-guard:** `MessageRepositoryIntegrationTest.shouldEnforceForeignKey()` — INSERT с несуществующим `session_id` должен fail.
> - **D-A7 (iter2 D-R11):** Integration-тесты — на file-based SQLite (`target/test-data/test-${random}.db`), **НЕ `:memory:`** (per-connection database в Hikari pool). Cleanup в `@AfterAll` / JVM shutdown hook.
> - **D-A8 (iter2 D-R13):** Phase A grouping для попадания в `max_new_files=8`: `MessageRole` enum **nested в `Message`** record/class; master changelog **inline** (master.xml с inline `<changeSet>`, без отдельного `01-init.xml`) → 8 new files exactly. Альтернатива — Coordinator override budget с justification.
>
> **Concrete schema (iter2 D-R12, [RES iter2 §Findings Map](research/iter2/RES.md)):**
>
> | Table | Column | Liquibase type | Constraints | Notes |
> |-------|--------|----------------|-------------|-------|
> | sessions | id | `INTEGER` | primaryKey, NOT NULL, **БЕЗ autoIncrement** | rowid alias |
> | sessions | topic | `VARCHAR(255)` | NOT NULL | from system prompt input |
> | sessions | style | `VARCHAR(255)` | NULL allowed | from system prompt input |
> | sessions | created_at | `DATETIME` | NOT NULL | ISO-8601 в SQLite |
> | sessions | updated_at | `DATETIME` | NOT NULL | bumped on message append |
> | messages | id | `INTEGER` | primaryKey, NOT NULL, **БЕЗ autoIncrement** | rowid alias |
> | messages | session_id | `BIGINT` | FK → `sessions.id`, NOT NULL | enforced via D-A6 pragma |
> | messages | role | `VARCHAR(16)` | NOT NULL | app-level enum SYSTEM/USER/ASSISTANT |
> | messages | content | `CLOB` | NOT NULL | full LLM message body |
> | messages | position | `INT` | NOT NULL | ordering within session |
> | messages | created_at | `DATETIME` | NOT NULL | tie-break |
>
> Index: `(session_id, position)` on `messages`.
>
> **Deliverables (target = 8 new files exactly per D-A8):**
> 1. **`pom.xml`** _(modified)_ — добавить `spring-boot-starter-jdbc` явно (iter2 D-R9: «при неоднозначной транзитивности — explicit starter»). _Fallback C01/C02 — вместо этого `spring-boot-starter-data-jpa` + `hibernate-community-dialects`._
> 2. **`application.yml`** _(new)_ — datasource SQLite (`./data/mentor.db`), Liquibase, `spring.main.web-application-type=none`, `spring.datasource.hikari.connection-init-sql: PRAGMA foreign_keys=ON`.
> 3. **`db/changelog/db.changelog-master.xml`** _(new, inline changeSet per D-A8)_ — две таблицы (см. concrete schema выше) + FK + индекс `(session_id, position)`.
> 4. **`Session`** _(new)_ — record/Lombok class в `kz.mentor.englishaimentor.session`; **без JPA-аннотаций**.
> 5. **`Message`** _(new, includes nested `MessageRole` enum per D-A8)_ — record/Lombok class.
> 6. **`SessionRepository`** _(new)_ — конструктор-инжект `JdbcClient` + `RowMapper`; CRUD + `findAll()`. INSERT-id через `SELECT last_insert_rowid()` (D-A5).
> 7. **`MessageRepository`** _(new)_ — `JdbcClient` + `RowMapper`; CRUD + `findBySessionIdOrderByPosition()`. INSERT-id через `SELECT last_insert_rowid()`.
> 8. **`SessionRepositoryIntegrationTest`** _(new)_ — `@SpringBootTest` + `@TestPropertySource` с file-based SQLite (D-A7); создать сессию, добавить 3 сообщения, прочитать в порядке `position`.
> 9. **`MessageRepositoryIntegrationTest`** _(new)_ — file-based SQLite; обязательный `shouldEnforceForeignKey()` (D-A6 test-guard).
>
> **Verify gate:** `./mvnw clean install` зелёный.
>
> **File count budget:** 1 modified + 8 new = 9 touched / 8 new ≤ 8 ✅. Если Phase A executor захочет дополнительный `LiquibaseConfig` или подобное — обсудить с Coordinator до реализации (overflow risk).
>
> **Empirical-verify (iter2 Q-R4, Q-R5):** Phase A executor выполнит smoke-test после первого `./mvnw clean install` — проверит generated DDL для PK через `.schema` или `sqlite_master` (ожидаем `INTEGER PRIMARY KEY NOT NULL` без AUTOINCREMENT-дубликата). Fallback при дубликате: `<sql dbms="sqlite">` raw block.

### Phase B: LLM Client 🔴

> **Requires:** Independent (можно параллельно с A после research).
>
> **Context for coordinator (Phase TS):**
> 1. Master RES — секция «OpenAI Chat Completions API» с подтверждённой схемой запроса/ответа (H2).
> 2. `pom.xml` — `spring-boot-starter-restclient` уже подключён.
> 3. `application.yml` (от Phase A или создаётся здесь, если A ещё не выполнен — coordinator решает в TS).
>
> **Key decisions (D-B1, D-B2 зафиксированы research iter1 + briefing Q3):**
> - **D-B1: Strict OpenAI DTO (рекомендовано — D-R3)**: запрос — `model`, `messages[{role, content}]`, `temperature?`, `top_p?`, `max_tokens?`, `stream?` (опциональные); ответ — `id`, `choices[]` (`index`, `message{role, content}`, `finish_reason`), `usage{prompt_tokens, completion_tokens, total_tokens}`, `model`, `created`. Strict-схема не ломает provider-agnostic (Ollama-compat поддерживает эти поля). Fallback на Common subset допустим (только `messages` + `choices[0].message.content`) — C14 в Surviving Configurations.
> - **D-B2: `LlmProperties` + три env vars** (`OPENAI_BASE_URL`, `OPENAI_API_KEY`, `OPENAI_MODEL`). **Fail-fast при старте** (briefing Q3): валидация `@NotBlank` через Spring `Validator`, приложение не стартует без ключа.
> - D-B3: Таймауты и retry (default — Spring REST Client дефолты; явные таймауты в TS).
>
> **⚠️ Shared files с Phase A:** `application.yml`, `pom.xml` — добавляем секцию `app.llm.*`, не меняем datasource. Если A ещё не выполнен — Phase B создаёт `application.yml` минимально, Phase A потом дополняет.
>
> **Deliverables:**
> 1. DTO: `ChatCompletionRequest`, `ChatCompletionResponse`, `ChatMessage` (record/Lombok).
> 2. `LlmProperties` (`@ConfigurationProperties("app.llm")`), `LlmException` для типизированных ошибок.
> 3. `OpenAiChatClient` — Spring `RestClient`, метод `chat(List<ChatMessage>) → String`.
> 4. Unit-тест с `MockRestServiceServer` (или `RestClient`-тест-хелпером): валидный запрос, парсинг ответа, обработка 4xx/5xx.
> 5. Документация в `README.md` (секция «LLM provider»): как настроить env vars для OpenAI / Ollama / LM Studio.
> 6. `./mvnw clean install` зелёный.

### Phase C: Orchestration & CLI 🟡

> **Requires:** Phase A ✅ + Phase B ✅.
>
> **Context for coordinator (Phase TS):**
> 1. RF Phase A — фактическая модель + репозитории (читать RF, не TS).
> 2. RF Phase B — фактический интерфейс `OpenAiChatClient` (читать RF).
> 3. Master RES — секция «CLI architecture» (H4) с решением Spring Shell vs vanilla.
> 4. `KNOWLEDGE.md` §1 D3 (язык артефактов — RU; CLI-сообщения — оставляем EN-ориентированными для домена «изучение английского», подтверждается в TS).
>
> **Key decisions (D-C1 зафиксирован research iter1):**
> - **D-C1: Vanilla `ApplicationRunner` + `BufferedReader.readLine()` + ручной dispatcher** ([RES iter1 D-R2](research/iter1/RES.md)). Spring Shell отбракован user-direction Q1 + framework-overhead для тестов; Picocli — architectural mismatch для long-running REPL.
> - D-C2: Парсинг команд `:new "topic" --style "..."` — простой regex/split или argparse-like.
> - D-C3: Active session — храним `activeSessionId` в singleton `CliState` (in-memory), при старте подбираем последнюю обновлённую или создаём приглашение «:new».
> - D-C4: System prompt template — детерминированный шаблон, склеивает topic + style. Конкретный текст утверждается в TS. _(Open Thread #3 из RES iter1 — низкий приоритет, опционально для iter2.)_
>
> **⚠️ Shared files с Phase B:** `application.yml` — добавляем секцию `app.cli.*` (если нужна). `README.md` — расширяем секциями «Quickstart» и «Команды CLI».
>
> **Deliverables:**
> 1. `ChatService` — оркестрация: загрузить сессию → собрать messages (system + history + user) → вызвать `OpenAiChatClient` → сохранить пару user/assistant.
> 2. `SessionService` — CRUD: create / list / switch / delete / history.
> 3. `CliRunner` (`ApplicationRunner`) + dispatcher команд + `CliState`.
> 4. Парсер команд `:new`, `:list`, `:switch <id>`, `:history`, `:delete <id>`, `:help`, `:exit`.
> 5. System prompt template (статический ресурс или константа в коде).
> 6. `application.yml` финал: `spring.main.web-application-type=none`, `spring.main.banner-mode=off` (опционально).
> 7. Раздел «Quickstart» в `README.md` с реальными командами (env vars, запуск, пример сессии).
> 8. `./mvnw clean install` зелёный + ручная проверка end-to-end (документируется в RF).

## 5. Definition of Done (DoD)

- ✅ 1. `./mvnw clean install` проходит без ошибок и без новых тестовых регрессий.
- ✅ 2. После `./mvnw spring-boot:run` приложение запускается как CLI (без HTTP-листенера на 8080).
- ✅ 3. Команда `:new "Topic X" --style "Style Y"` создаёт сессию; system prompt сохранённой сессии содержит и topic, и style.
- ✅ 4. Поток сообщений в активной сессии корректно отправляется в LLM с ролями `system`/`user`/`assistant` (валидируется через mock-сервер в unit-тесте Phase B и ручной прогон в Phase C RF).
- ✅ 5. `:list` показывает все сессии с количеством сообщений и временем обновления.
- ✅ 6. `:switch <id>` меняет активную сессию; новые сообщения уходят в правильную таблицу `messages.session_id`.
- ✅ 7. После рестарта процесса `:list` показывает старые сессии, `:history` восстанавливает диалог дословно.
- ✅ 8. README содержит секцию Quickstart с env vars и не менее одного примера запуска.
- ✅ 9. Секреты не закоммичены: `.env` / реальные ключи отсутствуют в репо; в `application.yml` только `${OPENAI_API_KEY}` и аналогичные плейсхолдеры.
- ✅ 10. Поведение при отсутствии env vars предсказуемо: ошибка с понятным сообщением (а не NullPointerException), задокументирована в README.

## 6. Definition of Failure (DoF)

- ❌ 1. `./mvnw clean install` падает.
- ❌ 2. Запуск приложения поднимает Tomcat / открывает 8080 (web auto-config не отключён).
- ❌ 3. История сессии теряется после рестарта (нарушает учебную цель).
- ❌ 4. System prompt не использует параметры topic/style — фиксированный текст.
- ❌ 5. Хардкод `api.openai.com` или ключа в коде / `application.yml` без `${ENV}`-плейсхолдера.
- ❌ 6. Сообщения сессии A попадают в LLM-запрос для сессии B (cross-session leak).
- ❌ 7. Использован high-level фреймворк (Spring AI / LangChain4j), скрывающий учебную цель «научиться вызывать LLM API».

**On failure:**
- DoF 1, 2, 5 — REVISE: фиксим в той же фазе.
- DoF 3, 6 — REVISE Phase A или Phase C: ошибка в схеме / запросе.
- DoF 4 — REVISE Phase C: system prompt template переделать.
- DoF 7 — REJECT: переписать Phase B без spring-ai.

## 7. Principles

1. **Обучение > удобство.** Предпочитаем явный код вызова HTTP API над высокоуровневыми обёртками (Spring AI, LangChain4j) — иначе теряется учебная цель.
2. **OpenAI-compatible через env vars.** Никогда не хардкодим `api.openai.com` или конкретного провайдера. Всё через `OPENAI_BASE_URL` + `OPENAI_API_KEY` + `OPENAI_MODEL`.
3. **Сессия = system prompt + история.** Изоляция между сессиями строгая: cross-session история запрещена.
4. **Persistence first-class.** SQLite + Liquibase, не in-memory; история переживает рестарт. Это проверка «управления сессиями».
5. **CLI без web.** `spring.main.web-application-type=none`. Если в будущем понадобится HTTP API — отдельная задача.
6. **Конструкторная инжекция.** Только конструкторы, никаких `@Autowired` на полях (CLAUDE.md Code Standards).
7. **Verify before RF.** `./mvnw clean install` зелёный — обязательное условие RF любой фазы (KNOWLEDGE.md D4).
8. **Артефакты на русском, идентификаторы и UI на английском.** Содержимое HL/TS/RES/RF — RU. Имена пакетов, классов, команды CLI, system prompt — EN (домен «учим английский», ученик видит EN-интерфейс).

## 7.1 Quality Contract (multi-phase guard)

Эти правила копируются в каждый Phase TS:
- Все секреты только через env var → `${...}` в `application.yml`.
- Никаких `@Autowired` на полях. Lombok `@RequiredArgsConstructor` приветствуется.
- Никакого `ddl-auto=update` — только Liquibase.
- Никаких добавлений `spring-ai`, `langchain4j`, `openai-java` SDK — пишем своё на `RestClient`.
- Никакого расширения scope «по дороге» (CLAUDE.md «No placeholders»). Tech debt → Observations в RF.
- Тесты persistence — на реальном SQLite (CLAUDE.md «integration с реальным SQLite (не моки)»).

### 7.2 Knowledge Citations

| # | Source | Item | How it applies |
|---|--------|------|----------------|
| 1 | [KNOWLEDGE.md §1 D3](../../KNOWLEDGE.md#1-карта-архитектуры) | Язык артефактов — русский | HL/TS/RES/RF/REVIEW пишутся на русском; код и UI — на английском (см. Principle 8) |
| 2 | [KNOWLEDGE.md §1 D4](../../KNOWLEDGE.md#1-карта-архитектуры) | Verify: `./mvnw clean install` | DoD §1 фиксирует это как обязательный шлюз каждой фазы |
| 3 | [conventions.md §6](../../.tfw/conventions.md#6-scope-budgets-per-phase) | Scope budgets (max_files=14, max_new=8, max_loc=1200) | Multi-phase разбивка — каждая фаза в budget'е |
| 4 | [conventions.md §14](../../.tfw/conventions.md#14-anti-patterns-prohibited) | TS without approved HL = anti-pattern | Coordinator stop'ит после approval HL, не пишет TS до согласования |
| 5 | [TECH_DEBT.md TD-1](../../TECH_DEBT.md) | Пустой `compose.yaml` | MVP запускается через `./mvnw spring-boot:run`, Docker Compose не трогаем |
| 6 | [CLAUDE.md Code Standards](../../CLAUDE.md) | Конструкторная инжекция, integration с реальным SQLite, секреты через env | Принципы 6, 4 в §7 + Quality Contract в §7.1 |
| 7 | [RES MENTOR-1](../MENTOR-1__tfw_init/RES__MENTOR-1__tfw_init.md) D2 | Префикс задач MENTOR | ID этой задачи — `MENTOR-2` |
| 8 | [RES MENTOR-2 iter1](research/iter1/RES.md) D-R1, D-R2, D-R3 | Архитектурные решения для Phase A/B/C — JdbcClient + Vanilla + Strict OpenAI | Phase TS пишутся опираясь на эти D-records, fallback'и документированы |
| 9 | [RES MENTOR-2 iter2](research/iter2/RES.md) D-R7..D-R13 | Production-детали Phase A — PK без autoIncrement, last_insert_rowid, FK pragma, file-based test DB, explicit starter-jdbc, concrete schema, 8-files grouping | Phase A TS использует эти решения 1:1 как input; D-A4..D-A8 = D-R7..D-R13 mapping |

## 8. Dependencies

| Dependency | Status |
|------------|--------|
| Spring Boot 4.0.6 starter parent | ✅ (в `pom.xml`) |
| `spring-boot-starter-liquibase` | ✅ |
| `spring-boot-starter-restclient` | ✅ |
| `org.xerial:sqlite-jdbc` (runtime) | ✅ |
| `spring-boot-starter-jdbc` (primary path C13/C14) — **добавляется явно в Phase A** (iter2 D-R9) | ⬜ — Phase A delivers (decision rule «explicit starter при неоднозначной транзитивности») |
| `spring-boot-starter-data-jpa` + `hibernate-community-dialects` (fallback C01/C02) | ⬜ — нужны только если Coordinator выберет JPA-fallback |
| OpenAI-compatible endpoint (cloud or local) для ручной проверки в Phase C | ⬜ — пользователь поднимает Ollama/LM Studio либо предоставляет OpenAI ключ |

## 9. Risks

| Risk | Probability | Impact | Mitigation |
|------|-------------|--------|------------|
| ~~Hibernate community SQLite dialect не работает на Spring Boot 4.0.6 / Hibernate 7~~ | ~~Medium~~ Low | ~~High~~ Medium | **Снижено iter1 D-R6**: dialect стабилен с Hibernate 6+. Релевантно только при выборе JPA-fallback (C01/C02). Primary path (C13/C14, JdbcClient) этот риск не несёт. |
| ~~OpenAI Chat Completions schema у локального провайдера (Ollama) отличается в edge-cases~~ | ~~Medium~~ Low | ~~Medium~~ Low | **Снижено iter1 H2 confirmed**: Ollama OpenAI-compat поддерживает Strict-схему включая `usage`/`finish_reason`. Если у локального провайдера `usage` отсутствует — fallback к Common subset тривиален. |
| ~~Spring Shell перетаскивает много dependencies / завязан на JLine с тонкостями TTY~~ | — | — | **Снят iter1 D-R2**: D2 решён в пользу Vanilla, Spring Shell не используется. |
| **🔬 Spring Data JDBC structurally incompatible со SQLite** (resolved-incompatibility, для трейс-целостности) | — (resolved) | — (eliminated) | iter1 D-R1: distribution не содержит SQLite dialect, app не стартует. Записано как «не предлагать в будущих задачах для SQLite-проектов» в RES iter1 FC6. |
| **🔬 Liquibase + SQLite + `autoIncrement="true"` = duplicate `AUTOINCREMENT` bug** | — (resolved by D-A4) | — (mitigated) | iter2 D-R7: Liquibase Issue #2362 + forum reports. Mitigation — drop `autoIncrement` attribute, использовать `INTEGER` rowid alias. FC8 в [RES iter2](research/iter2/RES.md). |
| **🔬 xerial sqlite-jdbc `getGeneratedKeys()` ненадёжен** | — (resolved by D-A5) | — (mitigated) | iter2 D-R10: xerial issue #996. Mitigation — `SELECT last_insert_rowid()` после INSERT. FC9 в RES iter2. |
| **🔬 `:memory:` SQLite per-connection в Hikari pool** | — (resolved by D-A7) | — (mitigated) | iter2 D-R11: каждая connection видит свою БД, тесты non-deterministic. Mitigation — file-based test DB. FC10 в RES iter2. |
| Длинная история превышает context window LLM (особенно у локальных моделей) | High | Low (для MVP) | Acknowledged limitation: MVP отправляет полную историю; truncation/summarization — отдельная задача |
| Включённый Spring Web MVC автоконфигурятся вопреки `web-application-type=none` (config drift) | Low | Medium | DoD §2 — явная проверка: при запуске не открывается 8080 |
| Утечка ключа в логи (`api_key` в DEBUG) | Medium | High | LoggingFilter / логировать только статусы; запретить логирование полного request body в Phase B TS |
| Cross-session context leak (запрос для сессии A содержит messages сессии B) | Low | High | Тест Phase C: создать 2 сессии, проверить что messages отбираются по `session_id` |

## 10. RESEARCH Case

### Blind Spots
- Spring Boot 4.0.6 — релиз свежий; неизвестно, какие community-зависимости (Hibernate SQLite dialect, JLine для Spring Shell) уже совместимы.
- OpenAI-compatible — насколько строго локальные провайдеры (Ollama, LM Studio) следуют схеме `chat/completions`. Возможны различия в полях `usage`, `finish_reason`, обработке `system` сообщений.
- CLI UX в Spring Boot — нет опыта в этом проекте. Spring Shell vs vanilla — trade-offs не очевидны.
- Token usage / context window для локальных моделей — нужно ли логировать `usage` в БД для будущей truncation-логики? (Phase A может предусмотреть колонки заранее.)

### Hypotheses

| # | Hypothesis | Status (iter1) |
|---|------------|----------------|
| H1 | Spring Data JPA + Hibernate community SQLite dialect — самый поддерживаемый ORM-стек для SQLite на Spring Boot 4.0.6; альтернатива Spring Data JDBC проще, но имеет ограничения по mapping коллекций | 🔁 **reframed** ([RES iter1](research/iter1/RES.md)). Spring Data JDBC structurally eliminated (нет SQLite dialect → app не стартует). Реальный выбор: JPA-стек vs **Plain `JdbcClient` (рекомендовано — C13)**. |
| H2 | Минимальная схема Chat Completions API (`model`, `messages[{role, content}]` → `choices[0].message.content`) работает идентично у OpenAI cloud, Ollama и LM Studio | ✅ **confirmed**. Common subset работает везде; Strict OpenAI superset тоже работает у Ollama-compat → выбираем Strict (D-R3) для pedagogical telemetry. |
| H3 | Vanilla `ApplicationRunner + Scanner + BufferedReader` достаточно для MVP CLI; Spring Shell даёт history/autocompletion ценой большой dependency и сложности тестирования | ✅ **confirmed**. Vanilla — единственный D2 survivor (D-R2). |

> **Filter applied:** H про prompt-engineering и token-management убраны — не меняют архитектуру MVP. H про безопасность ключа — не нужен research, решается стандартными практиками.
>
> **Iter2 note:** в iter2 новые гипотезы не открывались — итерация закрывала Open Threads из iter1 (SQLite Liquibase DDL specifics + spring-jdbc transitivity) и stress-тестировала рекомендации. Дополнительно вскрыты 2 production gotcha (xerial KeyHolder, `:memory:` SQLite per-connection), зафиксированы D-R10/D-R11 = D-A5/D-A7. Полный список iter2 решений: [RES iter2 §Decisions](research/iter2/RES.md).

### Risks of Not Researching
- **H1 пропущен:** Phase A может выбрать JPA, упереться в неработающий dialect, переделать всё на JDBC → +1 фаза переделок.
- **H2 пропущен:** Phase B построит DTO под OpenAI cloud, Ollama вернёт другой формат → DoF #4 в Phase C, переделка DTO.
- **H3 пропущен:** Выберем Spring Shell, потратим время на shell-конфигурацию вместо учебной цели; либо vanilla окажется недостаточным под конец Phase C.

### Proposed RESEARCH Focus

1. **Gather:**
   - Какие ORM-стартеры официально поддерживаются Spring Boot 4.0.6 для SQLite? Координаты `hibernate-community-dialects` (версия совместимая с Hibernate 7)?
   - Какова минимальная валидная схема запроса/ответа Chat Completions у OpenAI v1, Ollama v1 (`/v1/chat/completions`), LM Studio v1?
   - Какие фреймворки для interactive CLI существуют в Spring Boot 4 экосистеме (Spring Shell 3.x, Picocli, vanilla)?
2. **Extract:**
   - Configuration Space: ORM (JPA/DataJDBC/JdbcClient) × CLI (Shell/vanilla/Picocli) × LLM Schema (OpenAI strict / Ollama tolerant / common subset).
3. **Challenge:**
   - Какие комбинации несовместимы (например, Spring Shell + GraalVM native image — не наша задача)?
   - Какой common-subset Chat Completions работает на всех трёх провайдерах одновременно?
   - Достаточно ли testcontainers / embedded SQLite для integration-тестов или нужен файловый SQLite?

### Why Not Just...?

- **Why not Spring AI?** — спрятано вызов LLM API за абстракциями `ChatClient.prompt()`, теряется учебная цель «научиться вызывать LLM API». Принцип 1.
- **Why not LangChain4j?** — то же; плюс лишняя dependency на JVM-обёртку с собственными moduli (`langchain4j-open-ai`).
- **Why not REST API вместо CLI?** — пользователь явно выбрал CLI. Web MVC можно вернуть в будущей задаче.
- **Why not in-memory storage?** — теряется проверка «управления сессиями», основная учебная цель MVP.
- **Why not skip RESEARCH (одна фаза, всё сразу)?** — Spring Boot 4.0.6 свежий, риски в H1/H2/H3 реальны. Стоимость research (~1 итерация, ~2 часа) сильно меньше стоимости переделки фазы.

## 11. Strategic Insights (Planning)

| # | Insight | Category | Source |
|---|---------|----------|--------|
| S1 | Цель проекта — **учебная**: «научиться использовать LLM API и управлять сессиями обсуждений». Это не product-grade tutoring app. Любые feature creep (упражнения, оценка, прогресс) уводят от цели. | philosophy | User, формулировка задачи |
| S2 | «Системный промпт описывает тему **И** стиль» — это два независимых параметра, которые должны быть параметризуемы (per-session), иначе теряется проверка «использования системного промпта». | constraint | User, формулировка задачи |
| S3 | «OpenAI API можно использовать как облачную, так и локально запущенную LLM» — указывает на стандарт *протокола* (chat/completions schema). Реализация должна быть provider-agnostic через env vars, а не привязана к `api.openai.com`. | constraint | User, формулировка задачи |
| S4 | Пользователь выбрал CLI вместо HTTP API при наличии `spring-boot-starter-webmvc` в pom — значит фокус на учебной задаче (LLM + сессии), а не на веб-инфраструктуре. Web MVC оставляем «спящим» через `web-application-type=none`. | stakeholder | User, ответ на clarifying-вопрос (этот HL session) |
| S5 | Persistence через SQLite + Liquibase явно выбран (а не in-memory) — пользователь хочет реально продемонстрировать «управление сессиями» (history переживает рестарт). MVP без persistence провалит DoF #3. | stakeholder | User, ответ на clarifying-вопрос |
| S6 | Финальный артефакт — **ссылка на репозиторий**, отправляется на проверку. Значит README должен содержать quickstart, который преподаватель сможет повторить за 2-3 минуты, не имея доступа к коду автора. | stakeholder | User, формулировка задачи |
| S7 | Греенфилд-проект (только bootstrap class) — нет существующих ограничений архитектуры, но и нет готовой инфраструктуры. Каждое решение фиксируется впервые → высокая ценность RESEARCH перед Phase A. | context | Coordinator, чтение `pom.xml` и `src/` |
| S8 | После research D2 (CLI) фактически бинарный: Vanilla vs Spring Shell. Picocli — формальная триангуляция, не реальная альтернатива для long-running REPL. **Implication:** в будущих CLI-задачах не тратить research на Picocli если требование — interactive REPL. | convention | Researcher, [RES iter1](research/iter1/RES.md) E1 |
| S9 | Spring Data JDBC structurally incompatible со SQLite — finding, который никто из briefing-авторов не предполагал ([HL §10 H1 reframed](research/iter1/RES.md)). **Implication:** при выборе stack для нового SQLite-проекта **не предлагать Spring Data JDBC** — только JPA + community dialect ИЛИ Plain JdbcClient. Зафиксировано как FC6 (constraint) для tfw-knowledge консолидации. | constraint | Researcher, [RES iter1 D-R1](research/iter1/RES.md) |
| S10 | Liquibase + SQLite + `autoIncrement="true"` для PK = duplicate `AUTOINCREMENT AUTOINCREMENT` в generated SQL (Liquibase Issue #2362). **Implication:** в SQLite-проектах не использовать Liquibase generic `autoIncrement="true"` для PK — использовать `<column type="INTEGER">` + `<constraints primaryKey="true" nullable="false">`; SQLite автоматически сделает rowid alias. Зафиксировано как FC8 (constraint) для tfw-knowledge. | constraint | Researcher, [RES iter2 D-R7](research/iter2/RES.md) |
| S11 | xerial sqlite-jdbc `getGeneratedKeys()` исторически бросает `SQLFeatureNotSupportedException` (xerial issue #996). **Implication:** в SQLite-проектах с Spring `JdbcClient` — не использовать `KeyHolder`, использовать `SELECT last_insert_rowid()` после INSERT. Pedagogically clearer (Principle 1: явный код > магия). Зафиксировано как FC9. | constraint | Researcher, [RES iter2 D-R10](research/iter2/RES.md) |
| S12 | `:memory:` SQLite — **per-connection** database, в Hikari pool каждая connection видит свою БД (таблицы Liquibase в одной connection невидны в другой). **Implication:** integration-тесты с реальным SQLite (CLAUDE.md) ОБЯЗАТЕЛЬНО file-based DB, не `:memory:`. Зафиксировано как FC10. | constraint | Researcher, [RES iter2 D-R11](research/iter2/RES.md) |

---

*HL — MENTOR-2: LLM Mentor CLI MVP | 2026-05-10*
