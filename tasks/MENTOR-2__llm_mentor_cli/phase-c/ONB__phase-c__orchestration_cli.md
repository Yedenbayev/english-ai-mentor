# ONB — MENTOR-2 / Phase C: Orchestration & CLI

> **Date**: 2026-05-10
> **Author**: Executor (AI)
> **Status**: 🟠 ONB — Awaiting answers
> **Parent HL**: [HL MENTOR-2 Phase C](HL__phase-c__orchestration_cli.md)
> **TS**: [TS Phase C](TS__phase-c__orchestration_cli.md)

---

## 1. Understanding
В этой фазе (Phase C) разрабатываются сервисы оркестрации (`SessionService`, `ChatService`) и интерактивный REPL (`CliRunner`), который интегрирует слой хранения (SQLite) и LLM-клиент (OpenAI-compatible) в законченный продукт. 

## 2. Entry Points
- Новые сервисы: `kz.mentor.englishaimentor.cli.*` (или `service.*`, `cli.*`).
- Фабрика CLI: `CliRunner` (`ApplicationRunner`).
- Репозитории из Phase A: `SessionRepository`, `MessageRepository`.
- LLM-клиент из Phase B: `OpenAiChatClient`.
- `README.md` для Quickstart.

## 3. Questions (blocking — cannot proceed without answers)

| # | Question | Answer |
|---|----------|--------|
| 1 | **Синтаксис команды `:new`**: TS описывает парсинг с обязательными кавычками для обоих параметров: `:new "Topic" --style "Style"`. Если пользователь забудет кавычки (`:new Topic --style strict`), парсер откажет. Разрешаем ли мы опциональные кавычки для простых слов без пробелов (релаксация Regex), или строго следуем TS и требуем кавычки всегда (с подсказкой Usage)? | |
| 2 | **Префикс вывода**: В HL Visualization показан вывод с префиксами: `[mentor] ` для LLM и `[system]/[user]` для истории. Нужно ли хардкодить этот префикс при каждом выводе сообщений в `System.out`? | |

## 4. Recommendations (suggestions, not blocking)
1. **Тестируемость `CliRunner`**: Чтобы `CliRunner` (цикл `Scanner`) можно было легко протестировать (Unit Test, Mocking `System.in`), я добавлю в него конструктор, принимающий `InputStream` и `PrintStream` (с дефолтом на `System.in` / `System.out` в production-бине). Это спасёт тесты от зависания.
2. **Пакетирование**: Предлагаю создать пакеты `kz.mentor.englishaimentor.service` (для `SessionService`, `ChatService`) и `kz.mentor.englishaimentor.cli` (для `CliRunner`, `CliState`).

## 5. Risks Found (edge cases, potential issues not in TS)
1. Отсутствует обработка пустых сообщений (когда пользователь просто нажал Enter). Нужно игнорировать пустые строки в REPL, чтобы не отправлять LLM пустые запросы.

## 6. Inconsistencies with Code (spec vs reality)
1. В TS упомянуто сохранение сообщения через `nextPos = messageRepository.countBySessionId(sessionId)`. Это работает корректно, так как `count` всегда возвращает N сообщений (позиции 0..N-1), и новое сообщение получит `position = N`. Inconsistency нет, подтверждаю корректность.

## 7. Knowledge Citations

| # | HL §7.2 ref | Read? | Applied / N/A | Notes |
|---|-------------|-------|---------------|-------|
| 1 | No applicable knowledge items in Phase C HL | ✅ | N/A | Фаза C не имеет специфичной таблицы §7.2 в HL, но я ознакомился с Master HL §11 S1 (Устойчивость REPL к ошибкам). |

---

*ONB — MENTOR-2 / Phase C: Orchestration & CLI | 2026-05-10*
