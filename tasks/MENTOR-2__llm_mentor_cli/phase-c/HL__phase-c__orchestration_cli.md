# HL — MENTOR-2 / Phase C: Orchestration & CLI

> **Date**: 2026-05-10
> **Author**: Coordinator (AI)
> **Status**: 📝 HL_DRAFT — Awaiting review
> **Parent HL**: [HL MENTOR-2](../HL-MENTOR-2__llm_mentor_cli.md) §4 Phase C
> **Predecessor RFs**: [RF Phase A](../phase-a/RF__phase-a__persistence_foundation.md), [RF Phase B](../phase-b/RF__phase-b__llm_client.md)

---

## 1. Vision

Phase C связывает инфраструктурные блоки (базу данных из Phase A и LLM-клиент из Phase B) воедино через оркестрационные сервисы (`SessionService`, `ChatService`) и интерактивный CLI (`CliRunner`). Теперь приложение становится **завершённым ИИ-ментором**: пользователь запускает его в терминале, управляет сессиями (тема + стиль) с помощью команд (начинаются с `:`) и общается с LLM на естественном языке, при этом весь контекст сохраняется между перезапусками.

**Impact:**
- **Для пользователя:** готовый к использованию продукт, который выполняет свою главную учебную задачу (языковая практика с контекстом).
- **Демонстрабельность:** преподаватель проверяет готовое приложение за 2 минуты (Quickstart из README).
- **Архитектурная целостность:** чёткое разделение слоёв (CLI UI -> Services -> Persistence/LLM) без протекающих абстракций.

> «Теперь я могу создать сессию ":new Grammar", поговорить, закрыть приложение, открыть снова, сказать ":switch 1" и продолжить с того же места — ментор всё помнит».

## 2. Current State (As-Is)

| Компонент | State | Файлы |
|-----------|-------|-------|
| Persistence (Phase A) | ✅ Готово (SQLite, Liquibase, `SessionRepository`, `MessageRepository`) | `Session.java`, `Message.java`, `*Repository.java` |
| LLM-клиент (Phase B) | ✅ Готово (`OpenAiChatClient`, DTOs, fail-fast валидация) | `OpenAiChatClient.java`, `LlmProperties.java` |
| Orchestration | ❌ Отсутствует | — |
| CLI Runner | ❌ Отсутствует | `EnglishAiMentorApplication.java` просто завершается |
| README | Секции Стек, LLM provider, Task Board | `README.md` |

## 3. Target State (To-Be)

| Аспект | As-Is | To-Be |
|--------|-------|-------|
| `SessionService` | Нет | CRUD для сессий + создание первого system сообщения |
| `ChatService` | Нет | Оркестрация: загрузка контекста → LLM → сохранение ответа |
| `CliRunner` | Нет | `ApplicationRunner` с REPL (чтение stdin в цикле) |
| CLI команды | Нет | `:new`, `:list`, `:switch`, `:history`, `:delete`, `:help`, `:exit` |
| README | Без инструкции по CLI | Добавлен блок `Quickstart` с примером использования |

### 3.1 Result Visualization

**Outcome preview (поведение CLI):**

```text
$ export OPENAI_API_KEY=ollama OPENAI_BASE_URL=http://localhost:11434/v1 OPENAI_MODEL=llama3.1:8b
$ ./mvnw -q spring-boot:run

english-ai-mentor v0.0.1-SNAPSHOT
LLM: llama3.1:8b @ http://localhost:11434/v1
Type :help for commands.

> :new "Past Simple" --style "strict"
✔ Session #1 created. Topic: Past Simple. Style: strict.

> Hi, I want to practice!
[mentor] Hello! Let's practice Past Simple. Translate: "Я вчера ходил в магазин."

> I go to shop yesterday
[mentor] Almost! "Go" needs its past form "went". 

> :history
[system] You are an English mentor. Topic: Past Simple. Style: strict.
[user]   Hi, I want to practice!
[mentor] Hello! Let's practice Past Simple...
[user]   I go to shop yesterday
[mentor] Almost! "Go" needs its past form "went". 

> :exit
Bye. State saved.
```

### 3.2 Value Flow

```
USER INPUT (tty)
      │
      ▼
┌──────────────┐
│  CliRunner   │ ──(is :command?)──▶ Command Parser ──▶ SessionService (create/list/switch)
└──────────────┘                                                 │
      │                                                          ▼
  (is text)                                            SQLite (sessions table)
      │
      ▼
┌──────────────┐
│ ChatService  │ ── 1. Get Session & History ──▶ SQLite (messages table)
│              │ ── 2. Add User Message ───────▶ SQLite
│              │ ── 3. Call OpenAiChatClient ──▶ LLM API
│              │ ── 4. Save Asst Message ──────▶ SQLite
└──────────────┘
      │
      ▼
   CONSOLE (print mentor response)
```

