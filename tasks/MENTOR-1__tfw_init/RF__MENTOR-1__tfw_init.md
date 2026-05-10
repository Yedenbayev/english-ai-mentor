# RF — MENTOR-1: TFW Init

> **Date**: 2026-05-10
> **Author**: Coordinator (Claude Code)
> **Status**: 🟢 RF — Complete
> **Parent HL**: — (init-задача, без HL)
> **TS**: — (init-задача, без TS)
> **RES**: [RES MENTOR-1](RES__MENTOR-1__tfw_init.md)

---

## 1. What Was Done

### New Files

| File | Description |
|------|------------|
| `.tfw/` | Каноничные файлы фреймворка (скопированы из upstream `trace-first-starter`) |
| `.tfw/project_config.yaml` | Конфиг проекта: `task_prefix=MENTOR`, `content_language=ru`, `build.verify=./mvnw clean install` |
| `.tfw/knowledge_state.yaml` | Чистое состояние knowledge gate (перезаписан upstream-вариант — anti-pattern из `init.md` обойдён) |
| `.claude/commands/tfw-*.md` | 12 slash-команд (plan, research, handoff, review, resume, docs, knowledge, task, release, init, update, config) |
| `AGENTS.md` | Роль и поведение AI-агента, project-specific notes |
| `KNOWLEDGE.md` | Индекс архитектуры, решений и эволюции (стартовое состояние) |
| `TECH_DEBT.md` | Регистр тех. долга — TD-1: пустой `compose.yaml` |
| `CLAUDE.md` | Правила Claude Code: identity, mandatory rules, slash-команды, code standards |
| `README.md` | Обзор проекта + Task Board (MENTOR-1) |
| `.user_preferences.md` | Личные настройки пользователя (в .gitignore) |
| `tasks/MENTOR-1__tfw_init/RES__MENTOR-1__tfw_init.md` | Research-артефакт |
| `tasks/MENTOR-1__tfw_init/RF__MENTOR-1__tfw_init.md` | Этот файл |
| `knowledge/` | Пустая директория для будущих topic-файлов |

### Modified Files

| File | Changes |
|------|---------|
| `.gitignore` | Добавлены `.user_preferences.md` и `.claude/settings.local.json` в раздел `### TFW personal ###` |

## 2. Key Decisions

1. **Префикс `MENTOR`** — выбран пользователем; совпадает с groupId `kz.mentor`, читается осмысленно.
2. **`content_language: ru`** — артефакты на русском по выбору пользователя; имена статусов/тегов остаются на английском.
3. **`build.verify: ./mvnw clean install`** — Maven Wrapper уже в репозитории, полный билд + тесты.
4. **RES без HL/TS** — init — setup-задача, а не feature; HL/TS избыточны.
5. **Чистый `knowledge_state.yaml`** — overwrite upstream-варианта (там был `last_consolidation_seq: 43`), иначе knowledge gate сразу бы сломался.
6. **Tutorial-режим включён** — пользователь впервые с TFW; пояснения встроены прямо в ответы.
7. **`.user_preferences.md` + .gitignore** — личные настройки не коммитятся.

## 3. Acceptance Criteria (init checklist)

- [x] `.tfw/` директория с core-файлами
- [x] `.tfw/project_config.yaml` с корректными значениями (`task_prefix=MENTOR`, `content_language=ru`, `build.verify=./mvnw clean install`)
- [x] Adapter (Claude Code) на месте: `CLAUDE.md` + `.claude/commands/tfw-*.md`
- [x] Slash-команды скопированы: `tfw-plan.md`, `tfw-handoff.md`, `tfw-review.md`, `tfw-resume.md`, `tfw-docs.md`, `tfw-knowledge.md`, `tfw-research.md`, `tfw-task.md`, `tfw-release.md`, `tfw-init.md`, `tfw-update.md`, `tfw-config.md`
- [x] Корневые файлы: `README.md` (с Task Board), `AGENTS.md`, `KNOWLEDGE.md`, `TECH_DEBT.md`
- [x] `tasks/MENTOR-1__tfw_init/` создан
- [x] MENTOR-1 имеет RES от research-сессии
- [x] `.tfw/VERSION` (`0.8.7`) совпадает с `tfw.version` в `project_config.yaml`
- [x] `knowledge_state.yaml` очищен (не унаследован из upstream)
- [x] `.user_preferences.md` создан и добавлен в `.gitignore`

## 4. Verification

- **Lint:** `./mvnw -q -DskipTests compile` — _не запускался в рамках init_; проект — чистый starter, изменений в Java-коде не было.
- **Tests:** `./mvnw test` — _не запускался_; init не трогал Java-код, только методологические файлы.
- **Verify:** `./mvnw clean install` — _не запускался_; рекомендуется выполнить пользователем как sanity-check, но это не часть init AC.
- **Структурная верификация (вручную):** все файлы из чек-листа созданы, путь и содержимое подтверждены через `Bash ls` + `Read`.

## 5. Observations (out-of-scope, not modified)

| # | File | Line(s) | Type | Description |
|---|------|---------|------|-------------|
| 1 | `compose.yaml` | 1 | tech-debt | `services: { }` — пусто; зафиксировано как TD-1 в `TECH_DEBT.md` |
| 2 | `src/main/resources/db/changelog/` | — | missing | Папка существует, но Liquibase-миграций нет — норма для greenfield |
| 3 | `HELP.md` | — | doc | Сгенерирован Spring Initializr; в `.gitignore` уже добавлен |

## 6. Fact Candidates

| # | Category | Candidate | Source | Confidence |
|---|----------|-----------|--------|------------|
| 1 | conv | `task_prefix=MENTOR`, `content_language=ru` для проекта english-ai-mentor | User interview, `RF MENTOR-1` D2-D3 | High |
| 2 | conv | Verify-команда — `./mvnw clean install` | User interview, `RF MENTOR-1` D4 | High |
| 3 | tool | Adapter — Claude Code (`.claude/commands/`) | User interview, `RF MENTOR-1` D5 | High |
| 4 | domain | Цель продукта — AI-репетитор английского для самообучения | User interview, `RF MENTOR-1` | High |

## 7. Strategic Insights (Execution)

| # | Insight | Category | Source |
|---|---------|----------|--------|
| S1 | Greenfield Spring Boot стартер с REST Client → ожидается интеграция с внешним LLM (Anthropic / OpenAI) в будущей задаче. Liquibase + SQLite (dev) подсказывают, что доменная модель (упражнения, прогресс) ещё впереди — естественные первые feature-задачи MENTOR-2/3 | architecture | User, init interview + project state |

## 8. Diagrams

```
english-ai-mentor (после MENTOR-1)
│
├── .tfw/                 ← фреймворк (canonical)
│   ├── project_config.yaml
│   ├── knowledge_state.yaml (clean)
│   ├── conventions.md, glossary.md, README.md
│   ├── templates/, workflows/, adapters/
│   └── VERSION (0.8.7)
│
├── .claude/
│   └── commands/         ← 12 slash-команд /tfw-*
│
├── корень/
│   ├── README.md         ← Task Board
│   ├── AGENTS.md         ← роль агента
│   ├── CLAUDE.md         ← правила Claude Code
│   ├── KNOWLEDGE.md      ← индекс знаний
│   ├── TECH_DEBT.md      ← TD-1
│   └── .user_preferences.md (gitignored)
│
└── tasks/
    └── MENTOR-1__tfw_init/
        ├── RES__MENTOR-1__tfw_init.md
        └── RF__MENTOR-1__tfw_init.md  ← здесь
```

---

*RF — MENTOR-1: TFW Init | 2026-05-10*
