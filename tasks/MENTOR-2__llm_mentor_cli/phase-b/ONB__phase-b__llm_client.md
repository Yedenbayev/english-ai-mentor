# ONB — MENTOR-2 / Phase B: LLM Client

> **Date**: 2026-05-10
> **Author**: Executor (AI)
> **Status**: 🟠 ONB — Answered (Q1=a, Q2=a, Q3=a all approved)
> **Parent HL**: [Phase B HL](HL__phase-b__llm_client.md) → [Master HL](../HL-MENTOR-2__llm_mentor_cli.md)
> **TS**: [TS Phase B](TS__phase-b__llm_client.md)
> **Predecessor RF**: [RF Phase A](../phase-a/RF__phase-a__persistence_foundation.md) (📚 KNW — APPROVED)

---

## 1. Understanding

Phase B добавляет LLM-клиент: `spring-boot-starter-validation` в pom, `app.llm.*` секцию в `application.yml`, шесть production-классов в новом пакете `kz.mentor.englishaimentor.llm` (`ChatMessage`, `ChatCompletionRequest`, `ChatCompletionResponse` с nested `Choice`/`Usage`, `LlmProperties` `@Validated` record, `LlmException` + nested `LlmErrorKind` enum, `LlmClientConfig` с named bean `llmRestClient`, `OpenAiChatClient`), unit-тест `OpenAiChatClientTest` с `MockRestServiceServer` (≥ 6 сценариев) и обновляет `EnglishAiMentorApplicationTests` stub-значениями `app.llm.*` чтобы Phase A bootstrap-тест не сломался после `@Validated LlmProperties`. README получает секцию `## LLM provider` с 3 примерами провайдеров. После Phase B приложение fail-fast'ит без env vars (D-B2), `OpenAiChatClient.chat(List<ChatMessage>) → String` готов к использованию из Phase C.

**Файловый бюджет:** 8 new + 4 modified = 12 touched (`max_files_per_phase=14` ✅, `max_new_files=8` exact ✅, `max_loc≤1200` estimate ~420 ✅).

## 2. Entry Points

**Будут модифицированы:**
- `pom.xml` (line ~32-81 dependencies block) — добавить `spring-boot-starter-validation`.
- `src/main/resources/application.yml` (after line 17) — добавить `app.llm.*` блок.
- `src/test/java/kz/mentor/englishaimentor/EnglishAiMentorApplicationTests.java` — расширить `@TestPropertySource` (line 13-15) stub-значениями LLM.
- `README.md` — вставить `## LLM provider` после `## Команды` (after line 21), перед `## Методология`.

**Будут созданы (новый пакет `kz.mentor.englishaimentor.llm`):**
- 6 production: `ChatMessage`, `ChatCompletionRequest`, `ChatCompletionResponse`, `LlmProperties`, `LlmException`, `LlmClientConfig`, `OpenAiChatClient` _(7 файлов — 1 над лимитом? See ниже)_

> ⚠️ Counting check: TS §4 listing указывает 6 production classes (`ChatMessage`, `ChatCompletionRequest`, `ChatCompletionResponse`, `LlmProperties`, `LlmException`, `LlmClientConfig`, `OpenAiChatClient`) = **7 production** + 1 test (`OpenAiChatClientTest`) = **8 new total**. Совпадает с TS «8 new exactly». Я ошибся в счёте 6 — production classes именно 7.

**Production java files (final list, 7 в `llm/` package):**
1. `ChatMessage.java`
2. `ChatCompletionRequest.java`
3. `ChatCompletionResponse.java` (+ nested `Choice` + `Usage`)
4. `LlmProperties.java`
5. `LlmException.java` (+ nested `LlmErrorKind`)
6. `LlmClientConfig.java`
7. `OpenAiChatClient.java`

**Test (1 в `llm/` test package):**
8. `OpenAiChatClientTest.java`

**Reference / not modified (Phase A artifacts):**
- `src/main/java/kz/mentor/englishaimentor/session/Message.java` — `MessageRole { SYSTEM, USER, ASSISTANT }` enum (domain). DTO `ChatMessage(role, content)` — отдельный wire-format с **String** role; **НЕ путать**, **не импортировать** между пакетами.
- `src/main/java/kz/mentor/englishaimentor/session/SessionRepository.java`, `MessageRepository.java` — Phase B их не касается.
- `EnglishAiMentorApplication.java` — bootstrap-класс не модифицируется.

