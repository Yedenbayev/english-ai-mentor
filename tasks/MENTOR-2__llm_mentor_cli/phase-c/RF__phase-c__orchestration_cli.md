# RF — MENTOR-2 / Phase C: Orchestration & CLI

> **Date**: 2026-05-10
> **Author**: Executor (AI)
> **Status**: 🟢 RF — Complete
> **Parent HL**: [HL MENTOR-2 Phase C](HL__phase-c__orchestration_cli.md)
> **TS**: [TS Phase C](TS__phase-c__orchestration_cli.md)

---

## 1. What Was Done

### New Files
| File | Description |
|------|------------|
| `src/main/java/kz/mentor/englishaimentor/service/SessionService.java` | Оркестрация CRUD сессий и генерация `SYSTEM` сообщения при `:new`. |
| `src/main/java/kz/mentor/englishaimentor/service/ChatService.java` | Оркестрация диалога: сбор истории, вызов `OpenAiChatClient`, сохранение ответов. |
| `src/main/java/kz/mentor/englishaimentor/cli/SystemPromptTemplate.java` | Утилитный класс для генерации системного промпта. |
| `src/main/java/kz/mentor/englishaimentor/cli/CliState.java` | In-memory хранилище состояния (`activeSessionId`). |
| `src/main/java/kz/mentor/englishaimentor/cli/CliRunner.java` | `ApplicationRunner` REPL цикл (бесконечное чтение stdin, парсинг команд). |
| `src/test/java/kz/mentor/englishaimentor/cli/SystemPromptTemplateTest.java` | Unit-тесты для генерации промпта. |
| `src/test/java/kz/mentor/englishaimentor/cli/CliRunnerTest.java` | Unit-тесты для парсинга команд и управления REPL. |
| `src/test/java/kz/mentor/englishaimentor/service/ChatServiceTest.java` | Unit-тесты для `ChatService` (включая проверку позиции сообщений). |
| `src/test/java/kz/mentor/englishaimentor/service/SessionServiceTest.java` | Unit-тесты для `SessionService`. |

### Modified Files
| File | Changes |
|------|---------|
| `README.md` | Добавлена секция `Quickstart`. |
| `src/test/java/kz/mentor/englishaimentor/session/SessionRepositoryIntegrationTest.java` | Добавлен `@TestPropertySource(properties = "app.cli.enabled=false")` для отключения блокирующего CLI в тестах. |
| `src/test/java/kz/mentor/englishaimentor/session/MessageRepositoryIntegrationTest.java` | То же самое. |
| `src/test/java/kz/mentor/englishaimentor/EnglishAiMentorApplicationTests.java` | То же самое. |
| `src/test/java/kz/mentor/englishaimentor/llm/OpenAiChatClientTest.java` | То же самое. |

## 2. Key Decisions

1. **Изоляция CLI в интеграционных тестах**: `ApplicationRunner` по умолчанию стартует во всех `@SpringBootTest`, что вешало бы CI/CD тесты в бесконечном цикле `Scanner.nextLine()`. Добавлена аннотация `@Profile("!test")` и флаг `app.cli.enabled=false` для полного отключения этого поведения при тестовом прогоне.
2. **Ослабление Regex (из ONB)**: Команда `:new` теперь поддерживает опциональные кавычки. Регулярное выражение `Pattern.compile("^:new\\s+\"?([^\"]+?)\"?\\s+--style\\s+\"?([^\"]+?)\"?$")` успешно парсит как `:new "Topic" --style "style"`, так и `:new Topic --style strict`.
3. **Генерация позиции (Positioning)**: `ChatService` запрашивает `countBySessionId` перед добавлением сообщений, обеспечивая строгую монотонную нумерацию `SYSTEM=0`, `USER=1`, `ASSISTANT=2`...

## 3. Acceptance Criteria

- [x] **AC-1**: CLI REPL и базовая навигация.
- [x] **AC-2**: Парсинг и создание сессий (`:new`).
- [x] **AC-3**: Управление сессиями (`:list`, `:switch`, `:delete`, `:history`).
- [x] **AC-4**: Интеграция с LLM (Chat).
- [x] **AC-5**: Изоляция и устойчивость к ошибкам (LLMExceptions корректно ловятся и выводятся как `[Error]`).
- [x] **AC-6**: Документация (Quickstart) добавлена в README.

## 4. Verification

- Tests (`./mvnw clean install` with JAVA_HOME=Java21): **BUILD SUCCESS** (Все тесты, включая `CliRunnerTest` с Mocking System.in, проходят).
- Lint / Verify: Проверка качества кода: Lombok конструкторы, отсутствие автовайринга полей.

## 5. Observations (out-of-scope, not modified)

| # | File | Line(s) | Type | Description |
|---|------|---------|------|-------------|
| 1 | `Application` | 1 | `ux` | При первом запуске Liquibase пишет логи инициализации прямо в CLI перед выводом приветствия `english-ai-mentor`. В будущем стоит настроить уровень логирования Spring Boot на `WARN` в `application.yml`, чтобы REPL выглядел чище. |

## 6. Fact Candidates

| # | Category | Candidate | Source | Confidence |
|---|----------|-----------|--------|------------|
| 1 | architecture | Приложение тестируется через `@SpringBootTest`, который автоматически запускает `ApplicationRunner`. CLI-бины должны явно исключаться через `@Profile("!test")` или properties, иначе тесты зависают. | Executor (опыт отладки) | High |

## 7. Strategic Insights (Execution)

| # | Insight | Category | Source |
|---|---------|----------|--------|
| S1 | Взаимодействие с пользователем показало, что строгие кавычки для CLI-команд неудобны — лучше использовать Relaxed Regex парсинг. | ui | User (утверждение релаксации в ONB) |

## 8. Diagrams

```mermaid
sequenceDiagram
    participant User as Terminal (User)
    participant CLI as CliRunner
    participant Chat as ChatService
    participant DB as SQLite
    participant LLM as OpenAiChatClient

    User->>CLI: "Hello mentor"
    CLI->>Chat: processUserMessage(sessionId, content)
    Chat->>DB: count messages (N)
    Chat->>DB: save UserMessage (pos=N)
    Chat->>DB: fetch History
    DB-->>Chat: List<Message> (System + User)
    Chat->>LLM: chat(chatMessages)
    LLM-->>Chat: "Hi there!"
    Chat->>DB: save AssistantMessage (pos=N+1)
    Chat-->>CLI: "Hi there!"
    CLI-->>User: [mentor] Hi there!
```

---

*RF — MENTOR-2 / Phase C: Orchestration & CLI | 2026-05-10*
