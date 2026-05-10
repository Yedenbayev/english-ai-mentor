# HL — MENTOR-2 / Phase B: LLM Client

> **Date**: 2026-05-10
> **Author**: Coordinator (AI)
> **Status**: 📝 HL_DRAFT — Awaiting review (вместе с Phase B TS)
> **Parent HL**: [HL MENTOR-2](../HL-MENTOR-2__llm_mentor_cli.md) §4 Phase B
> **Research base**: [RES iter1](../research/iter1/RES.md) D-R3 (Strict OpenAI DTO) + H2 ✅ confirmed
> **Predecessor RF**: [RF Phase A](../phase-a/RF__phase-a__persistence_foundation.md) (📚 KNW — APPROVED)

---

## 1. Vision

Phase B создаёт **LLM-клиент**: типизированный POJO-контракт OpenAI Chat Completions API (`ChatCompletionRequest` / `ChatCompletionResponse` / `ChatMessage`), provider-agnostic свойства (`LlmProperties` под `app.llm.*`) с fail-fast валидацией, и тонкий синхронный клиент (`OpenAiChatClient`) поверх Spring `RestClient` с явными таймаутами и типизированной обработкой ошибок (`LlmException` + `LlmErrorKind` enum). После Phase B приложение валидирует LLM-секцию конфига при старте (отсутствует `OPENAI_API_KEY` → не стартует) и предоставляет Phase C готовый интерфейс `chat(List<ChatMessage>) → String` без знаний о провайдере.

**Impact:**
- **Phase C (Orchestration)** получает рабочий `OpenAiChatClient` бин и доменные DTO — `ChatService` строит `List<ChatMessage>` из `Session.systemPrompt + history + new user message` и вызывает один метод.
- **Учебная цель (Master HL §1):** ученик видит явный POST `/chat/completions`, явные DTO с полями `model/messages/choices/usage`, явные таймауты — никакой `ChatClient.prompt()` магии (Principle 1).
- **Provider-agnostic:** один и тот же бинарь работает поверх `api.openai.com`, Ollama (`http://localhost:11434/v1`), LM Studio (`http://localhost:1234/v1`) — переключение через 3 env vars (Principle 2).

> «Запустил unit-тест с MockRestServiceServer — он показывает точный JSON, который улетает в LLM, и точный JSON, который мы парсим обратно. Никакой инверсии: видно, что отправили, что получили».

## 2. Current State (As-Is)

| Компонент | State | Файлы |
|-----------|-------|-------|
| Persistence foundation | ✅ Phase A delivered (Liquibase + JdbcClient repos) | `session/Session.java`, `session/Message.java`, `session/*Repository.java` |
| `application.yml` | ✅ datasource SQLite + `web-application-type=none` + Hikari + Liquibase | `src/main/resources/application.yml` |
| `pom.xml` | ✅ `webmvc` + `restclient` + `liquibase` + `jdbc` + `sqlite-jdbc` + Lombok — **НЕТ** `validation` стартера | `pom.xml` |
| LLM-клиент | ❌ Отсутствует | — |
| `LlmProperties` | ❌ Отсутствует | — |
| Domain `MessageRole` | ✅ enum `{ SYSTEM, USER, ASSISTANT }` (nested в `Message` record) | `session/Message.java` |
| README | Стек + Task Board, **НЕТ** секции «LLM provider» | `README.md` |
| `EnglishAiMentorApplicationTests` | `@TestPropertySource` с file-based SQLite | `src/test/.../EnglishAiMentorApplicationTests.java` |

**Constraints (carry from Master HL §2):**
- Java 21, Spring Boot 4.0.6 / Spring 7. `RestClient` API + `MockRestServiceServer.bindTo(RestClient.Builder)` доступны (Spring 6.1+ feature, унаследовано).
- xerial sqlite-jdbc уже в pom (Phase A) — irrelevant для Phase B.
- Никаких high-level фреймворков (`spring-ai`, `langchain4j`, `openai-java`) — нарушение DoF 7 master HL.
- Phase B — `web-application-type=none` остаётся (Phase A запретил Tomcat).

## 3. Target State (To-Be)