## 3. Questions (blocking — cannot proceed without answers)

| # | Question | Answer |
|---|----------|--------|
| 1 | **Test fidelity для `OpenAiChatClientTest`.** TS §6 рекомендует `@TestConfiguration` `@Primary llmRestClient` бин, который собирается из `MockRestServiceServer.bindTo(builder)`-привязанного builder'а **без** вызова `.requestFactory(...)`. Это значит unit-тест **НЕ покрывает** production code path с `JdkClientHttpRequestFactory` + timeouts (баг в `LlmClientConfig.requestFactory` setup не отловится тестом). Варианты: **(a)** принять gap (TS recommended; MVP-aligned; gap фиксируется в RF §5 как `missing-test`); **(b)** добавить WireMock (+1 test dep `wiremock-jetty12`, проверяет реальный `RestClient`-факти; +1 файл в test resources возможен) — выйдет за `max_modified_files`/`max_new_files`?  Бюджет: остаётся 0 свободных new-files (8/8). WireMock потребует только pom.xml dep — без новых файлов. **(c)** добавить отдельный `LlmClientConfigTest` для bean wiring — превысит budget (9 new). | **(a) approved** — accept gap, фиксирую `missing-test` в RF §5 |
| 2 | **Jackson `null`-сериализация для optional полей `ChatCompletionRequest`** (`temperature`, `topP`, `maxTokens`, `stream`). TS §8 Phase Risk #6 явно открыт: per-class `@JsonInclude(JsonInclude.Include.NON_NULL)` vs global `spring.jackson.default-property-inclusion: non_null`. Worst-case если null'ы остаются в wire JSON: Ollama / LM Studio могут отклонить (тестировать на real provider не в scope Phase B). Варианты: **(a)** per-class на `ChatCompletionRequest` (TS §8 recommend; explicit, локально); **(b)** global YAML setting (универсально для будущих DTO, но влияет на ВСЕ ответы Spring — потенциально неожиданное поведение в Phase C где Phase C может вернуть DTO с null-полями нарочно). | **(a) approved** — per-class `@JsonInclude(NON_NULL)` на `ChatCompletionRequest` |
| 3 | **Datasource override в `OpenAiChatClientTest`.** TS §6 sample `@TestPropertySource` указывает только `app.llm.*` properties, БЕЗ `spring.datasource.url`. При `@SpringBootTest` контекст загрузит `DataSourceAutoConfiguration` + `LiquibaseAutoConfiguration` со SQLite default'ом `${SQLITE_DB_PATH:./data/mentor.db}` → **тест запишет в production БД** или провалится если `./data/` не существует (TD-3). Варианты: **(a)** добавить `spring.datasource.url=jdbc:sqlite:target/test-data/test-llm-${random.uuid}.db` + `@BeforeAll Files.createDirectories` (как Phase A); **(b)** исключить `DataSourceAutoConfiguration.class, LiquibaseAutoConfiguration.class` из `@SpringBootTest(exclude={...})` — тест быстрее, без БД (не нужна для LLM теста); **(c)** использовать `@SpringJUnitConfig(classes = {LlmClientConfig.class, ...})` без `@SpringBootTest` — точечная сборка контекста. | **(a) approved** — mirror Phase A pattern (SQLite test URL + `@BeforeAll` mkdir) |

## 4. Recommendations (suggestions, not blocking)

