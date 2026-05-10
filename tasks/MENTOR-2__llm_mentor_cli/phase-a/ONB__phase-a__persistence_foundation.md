# ONB — MENTOR-2 / Phase A: Persistence Foundation

> **Date**: 2026-05-10
> **Author**: Executor (AI)
> **Status**: 🟠 ONB — Answered (Coordinator approved executor recommendations 2026-05-10)
> **Parent HL**: [Phase A HL](HL__phase-a__persistence_foundation.md) → [Master HL](../HL-MENTOR-2__llm_mentor_cli.md)
> **TS**: [TS Phase A](TS__phase-a__persistence_foundation.md)

---

## 1. Understanding

Phase A создаёт persistence-фундамент CLI-ментора: SQLite + Liquibase + Plain `JdbcClient` репозитории. Шесть ключевых решений уже зафиксированы research'ом (D-A4..D-A8 + D-A1..D-A3): PK без `autoIncrement` (Liquibase + SQLite дубликат-bug), `SELECT last_insert_rowid()` вместо `KeyHolder` (xerial fragile), FK pragma через `connection-init-sql` + обязательный test-guard, file-based SQLite в тестах, inline `<changeSet>` в master changelog + nested `MessageRole` enum для попадания в `max_new_files=8`. Деливерим 1 modify + 1 delete + 8 new = 10 touched. Verify: `./mvnw clean install` зелёный, оба integration-теста проходят, generated DDL не содержит `AUTOINCREMENT`. После Phase A — Phase B (LLM client) добавляет `app.llm.*` в `application.yml`, читая RF (а не TS).

## 2. Entry Points

| File | State | Phase A action |
|------|-------|----------------|
| `pom.xml` | 4.0.6 starter parent + liquibase/restclient/webmvc/sqlite-jdbc/lombok + 3 test-starters + `spring-boot-docker-compose` runtime | MODIFY: + `spring-boot-starter-jdbc` |
| `src/main/resources/application.properties` | Однострочный: `spring.application.name=english-ai-mentor` | DELETE → перенести `spring.application.name` в `application.yml` |
| `src/main/resources/application.yml` | _(не существует)_ | CREATE |
| `src/main/resources/db/changelog/` | Пустая папка | + `db.changelog-master.xml` (inline `<changeSet>`) |
| `src/main/java/kz/mentor/englishaimentor/EnglishAiMentorApplication.java` | Минимальный `main` с `SpringApplication.run` | **Не модифицируется** в Phase A (TS §4 file list) |
| `src/test/java/kz/mentor/englishaimentor/EnglishAiMentorApplicationTests.java` | `@SpringBootTest contextLoads()` пустой | **Не упомянут в TS** — см. Q3 ниже |
| `compose.yaml` | `services: { }` (TD-1) | **Не модифицируется** — см. Q1 ниже |

## 3. Questions (blocking — cannot proceed without answers)