| Аспект | As-Is | To-Be |
|--------|-------|-------|
| `pom.xml` | Без validation starter | + `spring-boot-starter-validation` (для `@NotBlank` на `LlmProperties`) |
| `application.yml` | Только `spring.*` блоки | + `app.llm.*` секция (`base-url`, `api-key`, `model`, `connect-timeout-ms`, `read-timeout-ms`) |
| `LlmProperties` | Нет | `@ConfigurationProperties("app.llm")` record + `@Validated` + `@NotBlank` + `@Pattern` (URL) + `@Min` (timeouts) |
| DTO | Нет | `ChatMessage`, `ChatCompletionRequest`, `ChatCompletionResponse` (с nested `Choice` + `Usage`) — Strict OpenAI DTO (D-R3) |
| Client | Нет | `OpenAiChatClient` поверх `RestClient` с base-url + bearer auth + явные таймауты; `chat(List<ChatMessage>) → String` |
| Error handling | Нет | `LlmException(LlmErrorKind kind, Integer httpStatus, String, Throwable)` + nested enum `{ AUTH, RATE_LIMIT, CLIENT_ERROR, SERVER, NETWORK, PARSING }` |
| RestClient bean | Auto-config builder, нет custom RestClient | `LlmClientConfig` создаёт типизированный `RestClient` с timeouts из `LlmProperties` (тестируется через `MockRestServiceServer.bindTo(RestClient.Builder)` override) |
| Unit tests | Нет LLM-тестов | `OpenAiChatClientTest` с `MockRestServiceServer`: happy path, 401, 429, 500, network error, malformed body |
| `README.md` | Нет «LLM provider» секции | + «## LLM provider» с env vars + 3 провайдера (OpenAI cloud, Ollama, LM Studio) |
| `EnglishAiMentorApplicationTests` | Только SQLite test props | + LLM test props (тест-stub значения для `app.llm.*`), чтобы context loaded после fail-fast валидации |
| `./mvnw clean install` | Зелёный (Phase A: 8 тестов) | Зелёный (Phase A: 8 + Phase B: ≥ 6 тестов) |

### 3.1 Result Visualization

**Outcome preview — что увидит executor после Phase B:**

```
$ unset OPENAI_API_KEY
$ ./mvnw -q spring-boot:run
...
Caused by: org.springframework.boot.context.properties.bind.validation.BindValidationException:
  Binding validation errors on app.llm
   - Field error on apiKey: rejected value [null]; codes [NotBlank.app.llm.apiKey,NotBlank.apiKey,NotBlank.java.lang.String,NotBlank];
     default message [must not be blank]
[ERROR] Application failed to start.   ← fail-fast (D-B2 / DoD master §10)

$ export OPENAI_API_KEY=sk-test
$ export OPENAI_BASE_URL=http://localhost:11434/v1
$ export OPENAI_MODEL=llama3.1:8b
$ ./mvnw test
...
[INFO] Running kz.mentor.englishaimentor.llm.OpenAiChatClientTest
[INFO]   shouldSendValidRequestAndParseResponse ........... PASSED   ← happy path JSON shape
[INFO]   shouldThrowAuthExceptionOn401 ..................... PASSED
[INFO]   shouldThrowRateLimitExceptionOn429 ................ PASSED
[INFO]   shouldThrowServerExceptionOn500 ................... PASSED
[INFO]   shouldThrowNetworkExceptionOnIoFail ............... PASSED
[INFO]   shouldThrowParsingExceptionOnMalformedBody ........ PASSED
[INFO] Tests run: 6, Failures: 0, Errors: 0, Skipped: 0
[INFO] BUILD SUCCESS
```

**Sample DTO shape (Strict OpenAI — D-R3) — что видно в коде:**

```java
record ChatCompletionRequest(
    String model,
    List<ChatMessage> messages,
    Double temperature,        // optional
    @JsonProperty("top_p") Double topP,
    @JsonProperty("max_tokens") Integer maxTokens,
    Boolean stream
) {}

record ChatCompletionResponse(
    String id,
    List<Choice> choices,
    Usage usage,
    String model,
    Long created
) {
    record Choice(int index, ChatMessage message, @JsonProperty("finish_reason") String finishReason) {}
    record Usage(@JsonProperty("prompt_tokens") int promptTokens,
                 @JsonProperty("completion_tokens") int completionTokens,
                 @JsonProperty("total_tokens") int totalTokens) {}
}

record ChatMessage(String role, String content) {}    // role: "system" | "user" | "assistant"
```

**Sample test (`MockRestServiceServer`) — что видно в тесте:**

