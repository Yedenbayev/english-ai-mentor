# english-ai-mentor — Claude Code Rules

## Project Identity

- **Name:** english-ai-mentor
- **Stack:** Spring Boot 4.0.6 (Java 21), Liquibase, SQLite (dev), Spring REST Client, Web MVC, Lombok, Maven (`./mvnw`)
- **Domain:** AI-репетитор английского для самообучения
- **Owner:** kazbek097@gmail.com

## Mandatory Rules

1. **No sycophancy** — прямо, точно, конкретно.
2. **No placeholders** — только завершённые работающие артефакты и код.
3. **Language** — отвечай на языке последнего сообщения пользователя. Содержимое TFW-артефактов: русский (`tfw.content_language: ru`).
4. **TFW task discipline** — следуй `.tfw/workflows/` для каждой задачи. Не пропускай фазы pipeline.
5. **Critical mindset** — оспаривай предположения, помечай риски, не скрывай неопределённость.
6. **Destructive ops** — перед `rm`, `force-push`, `drop`, `git reset --hard` спрашивай подтверждение.

## TFW v0.8.7

Этот проект следует **Trace-First Workflow v0.8.7**. Прочитай `.tfw/README.md` для философии и lifecycle.

### Context Loading (новая сессия)

1. `CLAUDE.md` — этот файл (auto-loaded)
2. `AGENTS.md` — роль и поведение агента
3. `.tfw/conventions.md` — конвенции TFW
4. `.tfw/glossary.md` — глоссарий
5. `KNOWLEDGE.md` — архитектура, решения, эволюция
6. `TECH_DEBT.md` — открытый тех. долг
7. `README.md` → Task Board
8. Релевантные HL / TS / RES / RF / REVIEW для текущей задачи

### Slash Commands

| Команда | Workflow | Role | Назначение |
|---------|----------|------|------------|
| `/tfw-plan` | `.tfw/workflows/plan.md` | Coordinator | Research, HL, RESEARCH gate, TS |
| `/tfw-research` | `.tfw/workflows/research/base.md` | Coordinator/Researcher | Структурированное исследование |
| `/tfw-handoff` | `.tfw/workflows/handoff.md` | Executor | ONB, implement, RF |
| `/tfw-review` | `.tfw/workflows/review.md` | Reviewer | Чек-лист → REVIEW |
| `/tfw-resume` | `.tfw/workflows/resume.md` | Coordinator | Status matrix, следующая фаза |
| `/tfw-docs` | `.tfw/workflows/docs.md` | Coordinator | Обновить KNOWLEDGE.md / TECH_DEBT.md |
| `/tfw-knowledge` | `.tfw/workflows/knowledge.md` | Coordinator | Консолидация фактов |
| `/tfw-task` | meta | Coordinator | Полный цикл (plan + handoff) |
| `/tfw-release` | `.tfw/workflows/release.md` | Coordinator | Версия + CHANGELOG |
| `/tfw-init` | `.tfw/workflows/init.md` | Coordinator | Инициализация TFW |
| `/tfw-update` | `.tfw/workflows/update.md` | Coordinator | Обновить .tfw/ из upstream |
| `/tfw-config` | `.tfw/workflows/config.md` | Coordinator | Интерактивная смена конфига |

### Templates

Каноничные шаблоны артефактов — в `.tfw/templates/`. Полный список см. в `tfw.templates` в `.tfw/project_config.yaml`.

### Key References

- `.tfw/README.md` — философия
- `.tfw/conventions.md` — формальные правила
- `.tfw/CHANGELOG.md` — история версий
- `.tfw/project_config.yaml` — параметры проекта

## Execution Mode

**По умолчанию: CL (Chat Loop)** — AI предлагает, пользователь подтверждает.
**AG (Autonomous):** только после явного approve плана пользователем.

## Code Standards (project-specific)

- **Java 21**, Spring Boot стайл, конструкторная инжекция (никаких `@Autowired` на полях).
- **Lombok** разрешён (`@Getter`, `@Builder`, `@RequiredArgsConstructor`); избегай `@Data` для JPA-сущностей.
- **Пакеты:** базовый `kz.mentor.englishaimentor`, дальше — по фичам (а не по слоям).
- **Liquibase:** все DDL — через changelog в `src/main/resources/db/changelog/`. Никаких `ddl-auto=update` в проде.
- **Verify перед RF:** `./mvnw clean install` должен пройти без ошибок и тестовых регрессий.
- **Тесты:** unit-тесты для бизнес-логики, MVC-тесты для контроллеров, integration с реальным SQLite (не моки) для persistence.
- **Секреты:** через переменные окружения / Spring `@Value("${...}")`, никогда не коммитить.