| # | Question | Answer |
|---|----------|--------|
| **Q1** | **`spring-boot-docker-compose` runtime dependency vs пустой `compose.yaml` (TD-1).** Spring Boot Docker Compose автоматически читает `compose.yaml` при старте и пытается поднять сервисы. С пустыми `services: {}` поведение в Spring Boot 4.0.6 — может быть warning, может быть startup failure. AC-2 (`./mvnw spring-boot:run` без 8080) и AC-9 (`./mvnw clean install` с integration-тестами) могут пострадать. **Варианты:** (a) добавить в `application.yml` `spring.docker.compose.enabled: false` — выключить docker compose support для Phase A; (b) удалить `spring-boot-docker-compose` зависимость из `pom.xml` — расширяет scope Phase A; (c) ничего не делать — рискуем silent startup-issue. Какой вариант выбрать? | **(a) approved.** `spring.docker.compose.enabled: false` будет в `application.yml`. Удаление зависимости из `pom.xml` — отдельная задача (TD-1 остаётся открытым в текущей форме). |
| **Q2** | **`./data/` директория для SQLite БД.** xerial sqlite-jdbc создаёт файл `./data/mentor.db`, но **не создаёт parent directory** — при отсутствии `./data/` будет `SQLiteException: unable to open database file`. Это влияет на AC-2 при первом запуске пользователем. **Варианты:** (a) в production-коде программно создавать `./data/` в `EnglishAiMentorApplication.main()` до `SpringApplication.run` (модифицирует файл вне TS §4 list — нужна phase-a TS amendment либо coordinator approval); (b) положить `data/.gitkeep` в репо — не работает, проект не в git (`environment: Is a git repository: false`); (c) использовать абсолютный путь в дефолте (`${java.io.tmpdir}/mentor.db`) — теряем «файл рядом с проектом»; (d) задокументировать в README (Phase C scope) и для тестов решать через `@BeforeAll` `Files.createDirectories(...)`; (e) какой-то иной путь. | **(d) approved.** Production: документация README (Phase C scope, не в текущей фазе); пользователь делает `mkdir -p data` либо принимает читаемую ошибку при первом запуске. Tests: `Files.createDirectories(Paths.get("target/test-data"))` в `@BeforeAll` каждого integration-теста. `EnglishAiMentorApplication.main()` не модифицируется. |
| **Q3** | **`EnglishAiMentorApplicationTests.contextLoads()` — что с ним делать?** Существующий `@SpringBootTest` загрузит **полный** context после Phase A: Liquibase + datasource + JdbcClient. Без `@TestPropertySource` он будет: (a) пытаться использовать default datasource URL (`./data/mentor.db`) → AC-8 fail (тесты должны быть file-based в `target/test-data/`, не в production-папке); (b) при первом прогоне может упасть из-за Q2 (`./data/` отсутствует). **Варианты:** (a) удалить файл `EnglishAiMentorApplicationTests.java` — bootstrap-leftover, не несёт ценности (изменение outside TS §4 — расширение scope); (b) обновить его под `@TestPropertySource` с file-based test DB — добавит ещё один test class к budget'у (не new file, modification, но scope-touch); (c) оставить как есть — вероятно сломает AC-9. Какой вариант? | **(b) approved.** Modify `EnglishAiMentorApplicationTests.java` (modification, не new file — budget не нарушен): добавить `@TestPropertySource` с file-based test DB + `@BeforeAll Files.createDirectories(...)`. Значение: `contextLoads()` ловит config drift / Liquibase ошибки. File count: 2 modify + 1 delete + 8 new = 11 touched, 8 new ≤ 8 budget. |

## 4. Recommendations (suggestions, not blocking)

1. **Recommend Q1 = (a):** добавить `spring.docker.compose.enabled: false` в `application.yml`. Минимальный blast radius, согласуется с tech debt registry (TD-1 остаётся открытым), не расширяет scope Phase A. Удаление зависимости из `pom.xml` (b) — отдельная задача (например, при работе над `compose.yaml` в будущем).
2. **Recommend Q2 = (d):** документация в README (Phase C) + `@BeforeAll Files.createDirectories(Paths.get("target/test-data"))` в integration-тестах Phase A. Production-side ошибка пользователя при отсутствии `./data/` будет читаемой (`SQLiteException: unable to open database file`) — приемлемо для MVP. Не модифицируем `EnglishAiMentorApplication.main()` в Phase A.
3. **Recommend Q3 = (b):** обновить `EnglishAiMentorApplicationTests` под file-based test DB — единый стиль с двумя новыми integration-тестами, не ломает AC-9. Это modification, не new file → не затрагивает `max_new_files=8`. Альтернатива (a) проще, но удаляет проверку «context loads» которая ловит config drift.
4. **`Session` и `Message` — `record` или Lombok-класс?** TS §4 пишет «record OR Lombok». Рекомендую **record** для immutability + Java 21 idiom; Lombok `@Builder` нужен только если в Phase B/C появится потребность в builder pattern (сейчас не очевидно). Запрашиваю явное одобрение **record-варианта** до старта.
5. **`Instant` vs `LocalDateTime` для `created_at`/`updated_at`?** SQLite хранит `DATETIME` как ISO-8601 TEXT (через type-affinity). Liquibase generic `DATETIME` сериализует через `java.sql.Timestamp`. Для domain — `Instant` корректнее (UTC, no zone ambiguity). Phase B/C могут показать в CLI через `DateTimeFormatter`. Рекомендую **`Instant`**.
6. **`MessageRepository.findBySessionIdOrderByPosition` — возвращать `List<Message>` или `Stream<Message>`?** Для CLI MVP `List<Message>` достаточно (ожидаемый размер ≤ ~50 сообщений). Stream — premature optimization. Рекомендую `List<Message>`.