```java
mockServer.expect(once(), requestTo("http://test.local/chat/completions"))
    .andExpect(method(HttpMethod.POST))
    .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer sk-test"))
    .andExpect(jsonPath("$.model").value("llama3.1:8b"))
    .andExpect(jsonPath("$.messages[0].role").value("system"))
    .andExpect(jsonPath("$.messages[1].role").value("user"))
    .andExpect(jsonPath("$.messages[1].content").value("Hi mentor"))
    .andRespond(withSuccess("""
        {"id":"x","model":"llama3.1:8b","created":1,
         "choices":[{"index":0,"message":{"role":"assistant","content":"Hello!"},"finish_reason":"stop"}],
         "usage":{"prompt_tokens":4,"completion_tokens":2,"total_tokens":6}}
        """, MediaType.APPLICATION_JSON));

String reply = client.chat(List.of(
    new ChatMessage("system", "You are an English mentor."),
    new ChatMessage("user", "Hi mentor")));

assertThat(reply).isEqualTo("Hello!");
mockServer.verify();
```

### 3.2 Value Flow

```
            ┌──────────────────────────────────────────────┐
ENV ──▶    │   3 env vars: OPENAI_BASE_URL / API_KEY /    │
            │   MODEL  →  application.yml  ${...} placeholders
            └────────────┬─────────────────────────────────┘
                         │ bind
                         ▼
            ┌──────────────────────────────────────────────┐
            │   LlmProperties (record, @Validated)         │
            │   @NotBlank baseUrl / apiKey / model         │
            │   @Pattern("^https?://.+") baseUrl           │
            │   @Min(1000) connectTimeoutMs / readTimeoutMs│
            │   ──────────  fail-fast at startup  ──────── │
            └────────────┬─────────────────────────────────┘
                         │ inject
                         ▼
            ┌──────────────────────────────────────────────┐
            │   LlmClientConfig                            │
            │   @Bean RestClient(baseUrl, default headers, │
            │     JdkClientHttpRequestFactory(timeouts))   │
            └────────────┬─────────────────────────────────┘
                         │ inject
                         ▼
            ┌──────────────────────────────────────────────┐
            │   OpenAiChatClient                           │
            │     chat(List<ChatMessage>) → String         │
            │       1. assemble ChatCompletionRequest      │
            │       2. POST /chat/completions              │
            │       3. parse ChatCompletionResponse        │
            │       4. extract choices[0].message.content  │
            │     errors → LlmException(kind, status, …)   │
            └────────────┬─────────────────────────────────┘
                         │
       ┌─────────────────┴─────────────────────────┐
       ▼                                           ▼
┌──────────────────┐                  ┌──────────────────┐
│ OpenAI cloud     │                  │ Ollama / LM      │
│ api.openai.com   │     same wire    │ Studio (local)   │
│ /v1/chat/comp    │     format       │ /v1/chat/comp    │
└──────────────────┘                  └──────────────────┘
```

| Step | Input | Transformation | Value |
|------|-------|---------------|-------|
| 1 | env vars | bind → `LlmProperties` + Bean Validation | Конфиг валиден ИЛИ приложение не стартует (fail-fast) |
| 2 | `LlmProperties` | `LlmClientConfig` собирает `RestClient` | Один типизированный клиент с timeouts + auth header |
| 3 | `List<ChatMessage>` от Phase C | `OpenAiChatClient.chat(...)` | Один HTTP-запрос, парсинг ответа, типизированные ошибки |
| 4 | LLM HTTP response (4xx/5xx/network) | catch → `LlmException(kind, status, msg)` | Phase C обрабатывает по `kind`, не парсит строки |

## 4. Phases

> N/A — это **сама** Phase B в multi-phase MENTOR-2. Полная схема фаз — в [Master HL §4](../HL-MENTOR-2__llm_mentor_cli.md).

**Зависимости:**
- **Requires:** Independent (можно параллельно с Phase A после research). Phase A фактически выполнена (📚 KNW), `application.yml` и `pom.xml` уже инициализированы — Phase B расширяет, не создаёт.
- **Blocks:** Phase C (зависит от RF Phase B — `OpenAiChatClient` API, `ChatMessage` DTO).
- **Shared files с Phase A:** `application.yml`, `pom.xml`, `EnglishAiMentorApplicationTests.java` — Phase B **только дополняет**, не модифицирует существующие `spring.*` блоки в yml и существующие тесты SQLite.
- **Cascade dependency:** Phase C TS пишется **после RF Phase B** — фактический интерфейс `OpenAiChatClient.chat(...)` берётся из RF.