## 4. Phases

Это последняя фаза проекта: Phase C.
- **Requires:** Phase A ✅ + Phase B ✅.
- **Blocks:** Полный релиз MVP (DONE).

### Deliverables

1. `SessionService` (Spring `@Service`) — управление сессиями.
2. `ChatService` (Spring `@Service`) — обработка диалога (извлечение истории, вызов LLM, сохранение сообщений).
3. `CliState` — хранение ID текущей активной сессии (in-memory).
4. `CliRunner` (реализует `ApplicationRunner`) — REPL loop, парсинг команд (через regex) и роутинг текстовых сообщений.
5. `SystemPromptTemplate` — статический генератор промпта на основе topic и style.
6. Обновление `README.md` (Quickstart).
7. E2E / Integration тест для сервисов или CLI (без реальных LLM-запросов, через mock).

## 5. Definition of Done (DoD)

- ✅ 1. `./mvnw clean install` проходит без ошибок.
- ✅ 2. Команды CLI (`:new`, `:list`, `:switch`, `:history`, `:delete`, `:help`, `:exit`) парсятся и работают корректно.
- ✅ 3. Сообщения сохраняются в БД в правильном порядке.
- ✅ 4. Ответ LLM корректно обрабатывается и выводится в консоль.
- ✅ 5. Контекст сессии (история) восстанавливается при запуске приложения и отправляется в LLM (при смене сессии контекст меняется).
- ✅ 6. `README.md` содержит Quickstart с инструкцией по запуску и командами.

## 6. Definition of Failure (DoF)

- ❌ 1. CLI зависает, падает с `NullPointerException` или блокирует выход при ошибках.
- ❌ 2. Кросс-сессионная утечка: сообщения из сессии 1 отправляются в контексте сессии 2.
- ❌ 3. Система забывает историю после перезапуска (не извлекает старые сообщения из БД).

## 7. Principles

1. **Vanilla Java CLI.** Никаких Spring Shell. Обычный `Scanner` или `BufferedReader` в бесконечном цикле.
2. **Clear Error Boundaries.** Ошибки (например, если нет сети или LLM недоступна) должны ловиться в `CliRunner` и выводиться юзеру понятным текстом (`[Error] LLM provider failed: ...`), без падения всего приложения (REPL должен продолжать работу).
3. **Stateless Services.** Сервисы (`SessionService`, `ChatService`) должны быть stateless. Текущее состояние (выбранная сессия) хранится в `CliState`.

## 8. Dependencies
| Dependency | Status |
|------------|--------|
| Phase A (Persistence) | ✅ |
| Phase B (LLM Client) | ✅ |

## 10. RESEARCH Case
**Research для этой фазы не требуется** (все технологические решения, включая отказ от Spring Shell в пользу Vanilla CLI, приняты в Master HL и iter1).

## 11. Strategic Insights (Planning)
| # | Insight | Category | Source |
|---|---------|----------|--------|
| S1 | Устойчивость REPL к ошибкам LLM критична. Если LLM вернёт 500 или timeout, CLI не должен падать с крашем процесса. Исключение ловится и выводится `[error] ...`, REPL ждёт следующий ввод. | philosophy | Master HL / TFW Coordinator |

---

## Вопросы для пользователя (Clarifying Questions)

1. **Выход из приложения (`:exit`):** Будем ли мы делать优雅ный выход (через `SpringApplication.exit(context)`) или для MVP достаточно простого `System.exit(0)` / выхода из метода `run()`? Выход из `run()` закроет процесс, если нет других фоновых потоков (Tomcat отключен).
2. **System Message:** При команде `:new` мы будем генерировать `SYSTEM` сообщение и сразу сохранять его в `MessageRepository` с `position = 0`? Это гарантирует, что история (History) будет содержать промпт. Одобряете этот подход?
3. **Синтаксис `:new`:** Ожидаемый синтаксис `:new "Topic" --style "Style"`. Нужен ли парсер с поддержкой кавычек (через `Matcher`), чтобы позволить пробелы в topic и style? (Например, `:new "Past Simple" --style "Be strict"`). Если да, я добавлю простой Regex в TS.

> Укажите ответы на эти вопросы, и я сформирую **TS (Technical Specification)**.
