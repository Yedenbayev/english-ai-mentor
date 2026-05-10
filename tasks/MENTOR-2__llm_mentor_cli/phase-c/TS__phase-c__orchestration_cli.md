# TS — MENTOR-2 / Phase C: Orchestration & CLI

> **Date**: 2026-05-10
> **Author**: Coordinator (AI)
> **Status**: 🟡 TS_DRAFT — Awaiting approval
> **Parent HL**: [HL MENTOR-2 Phase C](HL__phase-c__orchestration_cli.md)

---

## 1. Objective
Реализация интерактивного терминального интерфейса (CLI REPL) и сервисов оркестрации. Эта фаза интегрирует базу данных (Phase A) и LLM-клиент (Phase B) в готовый продукт: пользователь может управлять сессиями, менять контексты обучения и общаться с AI-ментором прямо в терминале.

## 2. Scope

### In Scope
- Создание `SessionService` для CRUD-операций над сессиями и их первоначальной настройки (system prompt).
- Создание `ChatService` для склеивания истории диалога, вызова LLM и сохранения ответов.
- Создание `CliRunner` (реализация `ApplicationRunner`), обеспечивающего бесконечный цикл чтения ввода.
- Парсинг команд: `:new`, `:list`, `:switch`, `:history`, `:delete`, `:help`, `:exit`.
- Обработка простых ошибок LLM (таймаут, отказ сети) без краша приложения.
- Написание секции Quickstart в `README.md`.

### Out of Scope
- Использование `Spring Shell` или `Picocli`.
- Поддержка стриминга ответов LLM (ожидаем ответ целиком).
- Корректное завершение контекста через `SpringApplication.exit` — выход из цикла `run()` достаточен (по решению из брифинга).

## 3. Principles Check

| # | Principle (from HL §7) | Enforced by | Gate |
|---|----------------------|-------------|------|
| P1 | Обучение > удобство | AC-1 | Используется Vanilla Java CLI (бесконечный цикл), без магии фреймворков. |
| P3 | Изоляция сессий | AC-5 | `ChatService` фильтрует историю строго по `activeSessionId`. |
| P4 | Persistence first | AC-3 | После `:exit` и перезапуска `:history` показывает старый диалог. |
| P5 | CLI без web | AC-1 | Tomcat не поднимается, порт не слушается (наследовано). |

## 4. Affected Files

| File | Action | Description |
|------|--------|------------|
| `SessionService.java` | CREATE | `@Service` для создания и управления сессиями. |
| `ChatService.java` | CREATE | `@Service` для проведения диалога с LLM. |
| `CliState.java` | CREATE | `@Component` (или просто класс) для хранения ID текущей сессии. |
| `CliRunner.java` | CREATE | `@Component implements ApplicationRunner` с REPL. |
| `SystemPromptTemplate.java` | CREATE | Утилитный класс/компонент генерации системного сообщения. |
| `README.md` | MODIFY | Добавление секции Quickstart. |
| Тесты (Unit/Integration) | CREATE | Тесты сервисов и парсера команд (мин. 2-3 класса). |

**Budget:** 6 new files, 1 modification. Defaults: max 14 files, max 8 new, max 1200 LOC. ✅

## 5. Acceptance Criteria

### AC-1: CLI REPL и базовая навигация
Приложение должно запускаться и ждать ввода пользователя в консоли (`> `). Команда `:help` выводит список команд. Команда `:exit` выходит из цикла и завершает программу. Неизвестные команды выводят предупреждение, но не роняют приложение.
- [ ] Бесконечный цикл чтения `System.in`.
- [ ] Обработка `:help`, `:exit` и fallback для неизвестных команд.
Gate: Ручной запуск и проверка ввода.