## 5. Definition of Done (DoD)

- ✅ 1. `./mvnw clean install` зелёный без новых тестовых регрессий (Phase A 8 тестов остаются зелёными + Phase B ≥ 6 новых).
- ✅ 2. При `./mvnw spring-boot:run` без env var `OPENAI_API_KEY` (или `OPENAI_BASE_URL` / `OPENAI_MODEL`) приложение **НЕ стартует** с понятным сообщением о валидации `app.llm.*`. Никаких NPE / silent default к `api.openai.com`.
- ✅ 3. `LlmProperties` — `@ConfigurationProperties("app.llm")` с `@Validated`. `@NotBlank` на `baseUrl`, `apiKey`, `model`. `@Pattern("^https?://.+")` на `baseUrl`. `@Min(1000)` на `connectTimeoutMs` и `readTimeoutMs`.
- ✅ 4. DTO структура соответствует Master HL §4 Phase B D-B1 (Strict OpenAI): `ChatCompletionRequest(model, messages, temperature?, top_p?, max_tokens?, stream?)`, `ChatCompletionResponse(id, choices, usage, model, created)`, `Choice(index, message, finish_reason)`, `Usage(prompt_tokens, completion_tokens, total_tokens)`, `ChatMessage(role, content)`. Snake-case JSON-поля смаплены через `@JsonProperty`.
- ✅ 5. `OpenAiChatClient.chat(List<ChatMessage>)` отправляет POST `${app.llm.base-url}/chat/completions` с `Authorization: Bearer ${app.llm.api-key}` header и body Strict OpenAI request; парсит response и возвращает `choices[0].message.content`.
- ✅ 6. `LlmException` — `RuntimeException` с полем `LlmErrorKind kind` (nested enum: `AUTH | RATE_LIMIT | CLIENT_ERROR | SERVER | NETWORK | PARSING`) и `Integer httpStatus`. `OpenAiChatClient` маппит 401→AUTH, 429→RATE_LIMIT, 4xx→CLIENT_ERROR, 5xx→SERVER, IOException/timeout→NETWORK, JSON parsing failure→PARSING.
- ✅ 7. `OpenAiChatClientTest` (unit, `MockRestServiceServer.bindTo(RestClient.Builder)`): не менее 6 тестов — happy path с проверкой JSON request shape (jsonPath на `model`, `messages[].role`, `messages[].content`) + bearer auth header + парсинг `choices[0].message.content`; 401/429/4xx/5xx/network/malformed JSON → каждый бросает `LlmException` с правильным `kind`.
- ✅ 8. README содержит секцию `## LLM provider` с описанием 3 env vars и 3 примера: OpenAI cloud (`api.openai.com/v1`), Ollama (`http://localhost:11434/v1`), LM Studio (`http://localhost:1234/v1`).
- ✅ 9. Файловый бюджет: 4 modified + 8 new = 12 touched (`max_files_per_phase=14`, `max_new_files=8`).
- ✅ 10. Никаких высокоуровневых LLM-фреймворков в `pom.xml` (`spring-ai`, `langchain4j`, `openai-java`, `simple-openai` etc.) — нарушение DoF 7 master HL.
- ✅ 11. Никаких `@Autowired` на полях production-кода. Конструкторная инжекция через Lombok `@RequiredArgsConstructor` или явный constructor.
- ✅ 12. Никаких хардкодов `api.openai.com` или ключа в коде / `application.yml` без `${ENV}`-плейсхолдера (нарушение DoF 5 master HL). API key никогда не логируется (DEBUG включая) — никаких `log.debug("request body: {}", request)` где видно `Authorization`.

## 6. Definition of Failure (DoF)

- ❌ 1. `./mvnw clean install` падает.
- ❌ 2. Приложение стартует и продолжает работать без `OPENAI_API_KEY` (silent default). Нарушение D-B2 / DoD master §10.
- ❌ 3. Использован high-level фреймворк (Spring AI, LangChain4j, OpenAI-java) — нарушение DoF 7 master HL = REJECT (переписать с нуля).
- ❌ 4. Хардкод `api.openai.com` или API ключа в `application.yml` без `${ENV}` placeholder — нарушение DoF 5 master HL.
- ❌ 5. API ключ попадает в логи (`log.info`/`debug` ключа или `Authorization` header). Master HL §9 Risk «Утечка ключа в логи».
- ❌ 6. Ошибки LLM не типизированы — `OpenAiChatClient` бросает голый `RestClientException` или `RuntimeException` вместо `LlmException`.
- ❌ 7. Phase B модифицирует существующие `spring.*` блоки в `application.yml` или существующие SessionRepository/MessageRepository — выход за scope (Phase A territory).
- ❌ 8. `MockRestServiceServer` не binds корректно к `RestClient` (тест использует реальный network call) — нарушение test isolation.
- ❌ 9. Файловый бюджет нарушен (>8 new files без явного override от Coordinator).