1. **Manual fail-fast verify (AC-9).** TS AC-9 описывает 3 manual-verify сценария (no env vars / partial env vars / invalid base-url). TS говорит «опционально, не блокирует AC-11». Рекомендую: после `./mvnw clean install` зелёного — выполнить минимум один прогон `unset OPENAI_API_KEY && ./mvnw -q spring-boot:run` чтобы убедиться, что fail-fast реально работает (не только в `EnglishAiMentorApplicationTests` со stub'ами). Лог-фрагмент → RF §6 fact candidate. Это требует Bash-разрешения; решение на пользователя.

2. **Manual constructor для `OpenAiChatClient`, не Lombok `@RequiredArgsConstructor`.** Lombok 1.18.x не копирует `@Qualifier` в generated constructor parameter (по умолчанию `lombok.copyableAnnotations` не содержит `org.springframework.beans.factory.annotation.Qualifier`). При `@Qualifier("llmRestClient")` на поле + Lombok constructor → injection ambiguity / bean wrong picked. Альтернативы: (a) manual constructor (recommend, Principle 1 explicit); (b) добавить `lombok.config` с `lombok.copyableAnnotations += org.springframework.beans.factory.annotation.Qualifier` — лишний файл вне scope; (c) использовать setter-injection — нарушает CLAUDE.md «конструкторная инжекция».

3. **Test extra «key не утекает в exception message» (AC-8 recommended).** Добавить 7-й тест в `OpenAiChatClientTest`: на любой ошибке (например, 401) проверить `assertThat(exception.getMessage()).doesNotContain("test-key")`. AC-8 называет «recommended», TS не делает обязательным — но это лучшая защита от Master HL §9 Risk «утечка ключа в логи». Рекомендую включить.

4. **README pre-Phase B note: `## Стек` упоминает «Spring Data» (line 9) — устаревшее.** Phase A фактически использует Plain `JdbcClient`, не Spring Data. Mini-fix: исправить `Persistence: Liquibase + SQLite (dev), Spring Data` → `Liquibase + SQLite (dev), Spring JdbcClient`. Это outside Phase B scope, но 1-line fix; зафиксирую как Observation §5 в RF, не модифицирую.

5. **`@JsonInclude` placement (если выбран per-class):** ставить аннотацию на `ChatCompletionRequest` (только этот DTO имеет optional поля). На `ChatCompletionResponse` — не нужно (ответ всегда возвращает все поля). На `ChatMessage` — не нужно (оба поля required).

## 5. Risks Found (edge cases, potential issues not in TS)

1. **`HttpClientErrorException.Unauthorized` / `.TooManyRequests` могут НЕ бросаться Spring 7 `RestClient`.** TS §6 sample кода catch'ит эти subclass exceptions (era-RestTemplate). В Spring 7 `RestClient.retrieve()` использует `DefaultStatusHandler` который вызывает `HttpClientErrorException.create(HttpStatusCode, ...)` — фабрика возвращает specific subclass для известных кодов (включая 401 → `Unauthorized`, 429 → `TooManyRequests`). **Должно** работать как в RestTemplate, но не verified empirically на Boot 4.0.6. Mitigation: после первого happy-path теста, второй тест 401 → если бросается чистый `HttpClientErrorException` (не subclass) → fallback на `catch (HttpClientErrorException e) { switch (e.getStatusCode().value()) { case 401: ... } }` pattern. Документирую в RF §2 Decisions если потребуется.

2. **Cross-phase coordination риск: `RestClient` injection ambiguity для Phase C.** После Phase B Spring context содержит:
   - Auto-configured `RestClient.Builder` (singleton bean).
   - `llmRestClient` (named `RestClient` bean from `LlmClientConfig`).
   
   Если Phase C наивно сделает `@Autowired RestClient someClient` (без `@Qualifier`) — Spring бросит `NoUniqueBeanDefinitionException`. Phase C TS должен явно требовать `@Qualifier` для любого `RestClient` injection. Это **cross-phase risk**, который Phase B HL §9 не учёл. Зафиксирую в RF §6 как fact candidate / в Cross-Phase modifications observation.

3. **Production startup всё ещё ломается без `./data/` директории (TD-3 из Phase A).** Phase B не покрывает; пользователь увидит `SQLiteException: unable to open database file` ДО fail-fast валидации `LlmProperties`, потому что `LiquibaseAutoConfiguration` грузится до `@ConfigurationProperties` валидации. Implication: даже если все 3 LLM env vars заданы, без `mkdir -p data` приложение упадёт раньше LLM-кода. Не Phase B scope (TD-3 → Phase C README quickstart).

4. **`@JsonInclude` global vs per-class — implications для Phase C.** Если выбираем global `spring.jackson.default-property-inclusion: non_null`, то ВСЕ Spring-сериализованные ответы (если Phase C вернёт что-то наружу) будут пропускать null. Phase C может (а) вернуть DTO с осознанным null (например, `Session.style` = null в `:list` JSON output) → null исчезнет → семантическая потеря. Per-class безопаснее.

5. **`MockRestServiceServer.bindTo(RestClient.Builder)` — Spring 7 docs не обновлены для всех минор-версий.** Spring 6.1+ заявил поддержку `bindTo(RestClient.Builder)`, Spring 7 вернёт API stable. Если в Spring Boot 4.0.6 фактически broken — fallback Q-B1 fail-case (TS §6) — WireMock. Empirical verify в первом тесте.

6. **Bean validation на Java record + Spring Boot 4.0.6 — `@Validated` вместе с `@ConfigurationProperties` на record.** Поддержано с Spring Boot 3.2+ (Constructor Binding для records). Boot 4.0.6 наследует. Empirical verify: тест `EnglishAiMentorApplicationTests` без stub-props должен бросить `BindValidationException` при context load — но тест с stub'ами (по TS §4) идёт ДО, так что fail-fast напрямую не проверяется automated тестом. Манual verify по AC-9.

## 6. Inconsistencies with Code (spec vs reality)

1. **TS §6 `OpenAiChatClientTest` sample → SQLite production DB hazard.** TS пример `@TestPropertySource` указывает только `app.llm.*` (5 props), но `@SpringBootTest` грузит full context включая datasource. Без override `spring.datasource.url` тест попадает на production `./data/mentor.db`. Phase A pattern (Phase A integration tests) явно override-ит SQLite URL через `${random.uuid}`. Phase B test must do same OR exclude DB autoconfig. **Решение из Q3.**

2. **TS §6 `OpenAiChatClient` sample использует `@RequiredArgsConstructor` + `@Qualifier`-field.** Lombok 1.18 + Spring `@Qualifier` — копирование аннотации в parameter не происходит по умолчанию. Practical impact: bean injection может выбрать **default** `RestClient` (из Spring's `RestClient.Builder.build()` без LLM-конфига, если такой существует) вместо `llmRestClient`. **Решение: manual constructor (Recommendation 2).**

3. **TS AC-7 «empty `choices` → `LlmException(PARSING, ...)`».** Семантика спорна: empty choices — это валидный JSON, успешно распарсенный, но без полезной нагрузки. Это не parsing failure. Альтернатива — добавить `LlmErrorKind.EMPTY_RESPONSE` (или использовать `SERVER` как «server returned valid но бесполезный ответ»). Для MVP оставляю `PARSING` как TS, но фиксирую observation в RF §5 (`naming` тип).

4. **README §Стек устарел** (line 9: «Persistence: Liquibase + SQLite (dev), **Spring Data**»). Phase A фактически использует Plain `JdbcClient`, не Spring Data. **Out of scope Phase B**, фиксирую observation в RF §5 (`docs-stale` тип). Не модифицирую.

5. **TS §5 AC-5 счётчик `grep -E "@NotBlank|@Pattern|@Min" LlmProperties.java` ≥ 5 матчей.** Реально: `@NotBlank` × 3 (baseUrl, apiKey, model) + `@Pattern` × 1 (baseUrl) + `@Min` × 2 (connectTimeoutMs, readTimeoutMs) = **6 матчей**, не 5. TS написал «≥ 5» что пройдёт, но точный expected — 6. Не блокирует, just numerical precision note.

## 7. Knowledge Citations

| # | HL §7.2 ref | Read? | Applied / N/A | Notes |
|---|-------------|-------|---------------|-------|
| 1 | [Master HL §4 Phase B](../HL-MENTOR-2__llm_mentor_cli.md) D-B1, D-B2, D-B3 | ✅ | Applied 1:1: D-B1 → DTO Strict OpenAI с nested Choice/Usage; D-B2 → `LlmProperties` + 3 env vars + fail-fast `@Validated`; D-B3 → configurable timeouts через yml | Все три decision-record'а транслированы в AC-3..AC-7 TS |
| 2 | [Master HL §11 S2](../HL-MENTOR-2__llm_mentor_cli.md) (system prompt = topic + style) | ✅ | N/A для Phase B implementation; Phase C concern. `ChatMessage(String role, String content)` — wire-format DTO, не диктует структуру system content | Phase C получит готовый DTO для `new ChatMessage("system", topicAndStyleTemplate)` |
| 3 | [Master HL §11 S3](../HL-MENTOR-2__llm_mentor_cli.md) (provider-agnostic через env vars) | ✅ | Applied: `LlmProperties.baseUrl @NotBlank` без default'а в `application.yml` (`${OPENAI_BASE_URL}` без fallback) — fail-fast гарантирует явный выбор провайдера | TS AC-2 соблюдает |
| 4 | [RES iter1 D-R3](../research/iter1/RES.md) (Strict OpenAI DTO) | ✅ | Applied: `ChatCompletionRequest` включает `temperature`, `topP`, `maxTokens`, `stream` (optional); `ChatCompletionResponse` включает `usage`, `finish_reason`, `id`, `created` | Common-subset fallback не имплементирую — D-R3 рекомендует Strict |
| 5 | [RES iter1 H2 ✅](../research/iter1/RES.md) | ✅ | Applied: README получит **3** примера (OpenAI cloud, Ollama, LM Studio) — H2 confirmed что код одинаковый, только env vars меняются | Single code path в `OpenAiChatClient` |
| 6 | [RES iter1 SS2](../research/iter1/RES.md) (OpenAI cloud — эталон) | ✅ | Applied: при выборе DTO следую OpenAI naming (`finish_reason`, `prompt_tokens`); если Ollama расходится — поправлю в Phase C, не сейчас | DTO snake_case mapping через `@JsonProperty` |
| 7 | [RF Phase A FC18](../phase-a/RF__phase-a__persistence_foundation.md) (Boot 4 auto-configures RestClient.Builder) | ✅ | Applied: `LlmClientConfig` инжектит `RestClient.Builder` напрямую без `@Bean` декларации builder'а | Empirical confirmed Phase A |
| 8 | [KNOWLEDGE.md §1 D4](../../../KNOWLEDGE.md) (verify command) | ✅ | Applied: AC-11 gate = `./mvnw clean install` | Carry from Phase A |
| 9 | [CLAUDE.md Code Standards](../../../CLAUDE.md) (constructor injection, secrets via env) | ✅ | Applied: manual constructor для `OpenAiChatClient` (Recommendation 2); все секреты в `application.yml` через `${OPENAI_*}` placeholder'ы | TS AC-7 + AC-2 закрывают |
| 10 | [conventions.md §6](../../../.tfw/conventions.md) (scope budgets) | ✅ | Applied: 8 new + 4 modified = 12 ≤ 14 ✅; 8 = max_new_files exact | TS §4 явно соблюдает |
| 11 | [TECH_DEBT.md TD-1, TD-2](../../../TECH_DEBT.md) (compose.yaml, docker-compose dep) | ✅ | N/A для Phase B — `spring.docker.compose.enabled: false` уже выставлен Phase A; Phase B не трогает | TD остаётся открытым |

**NEW PV items found (additions to coordinator's citations):**

| # | Source | Item | Why relevant |
|---|--------|------|--------------|
| N1 | [TECH_DEBT.md TD-3](../../../TECH_DEBT.md) | Production `./data/` not auto-created | Phase B startup has same hazard (Risk #3 above) — if user runs `./mvnw spring-boot:run` без `mkdir -p data`, упадёт ДО LLM fail-fast. Phase C README quickstart должен закрыть. Зафиксирую как observation в RF §5 |
| N2 | [RF Phase A FC15](../phase-a/RF__phase-a__persistence_foundation.md) | xerial Timestamp ISO-8601 workaround | N/A для Phase B (нет DB ops в LLM client), но релевантно для Phase C если ChatService будет писать timestamps через repos — Phase A repos уже используют `Instant.toString()`, всё ок |
| N3 | [RF Phase A FC16](../phase-a/RF__phase-a__persistence_foundation.md) | `@Transactional` обязателен для INSERT + last_insert_rowid | N/A для Phase B (нет DB ops). Релевантно Phase C если ChatService coordинирует «save user message + save assistant message» — может потребоваться `@Transactional` на ChatService method |
| N4 | [RF Phase A REVIEW §1](../phase-a/REVIEW__phase-a__persistence_foundation.md) | Phase A reviewer прошёл с verdict APPROVE; Tests run: 8/8 на independent re-run | Phase B AC-11 ожидает что эти 8 тестов **остаются** зелёными после моих изменений — главное не сломать `EnglishAiMentorApplicationTests` при добавлении stub LLM props |

---

*ONB — MENTOR-2 / Phase B: LLM Client | 2026-05-10*