## 5. Risks Found (edge cases, potential issues not in TS)

1. **`last_insert_rowid()` per-connection сегмент в без-`@Transactional` методе.** TS §6 Tech Guidance: «Spring Boot enables transaction synchronization через connection-scoped pool acquire». На самом деле без явного `@Transactional` Spring `JdbcClient` каждое `.update()` берёт connection из pool, может вернуть её обратно, **следующий `.query(Long.class).single()` может получить другую connection** → wrong `last_insert_rowid()`. Mitigation: обернуть `save()` методы в `@Transactional` (Spring предоставит single connection scope). TS §6 упоминает это как «executor decides, RF deviation» — фиксирую как **must do**, чтобы не было flaky-тестов.
2. **`Files.createDirectories("target/test-data")` в `@BeforeAll`** — две parallel-выполняющиеся test class'а могут гонкой создать директорию одновременно (но `Files.createDirectories` идемпотентна — OK). Гонка по уникальному UUID-имени файла исключена.
3. **`@TestPropertySource` со `${random.uuid}`** — Spring property placeholder syntax не всегда поддерживает встроенный `random.uuid` (это depend на `RandomValuePropertySource`, в Spring Boot 4 — присутствует). Если не сработает, fallback — генерировать имя файла программно через `@DynamicPropertySource` либо `@TestPropertySource` с заранее вычисленным значением через JVM property. Я выберу самый надёжный путь в коде, но фиксирую риск.
4. **`spring-boot-starter-jdbc` транзитив `spring-jdbc` + `HikariCP`** — в Spring Boot 4.0.6 (предположительно) `JdbcClientAutoConfiguration` активируется при `JdbcClient.class` в classpath. Если по какой-то причине auto-config не сработает — fallback `@Bean JdbcClient.create(jdbcTemplate)`. Низкий риск, monitor через AC-1.
5. **Liquibase XSD version в master changelog** — TS §6 пример использует `dbchangelog-4.31.xsd`. Spring Boot 4.0.6 BOM tracks Liquibase 4.x; верифицирую точную version в `mvn dependency:tree` либо использую без version-suffix (`http://www.liquibase.org/xml/ns/dbchangelog/dbchangelog.xsd`). Документирую в RF.
6. **`spring.docker.compose.enabled: false` (если выбран Q1=a) попадает в `app.*` namespace для Phase B/C совместного `application.yml`** — нет, эта settings в `spring.docker.compose.*`, не пересекается с `app.llm.*` / `app.cli.*`. OK.

## 6. Inconsistencies with Code (spec vs reality)

1. **TS §4 не упоминает `compose.yaml`** — но `pom.xml` имеет `spring-boot-docker-compose` (runtime, optional=true). Spring Boot Docker Compose support активируется автоматически при наличии `compose.yaml` в working directory. TD-1 фиксирует пустой `compose.yaml` как известный долг. **Inconsistency:** TS говорит «delete `application.properties` + create `application.yml`» (точечная замена конфига), но не учитывает побочный эффект docker-compose auto-activation. → Q1.
2. **TS §4 не упоминает `EnglishAiMentorApplicationTests.java`** — существующий test class с `@SpringBootTest`, который после Phase A изменений начнёт грузить полный context (Liquibase + datasource). Без правок TS-scope этот тест: (a) либо упадёт (Q2), (b) либо создаст production БД во время `mvn test` (нарушение AC-8 духа — тесты на изолированном FS). → Q3.
3. **TS §6 «Spring Boot enables transaction synchronization»** — частично корректно, но без явного `@Transactional` Spring `JdbcClient` НЕ гарантирует single-connection scope для двух последовательных `.update()` + `.query()` вызовов. Для надёжного `last_insert_rowid()` нужен `@Transactional`. TS-формулировка вводит в заблуждение, но не блокирует — risk #1 выше.
4. **`pom.xml` не содержит `spring-boot-starter-test` umbrella** — Spring Boot 4 разделил на per-component test starters (`liquibase-test`, `restclient-test`, `webmvc-test` уже присутствуют). Транзитивно через них подтягиваются `spring-boot-test`, JUnit 5, AssertJ, Mockito — этого достаточно для `@SpringBootTest` integration-тестов. **Не нужен** `spring-boot-starter-jdbc-test` (если такой существует). Не блокер — фиксирую как наблюдение.