**On failure:**
- DoF 1, 4, 5, 6 → REVISE Phase B (фиксим в той же фазе).
- DoF 2 → REVISE Phase B: проверить `@Validated` на `LlmProperties`, проверить что `spring-boot-starter-validation` в pom.
- DoF 3 → REJECT: удалить high-level dep, переписать на чистый `RestClient`.
- DoF 7 → REVISE: откатить out-of-scope изменения, передать как Phase C work.
- DoF 8 → REVISE: проверить, что `OpenAiChatClient` использует injected `RestClient.Builder` (а не создаёт свой), и что `MockRestServiceServer.bindTo(RestClient.Builder)` вызван до `client.chat(...)`.
- DoF 9 → коммуникация с Coordinator до RF.

## 7. Principles

Carry from Master HL §7 (все 8 принципов применимы) + phase-specific:

1–8. См. [Master HL §7](../HL-MENTOR-2__llm_mentor_cli.md). Особо для Phase B:
- **P1 (Обучение > удобство):** явные DTO record'ы, явный POST через `RestClient.post().body(...)`, явный парсинг — никакой `@AiClient` / `ChatClient.prompt()` магии.
- **P2 (OpenAI-compatible через env vars):** `LlmProperties` — единственный источник `base-url` / `api-key` / `model`. Никаких defaults на `api.openai.com`.
- **P5 (CLI без web):** `web-application-type=none` остаётся (наследовано от Phase A `application.yml`).
- **P6 (Конструкторная инжекция):** `OpenAiChatClient`, `LlmClientConfig` — конструктор-инжекция; `@Autowired` на полях запрещён.
- **P7 (Verify before RF):** `./mvnw clean install` обязателен для RF (DoD §1).

### 7.1 Quality Contract (carry from master HL §7.1)

Применяются 1:1:
- Секреты только через env var → `${OPENAI_API_KEY}` в `application.yml`. Никаких `application-local.yml` с реальным ключом в репо.
- Никаких `@Autowired` на полях. Lombok `@RequiredArgsConstructor` приветствуется.
- Никаких добавлений `spring-ai`, `langchain4j`, `openai-java`, `simple-openai`, `theokanning/openai-java` — в Phase B запрещены **жёстко** (это домен фазы).
- Никакого расширения scope «по дороге»: не добавлять `ChatService`, `SessionService`, CLI runner — это Phase C.
- Тесты — `MockRestServiceServer` поверх `RestClient.Builder`. Никаких реальных HTTP-запросов в unit-тестах.
- API key не логируется ни на каком уровне (включая stack traces — wrap так, чтобы exception message не содержал key).

### 7.2 Knowledge Citations

