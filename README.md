# english-ai-mentor

> AI-репетитор английского языка для самообучения.
> Персональный наставник: упражнения, обратная связь, отслеживание прогресса.

## Стек

- **Backend:** Spring Boot 4.0.6 (Java 21), Spring Web MVC, Spring REST Client
- **Persistence:** Liquibase + SQLite (dev), Spring Data
- **Build:** Maven (через `./mvnw`)
- **Контейнеризация:** Docker Compose (`compose.yaml`)
- **Lombok** для бойлерплейта

## Команды

| Цель | Команда |
|------|---------|
| Собрать + тесты | `./mvnw clean install` |
| Только тесты | `./mvnw test` |
| Запуск приложения | `./mvnw spring-boot:run` |

## Quickstart (с нуля, шаг за шагом)

### Шаг 1. Установи Java 21

Проверь версию:

```bash
java -version
```

Если версия не `21.x` (например, `1.8.0_…` или `11.x`) — установи Java 21:

**Ubuntu / Debian:**
```bash
sudo apt update
sudo apt install -y openjdk-21-jdk
```

**macOS (Homebrew):**
```bash
brew install openjdk@21
```

Если на машине несколько JDK и `java -version` всё равно показывает старую — укажи Java 21 явно для текущей сессии:

```bash
# Ubuntu
export JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64
export PATH=$JAVA_HOME/bin:$PATH

# macOS
export JAVA_HOME=$(/usr/libexec/java_home -v 21)
export PATH=$JAVA_HOME/bin:$PATH
```

Чтобы не повторять — добавь эти две строки в `~/.bashrc` (или `~/.zshrc`).

### Шаг 2. Перейди в корень проекта

```bash
cd /путь/к/english-ai-mentor
```

Проверь, что `mvnw` есть и исполняемый:

```bash
ls -l mvnw
chmod +x mvnw   # если нет прав на запуск
```

### Шаг 3. Создай папку для базы данных

SQLite не создаёт каталоги сам — папку `data/` нужно завести вручную **один раз**:

```bash
mkdir -p data
```

База `data/mentor.db` появится внутри сама при первом запуске (Liquibase прогонит миграции).

### Шаг 4. Настрой LLM-провайдера

Приложение работает с любым **OpenAI-совместимым** endpoint. Нужно задать 3 переменные окружения. **Без всех трёх приложение не запустится** (намеренная защита от случайного старта без модели).

Выбери один из вариантов и выполни команды в терминале:

**A. OpenAI (платный, в облаке):**
```bash
export OPENAI_BASE_URL=https://api.openai.com/v1
export OPENAI_API_KEY=sk-твой-ключ
export OPENAI_MODEL=gpt-4o-mini
```
Ключ получи на https://platform.openai.com/api-keys.

**B. Ollama (бесплатно, локально):**

Установи Ollama: https://ollama.com/download. Запусти модель один раз, чтобы она скачалась:
```bash
ollama pull llama3.1:8b
ollama serve   # обычно запускается автоматически как демон
```
Затем:
```bash
export OPENAI_BASE_URL=http://localhost:11434/v1
export OPENAI_API_KEY=ollama
export OPENAI_MODEL=llama3.1:8b
```

**C. LM Studio (бесплатно, локально, с GUI):**

Скачай https://lmstudio.ai, в нём выбери модель и включи Local Server (вкладка «Developer» → «Start Server»). Затем:
```bash
export OPENAI_BASE_URL=http://localhost:1234/v1
export OPENAI_API_KEY=lm-studio
export OPENAI_MODEL=имя-модели-из-LM-Studio
```

> Никогда не коммить реальный `OPENAI_API_KEY` в код. Все секреты — только через окружение.

Опционально: таймауты в миллисекундах — `LLM_CONNECT_TIMEOUT_MS` (по умолчанию `10000`), `LLM_READ_TIMEOUT_MS` (по умолчанию `60000`). Если ответ модели режется — увеличь read-timeout.

### Шаг 5. Запусти приложение

```bash
./mvnw spring-boot:run
```

Первый запуск качает зависимости (несколько минут). Когда увидишь:
```
english-ai-mentor v0.0.1-SNAPSHOT
Type :help for commands.

>
```
— приложение готово.

### Шаг 6. Создай первую сессию

Введи в REPL:

```text
> :new "Past Simple" --style "Be strict and correct every mistake"
```

Стиль **необязателен**, можно просто:

```text
> :new "Past Simple"
```

Ментор сам поздоровается и предложит первое упражнение (текст приходит **в стриме**, по словам).

### Шаг 7. Общайся

Просто пиши сообщения — без `:` в начале:

```text
> I goed to the store yesterday
[mentor] Маленькая ошибка: глагол "go" неправильный, в Past Simple — "went".
         Попробуй ещё раз: "I went to the store yesterday." …
```

Полезные команды (полный список — `:help`):

| Команда | Что делает |
|---------|------------|
| `:help` | Показать список команд |
| `:list` | Все сессии (активная отмечена `*`) |
| `:switch <id>` | Переключиться на сессию по id |
| `:history` | История текущей сессии |
| `:delete <id>` | Удалить сессию |
| `:exit` | Выйти, состояние сохранится в `data/mentor.db` |

## Troubleshooting

**`Unable to open the database file` при старте**
Папки `data/` нет. Создай: `mkdir -p data`. Запускай приложение из корня проекта (путь к БД относительный — `./data/mentor.db`). Если хочешь запускать из другого места — задай абсолютный путь:
```bash
export SQLITE_DB_PATH=/абсолютный/путь/к/data/mentor.db
```