## 7. Knowledge Citations

> Confirming read of HL §7.2 from Phase A HL + Master HL §7.2.

| # | HL §7.2 ref | Read? | Applied / N/A | Notes |
|---|-------------|-------|---------------|-------|
| 1 | [Phase A HL §7.2 #1] Master HL §4 Phase A → D-A1..D-A8 | ✅ | Applied | Все 8 архитектурных решений отражены 1:1 в TS §5 ACs и §6 Tech Guidance. |
| 2 | [Phase A HL §7.2 #2] RES iter2 §Findings Map → Concrete schema | ✅ | Applied | Schema копируется в `<changeSet>` (см. TS §6 пример); типы и constraints полностью совпадают. |
| 3 | [Phase A HL §7.2 #3] RES iter2 D-R10 → `last_insert_rowid()` pattern | ✅ | Applied | TS §6 содержит code snippet; AC-5/AC-6 запрещают `KeyHolder`. См. также Risk #1 выше — добавляю `@Transactional`. |
| 4 | [Phase A HL §7.2 #4] RES iter2 D-R8 + CH2.3 → FK pragma + test-guard | ✅ | Applied | `application.yml` содержит `connection-init-sql`; AC-7 mandates `shouldEnforceForeignKey()` тест. |
| 5 | [Phase A HL §7.2 #5] KNOWLEDGE.md §1 D4 → `./mvnw clean install` | ✅ | Applied | AC-9 verify gate. |
| 6 | [Phase A HL §7.2 #6] CLAUDE.md Code Standards | ✅ | Applied | Конструкторная инжекция (`@RequiredArgsConstructor`), file-based SQLite tests, секреты через env (`${SQLITE_DB_PATH:./data/mentor.db}`), Liquibase-only (нет `ddl-auto`). |
| 7 | [Phase A HL §7.2 #7] conventions.md §6 → scope budgets | ✅ | Applied | DoD §8: 1 mod + 8 new ≤ 8 exactly. См. также Q3 — обновление существующего test'а — modification, не new. |
| 8 | [Master HL §7.2 #1] KNOWLEDGE.md §1 D3 → язык артефактов RU | ✅ | Applied | Этот ONB и будущий RF — на русском; код, конфиг, имена методов — английский. |
| 9 | [Master HL §7.2 #4] conventions.md §14 → anti-patterns | ✅ | Applied | Не пишу HL/TS/REVIEW (Role Lock); RF будет включать §6-8 (Fact Candidates, Strategic Insights, Diagrams) — без omission. |
| 10 | [Master HL §7.2 #5] TECH_DEBT.md TD-1 → empty `compose.yaml` | ✅ | Triggered Q1 | Прямо релевантно — Spring Boot Docker Compose auto-activation. → Q1. |
| 11 | [Master HL §7.2 #6] CLAUDE.md Code Standards | ✅ | Applied | См. #6 выше. |
| 12 | [Master HL §7.2 #8] RES iter1 D-R1, D-R2, D-R3 | ✅ | Applied | D-R1 → JdbcClient (no JPA); D-R2 — N/A для Phase A (CLI = Phase C); D-R3 — N/A для Phase A (LLM = Phase B). |
| 13 | [Master HL §7.2 #9] RES iter2 D-R7..D-R13 | ✅ | Applied | См. #1-#4 выше. |

**New PV items найденные executor'ом (coordinator не упомянул):**

| # | Item | Source | How relevant |
|---|------|--------|--------------|
| N1 | Spring Boot 4 разделил `spring-boot-starter-test` umbrella на per-component test-starters | Inspection of `pom.xml` (lines 62-76: liquibase-test/restclient-test/webmvc-test) | AC-8 integration-тесты используют `@SpringBootTest` — транзитивные test-utilities приходят через существующие test-starters, отдельный `spring-boot-starter-test` не нужен. Документирую в RF Fact Candidates как convention для будущих задач. |
| N2 | `spring-boot-docker-compose` (runtime, optional) активируется автоматически при наличии `compose.yaml` | Inspection of `pom.xml` line 47-51 | Прямо триггерит Q1 — поведение взаимодействует с AC-2. |

---

*ONB — MENTOR-2 / Phase A: Persistence Foundation | 2026-05-10*