| # | Source | Item | How it applies |
|---|--------|------|----------------|
| 1 | [Master HL §4 Phase B](../HL-MENTOR-2__llm_mentor_cli.md) | D-B1, D-B2, D-B3 | Все архитектурные решения для Phase B зафиксированы — Phase B executor применяет 1:1 |
| 2 | [Master HL §11 S2](../HL-MENTOR-2__llm_mentor_cli.md) | «System prompt = тема + стиль (два независимых параметра)» | DTO `ChatMessage(role, content)` — `system` сообщение получит склейку topic+style от Phase C; Phase B не диктует формат, только обеспечивает wire-DTO |
| 3 | [Master HL §11 S3](../HL-MENTOR-2__llm_mentor_cli.md) | «OpenAI-compatible через env vars, не привязка к api.openai.com» | `LlmProperties.baseUrl` обязателен; default'а нет (`@NotBlank`) — fail-fast гарантирует, что user явно выбрал провайдера |
| 4 | [RES iter1 D-R3](../research/iter1/RES.md) | Strict OpenAI DTO | Решение `usage`/`finish_reason`/`temperature` включены — Ollama-compat поддерживает |
| 5 | [RES iter1 H2 ✅](../research/iter1/RES.md) | Common subset работает у OpenAI/Ollama/LM Studio | README §LLM provider даёт 3 примера; код один |
| 6 | [RES iter1 SS2](../research/iter1/RES.md) | OpenAI cloud — эталон-схема, локальные провайдеры — secondary | При расхождениях форматов следуем OpenAI; фолбэк не реализуем в Phase B |
| 7 | [RF Phase A FC18](../phase-a/RF__phase-a__persistence_foundation.md) | Spring Boot 4.0.6 auto-configures `RestClient.Builder` (поведение auto-config'ов стабильно) | Phase B полагается на `RestClient.Builder` injection без `@Bean` декларации (для билдера); custom `RestClient` инстанс с timeouts создаётся в `LlmClientConfig` |
| 8 | [KNOWLEDGE.md §1 D4](../../../KNOWLEDGE.md) | Verify: `./mvnw clean install` | DoD §1 |
| 9 | [CLAUDE.md Code Standards](../../../CLAUDE.md) | Конструкторная инжекция, секреты через env | Quality Contract §7.1 |
| 10 | [conventions.md §6](../../../.tfw/conventions.md) | Scope budgets (max_files_per_phase=14, max_new_files=8) | DoD §9 |
| 11 | [TECH_DEBT.md TD-1, TD-2](../../../TECH_DEBT.md) | `compose.yaml` пустой, `docker-compose.enabled=false` уже выставлен | Phase B не трогает — наследует state Phase A |

## 8. Dependencies

| Dependency | Status |
|------------|--------|
| Spring Boot 4.0.6 starter parent | ✅ |
| `spring-boot-starter-restclient` | ✅ (в `pom.xml` уже) |
| `spring-boot-starter-validation` | ⬜ — Phase B delivers (для `@NotBlank`/`@Pattern`/`@Min` на `LlmProperties`) |
| `spring-boot-starter-restclient-test` | ✅ (в `pom.xml` test scope, уже) — даёт `MockRestServiceServer` |
| Lombok | ✅ |
| Master HL approved | ✅ |
| RES iter1 H2 confirmed | ✅ |
| RF Phase A | ✅ APPROVED (📚 KNW) |
| OpenAI-compatible endpoint для ручного smoke-test | ⬜ — необязателен в Phase B (unit-тесты на mock); опционально executor может прогнать ручной smoke против Ollama |

## 9. Risks

| Risk | Probability | Impact | Mitigation |
|------|-------------|--------|------------|
| `MockRestServiceServer.bindTo(RestClient.Builder)` несовместим со Spring 7 / Boot 4.0.6 (regression в test-helper) | Low | High | Empirical-verify: первый тест `OpenAiChatClientTest.shouldSendValidRequestAndParseResponse` — gate. Fallback: WireMock (требует +1 test dep) или вручную через `ClientHttpRequestFactory` mock. Документировать deviation в RF |
| Spring 6.1+ `RestClient` с `@ConfigurationProperties` записями — bean validation не срабатывает на record properties | Low | Medium | Фолбэк: переписать `LlmProperties` как класс с Lombok `@Getter` + явный constructor (+ `@Validated` остаётся). Проверка: `EnglishAiMentorApplicationTests` без LLM env vars должен падать context load с `BindValidationException` |
| `JdkClientHttpRequestFactory` (default Spring 7 RestClient) не поддерживает `connectTimeout`/`readTimeout` через `Duration` API в этой минор-версии | Low | Medium | Альтернатива: `SimpleClientHttpRequestFactory` (HttpURLConnection) — поддерживает `setConnectTimeout(int)`/`setReadTimeout(int)`. Executor выбирает в TS § Technical Guidance |
| API ключ попадает в exception message, бросаемый downstream-кодом (например, при `RestClient` URL parse errors) | Medium | High | `OpenAiChatClient` оборачивает все `RestClient`-throwables в `LlmException` с message **без** body/headers — только status + provider message. Никакого `e.getMessage()` где может оказаться header dump |
| Ollama 401/429 семантика отличается от OpenAI cloud (например, Ollama не возвращает 429) | Low | Low | Test покрывает HTTP status кодами, не provider-specific behavior. Если Ollama возвращает 500 вместо 401 — это попадёт в `kind=SERVER`, что приемлемо для MVP |
| `EnglishAiMentorApplicationTests` сломается после добавления `@Validated LlmProperties` (context load fails из-за отсутствующих env vars в test scope) | High | Low | TS обязывает добавить `@TestPropertySource` с stub-значениями `app.llm.*` в этот test class — это cross-phase modification, явно учтённая в file budget |
| Phase B executor добавляет `OpenAiChatClient` методы кроме `chat(...)` (например, `embed(...)`, `models()`) | Medium | Low | TS Out of Scope явно запрещает; budget overflow → coord notify |

## 10. RESEARCH Case

**Research complete для архитектуры Phase B.** Iter1 D-R3 + H2 ✅ confirmed закрыли провайдер-протокольную часть. Остаются TS-level детали (mock test framework, timeout API), которые executor разрешает в Technical Guidance/RF.

### Blind Spots (resolved или TS-level)
- ~~OpenAI Chat Completions wire format~~ — closed by iter1 H2 confirmed (Strict superset работает у Ollama-compat).
- ~~Strict vs Common subset~~ — closed by iter1 D-R3 (Strict с fallback на Common).
- TS-level: `MockRestServiceServer.bindTo(RestClient.Builder)` совместимость со Spring 7 — empirical verify в первом тесте, не блокер архитектуры.
- TS-level: какой `ClientHttpRequestFactory` использовать для timeouts (`JdkClientHttpRequestFactory` vs `SimpleClientHttpRequestFactory` vs Apache HttpComponents) — Technical Guidance в TS даст 1-2 опции, executor выбирает.

### Hypotheses

| # | Hypothesis | Status |
|---|------------|--------|
| _(closed by Master research iter1 — none open для Phase B)_ | — | — |

### Empirical-Verify (handled by executor, NOT next research iteration)

- **Q-B1:** `MockRestServiceServer.bindTo(RestClient.Builder).build()` корректно перехватывает HTTP-запросы из `RestClient` инстанса, построенного из этого builder'а в `LlmClientConfig`. Если первый тест happy-path не проходит — fallback на explicit `ClientHttpRequestFactory` mock либо WireMock. Записать в RF §6 как fact candidate.
- **Q-B2:** `@ConfigurationProperties` + `@Validated` на Java record (Spring Boot 4.0.6) корректно ловит `@NotBlank` нарушения на старте. Если поведение не работает — fallback на класс с явным constructor. Записать в RF §6.

### Risks of Not Researching

N/A — research для Phase B архитектуры завершён в iter1.

### Why Not Just...?

- **Why not Spring AI `ChatClient`?** — DoF 7 master HL: «Использован high-level фреймворк, скрывающий учебную цель». REJECT, не negotiable.
- **Why not OpenAI-java SDK (theokanning)?** — Master HL §10 H2 ✅ confirmed: common-subset DTO в ~3 record'ах достаточен; SDK тащит свои DTO + retrofit2/okhttp transitive. Принцип P1.
- **Why not WebClient (reactive)?** — CLI MVP синхронный, REPL читает stdin блокирующе. WebClient добавляет complexity (Mono/Flux) без выгоды. `RestClient` — синхронный аналог, идеально подходит.
- **Why not skip `LlmException`, just throw `RestClientException`?** — Phase C нужно distinguish AUTH (показать «ключ невалиден») от NETWORK (показать «провайдер недоступен») от RATE_LIMIT (показать «подожди»). Без typed kind придётся парсить status string — хрупко.
- **Why not bean validation сразу через Spring `Validator` interface (без `spring-boot-starter-validation`)?** — Q1=A: канонический Spring-путь предпочтён за стандартность; +1 dep приемлем. Альтернатива (manual `@PostConstruct`) была отклонена на этапе clarifying questions.

## 11. Strategic Insights (Planning)

> Carry forward от Master HL §11 (S1-S12). Phase B planning сессия не имела briefing turns с user (clarifying-вопросы Q1-Q4 — это TS-level decisions, не human-sourced domain insights). 

| # | Insight | Category | Source |
|---|---------|----------|--------|
| _(none new — все актуальные carried from [Master HL §11](../HL-MENTOR-2__llm_mentor_cli.md))_ | — | — | — |

> Особо релевантны для Phase B: S2 (system prompt = topic + style — Phase B обеспечивает wire-DTO для system message), S3 (provider-agnostic через env vars — `LlmProperties` без defaults), SS2 (OpenAI cloud — эталон, локальные — secondary — DTO построен под OpenAI strict, fallback не реализуем).

---

*HL — MENTOR-2 / Phase B: LLM Client | 2026-05-10*
