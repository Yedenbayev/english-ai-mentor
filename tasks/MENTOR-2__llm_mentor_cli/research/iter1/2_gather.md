# Gather — Iteration 1

> **Mindset:** Explorer. Картируем неизведанную территорию: фиксируем все ходы и подводные камни до сужения.
> **Test:** «Могу ли я перечислить каждую dimension и её альтернативы без подглядывания в источники?»
> Parent: [HL MENTOR-2](../../HL-MENTOR-2__llm_mentor_cli.md)
> Goal (HL §1): «Научиться вызывать LLM API и осмысленно управлять сессиями обсуждений».

## Dimensions

| Dimension | Alt A | Alt B | Alt C |
|-----------|-------|-------|-------|
| **D1: Persistence stack** | Spring Data JPA + Hibernate community SQLite dialect | Spring Data JDBC + `@MappedCollection` aggregate | Plain `JdbcClient` (Spring Boot 4 idiomatic) + ручной mapping |
| **D2: CLI framework** | Vanilla `ApplicationRunner` + `BufferedReader.readLine()` + ручной dispatcher | Spring Shell 4.0.0 GA (`@ShellMethod`) | Picocli (standalone) + Spring boot integration через `CommandLineRunner` |
| **D3: LLM schema strictness** | Strict OpenAI cloud schema: расширенные DTO с `temperature`, `top_p`, `max_tokens`, `usage`, `finish_reason` | Common subset: только `model` + `messages[{role, content}]` → `choices[0].message.content` | Provider-extended: добавляем Ollama-only поля (`options.num_ctx`, `keep_alive`) |

> Все три dimension независимы (выбор по одной не предопределяет другую). У каждой ≥3 альтернативы → Configuration Space в Extract имеет смысл.

## Findings

### G1 — Persistence: Hibernate community SQLite dialect (Alt A)

- Канонический артефакт: `org.hibernate.orm:hibernate-community-dialects`. Содержит `org.hibernate.community.dialect.SQLiteDialect`.
- Spring Boot 4 BOM управляет версиями Hibernate ORM (7.x), однако `hibernate-community-dialects` — отдельный модуль той же группы; **проверка**: версия должна совпадать с Hibernate ORM из BOM (если BOM не управляет — указать explicit version совпадающий с Hibernate ORM).
- Минимальный конфиг (на `application.properties`/`yml`):
  - `spring.datasource.url=jdbc:sqlite:./data/mentor.db`
  - `spring.datasource.driver-class-name=org.sqlite.JDBC`
  - `spring.jpa.database-platform=org.hibernate.community.dialect.SQLiteDialect`
- Драйвер `org.xerial:sqlite-jdbc` уже в pom.xml (runtime). Минимальная стабильная версия — 3.51.0.0 (ноябрь 2025).
- **Caveats community-dialect:** community-grade поддержка, не входит в core. Известные ограничения SQLite сами по себе: (a) `ALTER TABLE DROP COLUMN` поддерживается только с SQLite 3.35+ (наша версия — да); (b) нет реальных типов — Liquibase mapping `INTEGER`, `VARCHAR`, `TIMESTAMP` идёт в storage-classes SQLite.
- **Что НЕ требуется добавлять отдельно:** stand-alone `org.hibernate.dialect:sqlite-dialect:0.1.0` (это устаревший артефакт от 2014, не применять).
- **Стартер JPA:** требуется добавить `spring-boot-starter-data-jpa` (сейчас в pom.xml его нет — это блокер для Alt A).