**`UnsupportedClassVersionError` или `class file version 61.0` / `65.0`**
Запущена не Java 21. Проверь `java -version` и см. шаг 1 выше — задай `JAVA_HOME`.

**`app.llm.base-url must not be null` при старте**
Не выставлены переменные окружения LLM-провайдера. См. шаг 4. Учти: `export` действует только в текущей сессии терминала — если открыл новый, нужно повторить (или прописать в `~/.bashrc`).

**Ментор ничего не отвечает или ошибка `LLM provider failed: NETWORK`**
- Для Ollama / LM Studio проверь, что локальный сервер реально запущен: `curl http://localhost:11434/v1/models` (Ollama) или `http://localhost:1234/v1/models` (LM Studio).
- Для OpenAI cloud — проверь ключ и наличие интернета.

**Хочу сбросить базу**
Останови приложение и удали файл:
```bash
rm data/mentor.db
```
При следующем запуске Liquibase создаст пустую БД заново.

## Методология: Trace-First Workflow (TFW)

Этот проект использует **TFW {version 0.8.7}** — методологию, при которой решения, обоснования и знания фиксируются как побочный продукт работы. Любой агент (человек или AI) читает трейсы и продолжает с последней контрольной точки.

- Философия: [`.tfw/README.md`](.tfw/README.md)
- Конвенции: [`.tfw/conventions.md`](.tfw/conventions.md)
- Глоссарий: [`.tfw/glossary.md`](.tfw/glossary.md)
- Конфиг проекта: [`.tfw/project_config.yaml`](.tfw/project_config.yaml)
- Роль агента: [`AGENTS.md`](AGENTS.md)
- Знания: [`KNOWLEDGE.md`](KNOWLEDGE.md)
- Технический долг: [`TECH_DEBT.md`](TECH_DEBT.md)

### Slash-команды (Claude Code)

| Команда | Назначение |
|---------|------------|
| `/tfw-plan` | Запуск задачи: HL → research → TS |
| `/tfw-research` | Структурированное исследование |
| `/tfw-handoff` | Исполнение: ONB → develop → RF |
| `/tfw-review` | Ревью RF против чек-листа |
| `/tfw-resume` | Продолжить прерванную работу |
| `/tfw-docs` | Обновить KNOWLEDGE.md / TECH_DEBT.md |
| `/tfw-knowledge` | Консолидация фактов |
| `/tfw-task` | Полный цикл (plan + handoff) |
| `/tfw-release` | Версия + CHANGELOG |
| `/tfw-update` | Обновить TFW из upstream |

---

## Task Board

| ID | Task | Status | HL | TS | ONB | RF | REV |
|----|------|--------|----|----|-----|----|-----|
| [MENTOR-1](tasks/MENTOR-1__tfw_init/) | TFW Init | ✅ DONE | — | — | — | [✅](tasks/MENTOR-1__tfw_init/RF__MENTOR-1__tfw_init.md) | — |
| [MENTOR-2](tasks/MENTOR-2__llm_mentor_cli/) | LLM Mentor CLI MVP (Phase A, B, C done) | ✅ DONE | [✅](tasks/MENTOR-2__llm_mentor_cli/HL-MENTOR-2__llm_mentor_cli.md) | [✅](tasks/MENTOR-2__llm_mentor_cli/phase-a/TS__phase-a__persistence_foundation.md) | [✅](tasks/MENTOR-2__llm_mentor_cli/phase-a/ONB__phase-a__persistence_foundation.md) | [✅](tasks/MENTOR-2__llm_mentor_cli/phase-a/RF__phase-a__persistence_foundation.md) | [✅ APPROVE](tasks/MENTOR-2__llm_mentor_cli/phase-a/REVIEW__phase-a__persistence_foundation.md) |
| [MENTOR-2 / Phase B](tasks/MENTOR-2__llm_mentor_cli/phase-b/) | LLM Client (DTO + RestClient + LlmProperties) | 📚 KNW | [✅](tasks/MENTOR-2__llm_mentor_cli/phase-b/HL__phase-b__llm_client.md) | [✅](tasks/MENTOR-2__llm_mentor_cli/phase-b/TS__phase-b__llm_client.md) | [✅](tasks/MENTOR-2__llm_mentor_cli/phase-b/ONB__phase-b__llm_client.md) | [✅](tasks/MENTOR-2__llm_mentor_cli/phase-b/RF__phase-b__llm_client.md) | — |
| [MENTOR-2 / Phase C](tasks/MENTOR-2__llm_mentor_cli/phase-c/) | Orchestration & CLI | 📚 KNW | [✅](tasks/MENTOR-2__llm_mentor_cli/phase-c/HL__phase-c__orchestration_cli.md) | [✅](tasks/MENTOR-2__llm_mentor_cli/phase-c/TS__phase-c__orchestration_cli.md) | [✅](tasks/MENTOR-2__llm_mentor_cli/phase-c/ONB__phase-c__orchestration_cli.md) | [✅](tasks/MENTOR-2__llm_mentor_cli/phase-c/RF__phase-c__orchestration_cli.md) | [✅ APPROVE](tasks/MENTOR-2__llm_mentor_cli/phase-c/REVIEW__phase-c__orchestration_cli.md) |

> Statuses: ⬜ TODO → 📝 HL_DRAFT → 🔬 RES → 🟡 TS_DRAFT → 🟠 ONB → 🟢 RF → 🔍 REV → 📚 KNW → ✅ DONE | ❌ BLOCKED
