# RES — MENTOR-1: TFW Init

> **Date**: 2026-05-10
> **Author**: Coordinator (Claude Code)
> **Status**: 🔬 RES — In progress
> **Mode**: Standalone

---

## Research Context

Цель MENTOR-1 — внедрить методологию TFW в greenfield Spring Boot проект `english-ai-mentor` (AI-репетитор английского для самообучения). Фаза research нужна, чтобы зафиксировать стартовое состояние проекта, тех-стек и неочевидные ограничения **до** того, как будет создаваться KNOWLEDGE.md и приниматься первые архитектурные решения.

## Briefing

Пользователь — начинающий пользователь TFW. Tutorial-режим включён. Префикс задач: `MENTOR`. Язык артефактов: русский. Команда верификации: `./mvnw clean install`. Соглашения — стандартные Spring Boot.

## Decisions

| # | Decision | Rationale |
|---|----------|-----------|
| D1 | Использовать TFW v0.8.7 (текущая upstream-версия) | Свежий starter, никаких legacy-проблем |
| D2 | `task_prefix = MENTOR` | Согласовано с пользователем; читается как "наставник", совпадает с groupId `kz.mentor` |
| D3 | `content_language = ru` | По выбору пользователя; имена статусов/тегов/файлов остаются на английском |
| D4 | `build.verify = ./mvnw clean install` | Maven Wrapper уже в репозитории; полный билд + тесты |
| D5 | Adapter — Claude Code | Текущий инструмент пользователя |
| D6 | RES-файл одиночный (Standalone), без HL/TS | Init — это setup-задача, не feature; HL/TS избыточны |
| D7 | Создать `.user_preferences.md` и добавить в `.gitignore` | Per init.md Phase 4, шаг 5 |

## Open Questions

| # | Question | Status | Answer |
|---|----------|--------|--------|
| Q1 | Какой LLM-провайдер планируется для AI-репетитора (OpenAI, Anthropic, локальный)? | open | Решение отложено — относится к будущим feature-задачам, не к init |
| Q2 | Будет ли Web UI или только REST API? | open | Зависимость `webmvc` указывает на serverside MVC; static/templates пустые. Решение в будущей задаче |
| Q3 | Persistence: оставить SQLite или мигрировать на Postgres? | open | Сейчас SQLite через Liquibase; для prod возможно Postgres. В compose.yaml пока пусто |

## Hypotheses

| # | Hypothesis | RES Status | Evidence |
|---|-----------|------------|----------|
| H1 | Проект — чистый Spring Boot starter без бизнес-логики | ✅ confirmed | Один класс `EnglishAiMentorApplication.java`, пустые `static/`, `templates/`, `db/changelog/` |
| H2 | `compose.yaml` нерабочий (нет сервисов) | ✅ confirmed | `services: { }` — пустой объект; HELP.md прямо предупреждает |
| H3 | Liquibase подключён, но миграций нет | ✅ confirmed | `db/changelog/` существует, но пустой |

## Fact Candidates

> Зафиксированные наблюдения о проекте. Становятся фактами после `/tfw-knowledge`.

| # | Category | Candidate | Source | Confidence |
|---|----------|-----------|--------|------------|
| FC1 | stack | Spring Boot 4.0.6, Java 21 | `pom.xml` строки 8, 30 | ★★★ |
| FC2 | stack | Persistence: Liquibase + SQLite (`org.xerial:sqlite-jdbc` runtime) | `pom.xml` 53-55 | ★★★ |
| FC3 | stack | Spring REST Client + Web MVC включены | `pom.xml` 38-44 | ★★★ |
| FC4 | stack | Spring Boot Docker Compose support включён, но `compose.yaml` пуст | `pom.xml` 46-51, `compose.yaml` строка 1 | ★★★ |
| FC5 | stack | Lombok как annotation processor (через `maven-compiler-plugin`) | `pom.xml` 93-128 | ★★★ |
| FC6 | structure | Корневой пакет: `kz.mentor.englishaimentor` | `EnglishAiMentorApplication.java` строка 1 | ★★★ |
| FC7 | state | Greenfield: один класс приложения, нет контроллеров/сервисов/сущностей | `find src` | ★★★ |
| FC8 | conv | Verify-команда: `./mvnw clean install` | User interview | ★★★ |
| FC9 | domain | Продукт — AI-репетитор английского для самообучения | User interview | ★★★ |
| FC10 | tech-debt | `compose.yaml` пуст — приложение не запустится без сервиса в compose или отключения docker-compose-зависимости | `compose.yaml`, `HELP.md` | ★★★ |

## Strategic Insights (Research)

| # | Category | Insight | Source | Confidence |
|---|----------|---------|--------|------------|
| SS1 | product | AI-репетитор для самообучения — значит ключевые компоненты будущего: интеграция с LLM-провайдером, система упражнений, прогресс-трекинг ученика, обратная связь | User, interview | ★★☆ |
| SS2 | architecture | REST Client уже подключён → ожидается интеграция с внешним LLM API | `pom.xml` + домен | ★★☆ |

## Findings Map

```
english-ai-mentor (greenfield)
│
├── Foundation (есть)
│   ├── Spring Boot 4.0.6 + Java 21
│   ├── Maven Wrapper (./mvnw)
│   ├── Liquibase (миграций нет)
│   ├── SQLite JDBC (runtime)
│   ├── REST Client (для будущего LLM)
│   └── Web MVC (REST API + возможный UI)
│
├── Tech Debt (стартовый)
│   └── TD-1: compose.yaml пуст → приложение не запустится
│
└── Будущие feature-задачи (вне init)
    ├── MENTOR-N: LLM-провайдер интеграция
    ├── MENTOR-N: модель домена (упражнения, прогресс)
    └── MENTOR-N: REST API контракт
```

## Iteration Status

- **Iteration:** 1 of 2 (min) / 3 (max)
- **Hypotheses tested:** H1 ✅, H2 ✅, H3 ✅
- **Hypotheses deferred:** None
- **Gaps discovered:** Q1–Q3 — относятся к будущим feature-задачам, не к init
- **Superseded decisions:** None

### Open Threads

| # | Thread | Why it matters | Suggested focus |
|---|--------|---------------|-----------------|
| 1 | Выбор LLM-провайдера и модели | Определит REST Client настройки, секреты, стоимость | Открыть MENTOR-2 после init |
| 2 | Доменная модель (Lesson, Exercise, Progress) | Фундамент для Liquibase changelog | Открыть MENTOR-3 после init |

### Recommendation
- [x] **SUFFICIENT** — для init собрано достаточно. Открытые вопросы относятся к будущим feature-задачам, а не к самой инициализации TFW
- [ ] MORE NEEDED
- [ ] BLOCKED

> Coordinator подтверждает SUFFICIENT — переходим к Phase 4 (Full Setup).

## Conclusion

Проект — свежий Spring Boot 4.0.6 starter (Java 21) для AI-репетитора английского. Бизнес-кода нет: только entry-point, пустые `static/`, `templates/`, `db/changelog/`. Технический фундамент готов (Liquibase, SQLite, REST Client, Web MVC, Lombok), но `compose.yaml` пуст — это первый известный пункт TECH_DEBT. Префикс задач — MENTOR, артефакты на русском, верификация — `./mvnw clean install`. Открытые вопросы (LLM-провайдер, доменная модель, persistence-стратегия в prod) выходят за scope init и должны стать отдельными задачами после закрытия MENTOR-1.

---

*RES — MENTOR-1: TFW Init | 2026-05-10*