> Источники: [Maven Repository: hibernate-community-dialects](https://mvnrepository.com/artifact/org.hibernate.orm/hibernate-community-dialects), [Baeldung Spring Boot With SQLite](https://www.baeldung.com/spring-boot-sqlite), [copyprogramming.com Spring Boot SQLite 2026](https://copyprogramming.com/howto/spring-boot-and-sqlite).

### G2 — Persistence: Spring Data JDBC + `@MappedCollection` (Alt B)

- Spring Data Relational 4.0.5 актуален с Spring Boot 4. API: `org.springframework.data.relational.core.mapping.MappedCollection`.
- Идиома для Session ↔ Set<Message>:
  ```
  @Table("sessions")
  class Session {
      @Id Long id;
      String topic;
      String style;
      @MappedCollection(idColumn = "session_id", keyColumn = "position")
      List<Message> messages;
  }
  ```
- При `save(session)` сохраняется весь aggregate в одной транзакции. При `findById` подгружается весь граф.
- **Преимущества для MVP:** нет proxies/lazy-loading (всё eager), нет dialect-проблем (Spring Data JDBC использует свой dialect-resolver), нет JPA-кеша.
- **Стартер:** `spring-boot-starter-data-jdbc` — нужно добавить (сейчас отсутствует).
- **Ограничение:** `@MappedCollection` строго запрещает циклы и shared references (нет N:N без junction-aggregate). Для нашей модели — не проблема.
- **Тестирование:** `@DataJdbcTest` + реальный SQLite (соответствует CLAUDE.md «integration с реальным SQLite»).

> Источники: [Spring Data Relational reference](https://docs.spring.io/spring-data/relational/reference/jdbc/mapping.html), [Spring Data JDBC One-to-Many Example](https://javabydeveloper.com/spring-data-jdbc-one-to-many-example/), [thorben-janssen Aggregates](https://thorben-janssen.com/spring-data-jdbc-aggregates/).

### G3 — Persistence: Plain `JdbcClient` (Alt C)

- Spring Framework 6.1+ ввёл `JdbcClient` — fluent API над `JdbcTemplate`. Spring Boot 4.0 предоставляет авто-конфигурацию.
- Стартер: `spring-boot-starter-jdbc` (сейчас отсутствует, но **косвенно подтягивается** через `spring-boot-starter-liquibase` транзитивно — нужно проверить в Phase A TS).
- Ручной mapping: для двух таблиц с FK реалистично написать 4-6 SQL-методов вручную (`SessionRepository.save`, `findAll`, `findById`, `delete`; `MessageRepository.save`, `findBySessionId`).
- **Преимущества:** zero ORM-magic, абсолютно прозрачный код, минимум зависимостей (только `spring-jdbc` + driver). Идеально для учебной демонстрации.
- **Минусы:** ручное написание `RowMapper`'ов, ручной keyholder для auto-generated id, отсутствие репозиторий-абстракции (хотя для MVP с двумя таблицами — несущественно).

> Источники: [Spring Boot 4.0 Release Notes](https://github.com/spring-projects/spring-boot/wiki/Spring-Boot-4.0-Release-Notes), общая Spring Framework документация.

### G4 — OpenAI Chat Completions: minimum schema (D3 baseline)

- **Обязательные поля запроса:** `model` (string) и `messages` (array). Каждое сообщение — `{role, content}`. Roles: `system`, `user`, `assistant`.
- **Multi-turn pattern:**
  ```json
  {"model":"gpt-4o-mini","messages":[
    {"role":"system","content":"You are an English mentor..."},
    {"role":"user","content":"Hello"},
    {"role":"assistant","content":"Hi! Let's start with..."},
    {"role":"user","content":"Yesterday I go to cinema"}
  ]}
  ```
- **Минимум для извлечения ответа:** `response.choices[0].message.content`.
- **Опциональные часто-используемые поля:** `temperature`, `top_p`, `max_tokens`, `stream`. Для MVP можно опустить (возьмутся дефолты модели).
- **`usage` в ответе:** объект с `prompt_tokens`, `completion_tokens`, `total_tokens`. Полезно для логирования / будущего truncation, но не обязательно парсить.
- **Каждый запрос содержит весь предыдущий transcript** — модель stateless, контекст несётся клиентом. Это совпадает с нашей `ChatService` логикой (load history → assemble messages → call LLM).

> Источники: [OpenAI Conversation State guide](https://developers.openai.com/api/docs/guides/conversation-state), [OpenAI Create chat completion API ref](https://developers.openai.com/api/reference/resources/chat/subresources/completions/methods/create), [CallSphere Deep Dive](https://callsphere.ai/blog/openai-chat-completions-api-messages-roles-parameters).

### G5 — Ollama OpenAI-compat layer (D3 cross-check)

- Ollama exposes `/v1/chat/completions`, `/v1/embeddings`, `/v1/models` на `http://localhost:11434/v1/`.
- Поддерживает идентичный JSON-формат чтобы существующие OpenAI client'ы работали без изменений.
- **Известные различия:**
  - Контекст-размер модели регулируется через Modelfile (или `options.num_ctx` в request) — у OpenAI cloud такой возможности нет. **Для MVP это не проблема** — берём дефолт.
  - Поле `keep_alive` (Ollama-specific) — игнорируем для cloud.
  - `usage` — у Ollama может отсутствовать или быть приблизительным; не полагаемся.
- LM Studio тоже OpenAI-compatible на `/v1/chat/completions` (по той же логике).
- **Вывод:** Common subset (Alt B по D3) совместим со всеми тремя провайдерами. Strict OpenAI schema (Alt A) — тоже работает, но добавляет неиспользуемые поля. Provider-extended (Alt C) — ломает portability.

> Источники: [Ollama OpenAI compatibility docs](https://docs.ollama.com/api/openai-compatibility), [Ollama OpenAI compatibility blog](https://ollama.com/blog/openai-compatibility), [Ollama vs LM Studio 2026](https://open-techstack.com/blog/ollama-vs-lm-studio-local-llms-2026/).

### G6 — CLI: Spring Shell 4.0.0 GA (D2 Alt B)

- **Spring Shell 4.0.0 GA released 2025-12-30** — совместим с Spring Boot 4.0.x.
- API: `@ShellComponent` + `@ShellMethod` для команд. Под капотом — Picocli для parsing, JLine для readline/history/autocomplete.
- **Скрытая магия:**
  - Команды регистрируются через component scan, не через explicit dispatcher.
  - Автоматическая `help` команда из `@ShellMethod(value = "...")`.
  - Конфликт с web auto-config: Spring Shell ожидает не-web mode (или работает в parallel-mode).
- **Размер:** добавляет `spring-shell-starter` + `jline-terminal-jansi` (~5 transitive jars).
- **Тестируемость:** есть `Shell` testing utilities, но требует setup `Shell` bean в `@SpringBootTest`. Для MVP — overkill.
- **Не подходит под Q1 пользователя** («хочу видеть явный цикл чтения stdin») — Shell прячет цикл.

> Источники: [Spring Shell 4.0.0 GA blog](https://spring.io/blog/category/releases/), [Spring Boot 4 Migration Guide](https://github.com/spring-projects/spring-boot/wiki/Spring-Boot-4.0-Migration-Guide).

### G7 — CLI: Vanilla `ApplicationRunner` + `BufferedReader` (D2 Alt A)

- Шаблон:
  ```java
  @Component
  @RequiredArgsConstructor
  class CliRunner implements ApplicationRunner {
      private final CommandDispatcher dispatcher;
      @Override public void run(ApplicationArguments args) throws Exception {
          var reader = new BufferedReader(new InputStreamReader(System.in, UTF_8));
          var out = System.out;
          out.println("english-ai-mentor — type :help");
          String line;
          while ((line = reader.readLine()) != null) {
              if (":exit".equals(line.trim())) break;
              dispatcher.dispatch(line, out);
          }
      }
  }
  ```
- **Что нужно знать:**
  - `BufferedReader.readLine()` блокирующий, корректно обрабатывает `Ctrl+D` (returns `null`) и переводы строк.
  - На interactive TTY `System.out.println` flush'ится по `\n`. На pipe — может буферизоваться; для MVP используем `System.out` (auto-flush в большинстве JVM).
  - Spring Boot завершит JVM после `run()` если `web-application-type=none` и нет других runner'ов с долгим lifecycle. Это то что нужно.
  - Тестирование: подменить `System.in`/`System.out` через `@SpringBootTest` + `setIn(new ByteArrayInputStream(...))`. Прямолинейно.
- **Минусы:** нет history (стрелка ↑ показывает ANSI-escape), нет автодополнения. Для MVP — приемлемо.

### G8 — CLI: Picocli (D2 Alt C)

- Picocli — самостоятельный фреймворк (groupId `info.picocli`). Используется Spring Boot Cli плагином, но также может работать standalone.
- Силён в parsing аргументов (`@Option`, `@Parameters`, `@Command`), не в interactive REPL.
- Для interactive REPL потребуется самому крутить `while`-цикл и парсить line через Picocli — это hybrid с Vanilla.
- **Вывод:** Picocli оптимален для команд-line tools (`mvn`-стиль), не для long-running REPL. Для нашего MVP не даёт преимуществ перед vanilla.

### G9 — Verification: pom.xml текущее состояние

- В `pom.xml` сейчас нет: `spring-boot-starter-data-jpa`, `spring-boot-starter-data-jdbc`, `spring-boot-starter-jdbc`, `spring-shell-starter`, `hibernate-community-dialects`.
- Liquibase стартер есть и транзитивно тащит `spring-jdbc` (по конвенции starter-liquibase зависит от datasource auto-configuration). Это значит, что Alt C (`JdbcClient`) теоретически может работать без явного `spring-boot-starter-jdbc`, но **рекомендуется добавить explicit** для ясности и контракта.
- `spring-boot-starter-webmvc` присутствует — для CLI режима нужен явный `spring.main.web-application-type=none` в `application.yml` (а не удаление стартера, чтобы не плодить изменений в pom.xml на этом этапе).

## Checkpoint

| Found | Remaining |
|-------|-----------|
| `hibernate-community-dialects` — канонический артефакт; класс `org.hibernate.community.dialect.SQLiteDialect`; нужен `spring-boot-starter-data-jpa`. | Управляется ли версия `hibernate-community-dialects` Spring Boot 4 BOM, или нужна explicit-версия совпадающая с Hibernate ORM 7.x — уточняется при имплементации Phase A. |
| Spring Data JDBC `@MappedCollection` — идиоматичная альтернатива JPA для нашей aggregate-модели; нужен `spring-boot-starter-data-jdbc`. | — |
| `JdbcClient` доступен в Spring Boot 4 idiomatic; стартер `spring-boot-starter-jdbc`, либо транзитивно через liquibase-starter. | Подтвердить транзитивность `spring-jdbc` через liquibase-starter в Phase A TS. |
| OpenAI Chat Completions: минимум `model + messages[{role, content}]` → `choices[0].message.content`. Multi-turn = ассембли всей истории. | — |
| Ollama/LM Studio совместимы с этим subset на `/v1/chat/completions`. | — |
| Spring Shell 4.0.0 GA доступен и совместим с Spring Boot 4.0; противоречит пользовательскому Q1 (предпочтение явного цикла). | — |
| Vanilla `ApplicationRunner + BufferedReader` — простой шаблон, легко тестируется, нет hidden magic. | Поведение `Ctrl+D`/EOF и flushing на разных терминалах — фиксируем как acknowledged trivia. |
| Picocli не добавляет ценности для interactive REPL — отбрасываем как кандидата для D2. | — |

**Sufficiency:**
- [x] External source used? — да: Maven Central, Spring docs, OpenAI docs, Ollama docs, Spring Shell GA blog, Baeldung.
- [x] Briefing gap closed? — да: каждая гипотеза получила минимум 1 источник + проверку user-tech-claim (OpenAI cloud как target — подтверждена эталонная схема).
- [x] Dimensions identified? — да, 3 независимых dimension с ≥3 alternatives (D2 Alt C "Picocli" остаётся в таблице, но в Extract будет показано, что выбывает по утилитарности).

Stage complete: YES
→ User decision: предлагаю closing Gather → переход к Extract (Configuration Space). Если хочется глубже копнуть в любой G* — скажи.