### AC-2: Парсинг и создание сессий (`:new`) [depends: AC-1]
Команда `:new "Topic" --style "Style"` создаёт новую сессию и делает её активной. Сразу после создания в `MessageRepository` записывается сообщение с `role=SYSTEM` и `position=0`.
- [ ] Парсинг с использованием регулярного выражения, поддерживающего кавычки и пробелы внутри них.
- [ ] Сохранение `Session` и системного `Message` в одной транзакции (или последовательно).
Gate: Unit-тест парсера + проверка в БД.

### AC-3: Управление сессиями (`:list`, `:switch`, `:delete`, `:history`) [depends: AC-2]
Пользователь может смотреть список сессий, переключаться между ними, смотреть историю и удалять их.
- [ ] `:list` выводит список с ID и Topic.
- [ ] `:switch <id>` меняет активную сессию в `CliState`.
- [ ] `:history` выводит системное сообщение и все сообщения диалога.
- [ ] `:delete <id>` удаляет сессию и её сообщения из БД (или `SessionService` вызывает нужные репозитории).
Gate: E2E тест или интеграционный тест `SessionService`.

### AC-4: Интеграция с LLM (Chat) [depends: AC-3]
Любой ввод, не начинающийся с `:`, считается сообщением текущей активной сессии.
- [ ] Сохранение сообщения пользователя (`USER`).
- [ ] Формирование списка всех сообщений сессии и отправка в `OpenAiChatClient`.
- [ ] Сохранение ответа (`ASSISTANT`) в БД и вывод в консоль.
Gate: Тест `ChatService` с Mock-клиентом LLM.

### AC-5: Изоляция и устойчивость к ошибкам [depends: AC-4]
При ошибке вызова LLM (отсутствие интернета, таймаут, неверный ключ) REPL не должен падать.
- [ ] Ошибки `LlmException` перехватываются в `CliRunner` и выводятся красным (или просто с пометкой `[Error]`).
- [ ] Запрос в LLM отправляется только с сообщениями текущей `activeSessionId`.
Gate: Тест, где LLM бросает `LlmException`, подтверждающий, что цикл REPL не прерывается.

### AC-6: Документация (Quickstart)
В `README.md` должна быть добавлена секция `Quickstart` с инструкцией запуска.
- [ ] Шаги установки env-переменных и команды запуска.
- [ ] Пример диалога.
Gate: Чтение `README.md`.

## 6. Technical Guidance

- **Парсинг команды `:new`:** Можно использовать `Pattern.compile("^:new\\s+\"([^\"]+)\"\\s+--style\\s+\"([^\"]+)\"")`. Если команда не матчится, показать пользователю Usage: `Usage: :new "Topic" --style "Style"`.
- **System Message:** Для генерации `SYSTEM` сообщения можно использовать паттерн: `"You are an English mentor. Topic: %s. Style: %s."`.
- **Нумерация сообщений (position):** При сохранении нового сообщения используйте `long nextPos = messageRepository.countBySessionId(sessionId)`. Тогда System=0, User=1, Assistant=2 и т.д.
- **Ошибки:** Если пользователь ввёл текст, но сессия не выбрана (`activeSessionId == null`), нужно сообщить: `Please create or select a session first.`

## 7. Definition of Failure

- ❌ Падение процесса (`Crash`) при вводе некорректного синтаксиса или при получении ошибки от LLM (кроме ошибки валидации конфига при старте).
- ❌ Сохранение сообщений в БД без привязки к корректному `session_id`.

## 8. Phase Risks

| Risk | Mitigation |
|------|------------|
| Блокирующий `Scanner` конфликтует со Spring-инфраструктурой. | Запускать его в `ApplicationRunner.run`, который выполняется после подъёма всего контекста. |
| Ошибка регулярного выражения при вводе нестандартных кавычек. | Рекомендация в `Usage` использовать прямые кавычки `""`. |

## 9. Cross-Phase Modifications

| File | Also modified in | Coordination note |
|------|-----------------|-------------------|
| `README.md` | Phase B | Добавление секции Quickstart не должно удалить `LLM provider`. |

---

*TS — MENTOR-2 / Phase C: Orchestration & CLI | 2026-05-10*
