# TS — MENTOR-2 / Phase B: LLM Client

> **Date**: 2026-05-10
> **Author**: Coordinator (AI)
> **Status**: 🟡 TS_DRAFT — Awaiting approval
> **Parent HL**: [Phase B HL](HL__phase-b__llm_client.md) → [Master HL](../HL-MENTOR-2__llm_mentor_cli.md)
> **Predecessor RF**: [RF Phase A](../phase-a/RF__phase-a__persistence_foundation.md) (📚 KNW — APPROVED)
> **Research base**: [RES iter1](../research/iter1/RES.md) D-R3 + H2 ✅

---

## 1. Objective

Phase B создаёт LLM-клиент: добавляет `spring-boot-starter-validation` в `pom.xml`, расширяет `application.yml` секцией `app.llm.*` (3 env vars + 2 timeouts), создаёт типизированный POJO-контракт OpenAI Chat Completions API (`ChatMessage`, `ChatCompletionRequest`, `ChatCompletionResponse` с nested `Choice`/`Usage` — Strict OpenAI per D-B1), `@Validated` `LlmProperties` с fail-fast валидацией на старте (D-B2), `LlmException` с nested `LlmErrorKind` enum (Q2=A grouping per D-A8), `LlmClientConfig` с `RestClient` bean (явные таймауты per D-B3), и `OpenAiChatClient.chat(List<ChatMessage>) → String`. Включает unit-тест на `MockRestServiceServer` (≥ 6 сценариев) и обновляет `EnglishAiMentorApplicationTests` stub-значениями `app.llm.*`. README получает секцию `## LLM provider`. После Phase B приложение fail-fast'ит без env vars; Phase C получает готовый бин клиента и DTO для оркестрации.

## 2. Scope

### In Scope
- Добавить **`spring-boot-starter-validation`** в `pom.xml` (Q1=A). Без version — managed by parent BOM 4.0.6.
- Расширить **`application.yml`** секцией `app:\n  llm:\n    base-url / api-key / model / connect-timeout-ms / read-timeout-ms` с `${ENV:default}` placeholder'ами. **НЕ** трогать существующие `spring.*` блоки (Phase A territory).
- Создать **8 новых файлов** в новом пакете `kz.mentor.englishaimentor.llm` (см. §4).
- Модифицировать **`EnglishAiMentorApplicationTests`** — добавить stub `app.llm.*` properties, чтобы context load прошёл при отсутствии env vars в test-scope.
- Дополнить **`README.md`** секцией `## LLM provider` с 3 env vars + 3 примера (OpenAI cloud, Ollama, LM Studio).
- Unit-тест `OpenAiChatClientTest` — `MockRestServiceServer.bindTo(RestClient.Builder)`, минимум 6 сценариев (happy path + 401 + 429 + 5xx + network + malformed JSON).

### Out of Scope
- `ChatService`, `SessionService`, CLI runner, command parser, system prompt template, integration с `SessionRepository`/`MessageRepository` — Phase C.
- Streaming responses (SSE) — Phase D или later. MVP блокирующий `String chat(...)`.
- Retry / circuit breaker (Resilience4j, Spring Retry) — out-of-scope для MVP.
- Token-usage логирование в БД, summarization, truncation — out-of-scope (Master HL §9 acknowledged limitation).
- Поддержка endpoint'ов кроме `/chat/completions` (`/embeddings`, `/models`, `/completions` legacy) — `OpenAiChatClient` имеет **только** метод `chat(...)`.
- Хранение `system_prompt` в `sessions` таблице — Phase C решает (derive ↔ store).
- Логирование request/response body на DEBUG-уровне — **запрещено** (Master HL §9 Risk: утечка ключа). DEBUG-логи допустимы только для status code и `kind` ошибки.

## 3. Principles Check

| # | Principle (from HL §7) | Enforced by | Gate |
|---|------------------------|-------------|------|
| P1 | Обучение > удобство (явные DTO, явный POST, явный парсинг) | AC-4, AC-7 | Code review: `RestClient.post().uri(...).body(...).retrieve().body(ChatCompletionResponse.class)` явно виден; нет `@AiClient` / `ChatClient.prompt()` |
| P2 | OpenAI-compatible через env vars | AC-2, AC-3, AC-9 | `LlmProperties.baseUrl` без default'а; `application.yml` использует `${OPENAI_BASE_URL}` без хардкод-fallback на `api.openai.com` |
| P3 | Сессия = system prompt + история | N/A | Phase C концерн — Phase B обеспечивает только wire-DTO `ChatMessage(role, content)` |
| P4 | Persistence first-class | N/A | Phase A territory; Phase B не трогает persistence |
| P5 | CLI без web | AC-2 | `application.yml` не трогает `spring.main.web-application-type` (унаследовано Phase A `none`) |
| P6 | Конструкторная инжекция | AC-6, AC-7 | `OpenAiChatClient` и `LlmClientConfig` через `@RequiredArgsConstructor` (Lombok) или явный constructor; нет `@Autowired` на полях |
| P7 | Verify before RF | AC-11 | `./mvnw clean install` зелёный |
| P8 | Артефакты RU, идентификаторы EN | AC-4, AC-10 | Имена пакетов/классов/полей DTO — английский (`baseUrl`, `apiKey`, `chatCompletionRequest`); README русский, но code identifiers в snippet'ах английские |

## 4. Affected Files

| File | Action | Description |
|------|--------|-------------|
| `pom.xml` | MODIFY | + `<dependency>spring-boot-starter-validation</dependency>` (without version, managed by parent BOM) |
| `src/main/resources/application.yml` | MODIFY | + `app.llm.*` секция: `base-url`, `api-key`, `model`, `connect-timeout-ms`, `read-timeout-ms` с `${OPENAI_*}` env placeholder'ами. **НЕ** трогать `spring.*` блоки |
| `README.md` | MODIFY | + раздел `## LLM provider` после раздела `## Команды`, перед `## Методология`. Содержит описание 3 env vars и 3 примера (OpenAI cloud, Ollama, LM Studio) |
| `src/test/java/kz/mentor/englishaimentor/EnglishAiMentorApplicationTests.java` | MODIFY | + добавить в существующий `@TestPropertySource` (или вторую аннотацию) stub-значения: `app.llm.base-url=http://test.local`, `app.llm.api-key=test-key`, `app.llm.model=test-model`. Без этого context load упадёт после введения `@Validated LlmProperties` |
| `src/main/java/kz/mentor/englishaimentor/llm/ChatMessage.java` | CREATE | record `ChatMessage(String role, String content)` — wire-format DTO, role строкой (`"system"`/`"user"`/`"assistant"`). НЕ путать с domain enum `MessageRole` из `session/Message.java` |
| `src/main/java/kz/mentor/englishaimentor/llm/ChatCompletionRequest.java` | CREATE | record с полями `model`, `messages` (List<ChatMessage>), `temperature` (Double, optional), `topP` (Double, `@JsonProperty("top_p")`), `maxTokens` (Integer, `@JsonProperty("max_tokens")`), `stream` (Boolean, optional) |
| `src/main/java/kz/mentor/englishaimentor/llm/ChatCompletionResponse.java` | CREATE | record `ChatCompletionResponse(String id, List<Choice> choices, Usage usage, String model, Long created)` + **nested** records `Choice(int index, ChatMessage message, @JsonProperty("finish_reason") String finishReason)` и `Usage(@JsonProperty("prompt_tokens") int promptTokens, @JsonProperty("completion_tokens") int completionTokens, @JsonProperty("total_tokens") int totalTokens)` |
| `src/main/java/kz/mentor/englishaimentor/llm/LlmProperties.java` | CREATE | `@ConfigurationProperties("app.llm")` `@Validated` record с `@NotBlank` baseUrl/apiKey/model, `@Pattern("^https?://.+")` baseUrl, `@Min(1000)` connectTimeoutMs/readTimeoutMs. Регистрируется через `@EnableConfigurationProperties(LlmProperties.class)` в `LlmClientConfig` |
| `src/main/java/kz/mentor/englishaimentor/llm/LlmException.java` | CREATE | `class LlmException extends RuntimeException` + **nested** `enum LlmErrorKind { AUTH, RATE_LIMIT, CLIENT_ERROR, SERVER, NETWORK, PARSING }`. Поля: `LlmErrorKind kind`, `Integer httpStatus` (nullable for NETWORK/PARSING). Конструкторы: `(kind, httpStatus, message, cause)` и `(kind, message, cause)` |
| `src/main/java/kz/mentor/englishaimentor/llm/LlmClientConfig.java` | CREATE | `@Configuration @EnableConfigurationProperties(LlmProperties.class)`. `@Bean RestClient llmRestClient(RestClient.Builder, LlmProperties)` — собирает с `baseUrl`, default `Authorization: Bearer ${apiKey}` header, `JdkClientHttpRequestFactory` (или `SimpleClientHttpRequestFactory` — executor выбирает, см. §6) с `connectTimeout` и `readTimeout` из properties |
| `src/main/java/kz/mentor/englishaimentor/llm/OpenAiChatClient.java` | CREATE | `@Component @RequiredArgsConstructor`. Конструктор инжектит `RestClient llmRestClient` (qualifier по bean name) и `LlmProperties`. Метод `String chat(List<ChatMessage> messages)`: собирает `ChatCompletionRequest`, POST `/chat/completions`, парсит response, возвращает `choices.get(0).message().content()`. Все `RestClientResponseException` / `RestClientException` / `IOException` / `ResourceAccessException` обёрнуты в `LlmException` с правильным `kind` |
| `src/test/java/kz/mentor/englishaimentor/llm/OpenAiChatClientTest.java` | CREATE | Unit-тест. Использует `@SpringBootTest` (или `@SpringJUnitConfig` для облегчения) + `@TestPropertySource` со stub `app.llm.*`. `MockRestServiceServer.bindTo(RestClient.Builder).build()` — сервер привязан к builder'у, из которого `LlmClientConfig` собирает `llmRestClient`. ≥ 6 тестов: happy path с `jsonPath` assertions + bearer header + parse `choices[0].message.content`; 401 → AUTH; 429 → RATE_LIMIT; 5xx → SERVER; network → NETWORK; malformed JSON → PARSING |

**Budget:** 8 new files, 4 modifications. Limits: `max_files_per_phase=14` ✅ (12 touched), `max_new_files=8` ✅ (exactly), `max_loc≤1200` ✅ (estimate ~420), `max_modified_files=12` ✅ (4 modify).

**Self-check listing для executor:**

```
pom.xml                                                       [MODIFY]
src/main/resources/application.yml                            [MODIFY]
README.md                                                     [MODIFY]
src/test/java/kz/mentor/englishaimentor/
  EnglishAiMentorApplicationTests.java                        [MODIFY]
src/main/java/kz/mentor/englishaimentor/llm/
  ChatMessage.java                                            [NEW 1]
  ChatCompletionRequest.java                                  [NEW 2]
  ChatCompletionResponse.java  (+ nested Choice + Usage)      [NEW 3]
  LlmProperties.java                                          [NEW 4]
  LlmException.java  (+ nested LlmErrorKind enum)             [NEW 5]
  LlmClientConfig.java                                        [NEW 6]
  OpenAiChatClient.java                                       [NEW 7]
src/test/java/kz/mentor/englishaimentor/llm/
  OpenAiChatClientTest.java                                   [NEW 8]
```

Total: **4 modify + 8 new = 12 touched files**. New-files count = **8 exactly**.

## 5. Acceptance Criteria

> Каждый AC независимо verifiable. `[depends: AC-X]` — executor проверяет prerequisite до dependent.

### AC-1: pom.xml adds validation starter without conflicts
`spring-boot-starter-validation` добавлен в `<dependencies>`, без явной version (managed by parent BOM 4.0.6). Никаких conflicts / mediation warnings.
- [ ] `pom.xml` содержит `<dependency><groupId>org.springframework.boot</groupId><artifactId>spring-boot-starter-validation</artifactId></dependency>` без `<version>`.
- [ ] `./mvnw -q dependency:tree | grep validation` показывает starter версии 4.0.6.
- [ ] Никаких WARN'ов о dependency mediation.
- [ ] Высокоуровневые LLM-зависимости отсутствуют: `grep -E "spring-ai|langchain4j|openai-java|simple-openai|theokanning" pom.xml` — empty.

Gate: `./mvnw -q dependency:tree` + `grep`.

### AC-2: application.yml has app.llm.* section [depends: AC-1]
`application.yml` дополнен секцией `app.llm.*` с 5 properties через env placeholder'ы; существующие `spring.*` блоки **не изменены**.
- [ ] `app.llm.base-url: ${OPENAI_BASE_URL}` (без default — fail-fast если env не задан).
- [ ] `app.llm.api-key: ${OPENAI_API_KEY}` (без default — fail-fast).
- [ ] `app.llm.model: ${OPENAI_MODEL}` (без default — fail-fast).
- [ ] `app.llm.connect-timeout-ms: ${LLM_CONNECT_TIMEOUT_MS:10000}` (default 10s).
- [ ] `app.llm.read-timeout-ms: ${LLM_READ_TIMEOUT_MS:60000}` (default 60s).
- [ ] Никаких хардкодов `api.openai.com` или ключа в yml (DoF master §5).
- [ ] Существующие `spring.*` блоки (datasource, liquibase, main, docker) **не изменены** (diff показывает только additions в новом `app:` блоке).

Gate: `diff` против Phase A `application.yml`; `grep -E "api\.openai\.com|sk-[a-zA-Z0-9]" application.yml` — empty.

### AC-3: LlmProperties record validates on startup [depends: AC-1, AC-2]
`LlmProperties` — record с `@ConfigurationProperties("app.llm")` + `@Validated` + bean validation аннотации. Регистрируется через `@EnableConfigurationProperties` (в `LlmClientConfig`).
- [ ] `LlmProperties` — Java record с компонентами `String baseUrl, String apiKey, String model, int connectTimeoutMs, int readTimeoutMs`.
- [ ] Аннотации: `@ConfigurationProperties(prefix = "app.llm")`, `@Validated`.
- [ ] `@NotBlank` на `baseUrl`, `apiKey`, `model`.
- [ ] `@Pattern(regexp = "^https?://.+")` на `baseUrl`.
- [ ] `@Min(1000)` на `connectTimeoutMs` и `readTimeoutMs`.
- [ ] Никаких `@Autowired` (не применимо — record).
- [ ] `LlmClientConfig` (или эквивалентный `@Configuration`) содержит `@EnableConfigurationProperties(LlmProperties.class)`.

Gate: code review; `grep -E "@NotBlank|@Pattern|@Min" LlmProperties.java` показывает ≥ 5 матчей.

### AC-4: DTOs match Strict OpenAI schema [depends: AC-1]
DTO record'ы соответствуют Master HL §4 Phase B D-B1 (Strict OpenAI). Snake-case JSON-поля смаплены через `@JsonProperty`.
- [ ] `ChatMessage(String role, String content)` — поля без `@JsonProperty` (camelCase = snake_case = wire format).
- [ ] `ChatCompletionRequest` — record с полями: `model` (String), `messages` (List<ChatMessage>), `temperature` (Double, nullable/optional), `topP` (Double + `@JsonProperty("top_p")`), `maxTokens` (Integer + `@JsonProperty("max_tokens")`), `stream` (Boolean, optional). Jackson сериализует `null` поля как пропущенные (Spring Boot default `Include.NON_NULL` либо явная аннотация на класс) — иначе Ollama может отклонить body.
- [ ] `ChatCompletionResponse(String id, List<Choice> choices, Usage usage, String model, Long created)`.
- [ ] **Nested** `Choice(int index, ChatMessage message, @JsonProperty("finish_reason") String finishReason)`.
- [ ] **Nested** `Usage(@JsonProperty("prompt_tokens") int promptTokens, @JsonProperty("completion_tokens") int completionTokens, @JsonProperty("total_tokens") int totalTokens)`.
- [ ] Никаких JPA-аннотаций (`grep -r "javax.persistence\|jakarta.persistence" src/main/java/kz/mentor/englishaimentor/llm` — empty).
- [ ] Все DTO-классы в пакете `kz.mentor.englishaimentor.llm`; **НЕ** в `session/`.
- [ ] Имена полей и классов на английском.

Gate: code review; `grep -c "@JsonProperty" ChatCompletionRequest.java ChatCompletionResponse.java` ≥ 5.

### AC-5: LlmException with nested LlmErrorKind enum [depends: AC-1]
`LlmException` — `RuntimeException` с typed `kind`. Enum nested per D-A8 grouping pattern (как `MessageRole` в `Message`).
- [ ] `LlmException extends RuntimeException`.
- [ ] Поля: `private final LlmErrorKind kind;`, `private final Integer httpStatus;` (nullable).
- [ ] Конструкторы: `LlmException(LlmErrorKind kind, Integer httpStatus, String message, Throwable cause)` и удобный `LlmException(LlmErrorKind kind, String message, Throwable cause)` (httpStatus = null).
- [ ] Getters для `kind` и `httpStatus` (Lombok `@Getter` или явные).
- [ ] **Nested** `public enum LlmErrorKind { AUTH, RATE_LIMIT, CLIENT_ERROR, SERVER, NETWORK, PARSING }` внутри `LlmException`.
- [ ] Message конструктора **не должен** содержать `Authorization` header или request body. Только `kind` + status + provider message (если безопасен).

Gate: code review.

### AC-6: LlmClientConfig builds RestClient with timeouts [depends: AC-3]
`LlmClientConfig` — `@Configuration` создаёт named bean `llmRestClient` с baseUrl, default Authorization header, явные таймауты из `LlmProperties`.
- [ ] `@Configuration @EnableConfigurationProperties(LlmProperties.class)`.
- [ ] `@Bean public RestClient llmRestClient(RestClient.Builder builder, LlmProperties props)` — конструкторно инжектит builder и properties.
- [ ] Сборка использует `RestClient.Builder` (получен через DI), вызывает `.baseUrl(props.baseUrl())`, `.defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + props.apiKey())`, `.requestFactory(<factory с timeouts>)`, `.build()`.
- [ ] Request factory — `JdkClientHttpRequestFactory` ИЛИ `SimpleClientHttpRequestFactory` (executor выбирает, см. §6 Technical Guidance) с `connectTimeout = props.connectTimeoutMs()` и `readTimeout = props.readTimeoutMs()`.
- [ ] Bean имя `llmRestClient` (важно: общий `RestClient.Builder` в context'е может быть использован другими частями — Phase C может иметь свои HTTP-клиенты).
- [ ] Никаких `@Autowired` на полях.

Gate: code review.

### AC-7: OpenAiChatClient.chat sends valid request and parses response [depends: AC-4, AC-5, AC-6]
`OpenAiChatClient` использует injected `llmRestClient` для POST `/chat/completions`, маппит исключения в `LlmException`.
- [ ] `@Component @RequiredArgsConstructor` (или manual constructor); конструкторно инжектит `@Qualifier("llmRestClient") RestClient llmRestClient` и `LlmProperties llmProperties`.
- [ ] Сигнатура: `public String chat(List<ChatMessage> messages)`.
- [ ] Internal flow: `var request = new ChatCompletionRequest(llmProperties.model(), messages, null, null, null, null);` → `llmRestClient.post().uri("/chat/completions").body(request).retrieve().body(ChatCompletionResponse.class)` → return `response.choices().get(0).message().content()`.
- [ ] Если `response.choices()` пустой/null — бросить `LlmException(PARSING, "empty choices", null)`.
- [ ] Маппинг ошибок:
  - `HttpClientErrorException.Unauthorized` (401) → `LlmException(AUTH, 401, "...", e)`.
  - `HttpClientErrorException.TooManyRequests` (429) → `LlmException(RATE_LIMIT, 429, ...)`.
  - Прочие `HttpClientErrorException` (4xx) → `LlmException(CLIENT_ERROR, status, ...)`.
  - `HttpServerErrorException` (5xx) → `LlmException(SERVER, status, ...)`.
  - `ResourceAccessException` (IO/timeout) → `LlmException(NETWORK, null, ...)`.
  - `RestClientException` для JSON parse failure → `LlmException(PARSING, null, ...)`.
- [ ] Exception messages **не содержат** `Authorization` header, body, ключ.
- [ ] Никаких `log.debug("body: {}", request)` или эквивалентов где может оказаться bearer (Master HL §9 Risk).

Gate: code review + AC-8 test verifies behaviour.

### AC-8: OpenAiChatClientTest covers ≥6 scenarios on MockRestServiceServer [depends: AC-7]
Unit-тест с `MockRestServiceServer.bindTo(RestClient.Builder)` — 6 тестов покрывают happy path + 5 error kinds.
- [ ] Test class в `kz.mentor.englishaimentor.llm` пакете; `@SpringBootTest` или `@SpringJUnitConfig(classes = LlmClientConfig.class)` + `@TestPropertySource` со stub `app.llm.*` (`base-url=http://test.local`, `api-key=test-key`, `model=test-model`, `connect-timeout-ms=1000`, `read-timeout-ms=2000`).
- [ ] `MockRestServiceServer` инициализируется через `bindTo(RestClient.Builder)` в `@BeforeEach` — server привязан к **тому же** builder, который `LlmClientConfig` использует для сборки `llmRestClient` bean. (См. §6 Technical Guidance — детали привязки.)
- [ ] **Test 1 (happy path):** `mockServer.expect().andExpect(method POST).andExpect(jsonPath("$.model").value("test-model")).andExpect(jsonPath("$.messages[0].role").value("system")).andExpect(jsonPath("$.messages[1].role").value("user")).andExpect(jsonPath("$.messages[1].content").value("Hi")).andExpect(header(AUTHORIZATION, "Bearer test-key"))` → `andRespond(withSuccess(<valid JSON>, APPLICATION_JSON))`. `client.chat(...)` возвращает `choices[0].message.content`. `mockServer.verify()`.
- [ ] **Test 2 (401 → AUTH):** mock респонд 401 → `assertThatThrownBy(() -> client.chat(...)).isInstanceOf(LlmException.class).extracting("kind").isEqualTo(LlmErrorKind.AUTH)`.
- [ ] **Test 3 (429 → RATE_LIMIT):** аналогично.
- [ ] **Test 4 (500 → SERVER):** аналогично.
- [ ] **Test 5 (network → NETWORK):** `andRespond(withException(new IOException("simulated")))` или эквивалент; expected `kind = NETWORK`.
- [ ] **Test 6 (malformed JSON → PARSING):** mock респонд `withSuccess("{not valid json", APPLICATION_JSON)` или JSON с пустым `choices`; expected `kind = PARSING`.
- [ ] **Test extra (recommended):** проверка, что ключ **не утекает** в exception message — `assertThat(exception.getMessage()).doesNotContain("test-key").doesNotContain("Bearer")`.
- [ ] Все 6+ тестов зелёные. Никаких реальных network-запросов (никаких `localhost:11434` / `api.openai.com`).

Gate: `./mvnw test -Dtest=OpenAiChatClientTest` зелёный; `grep -E "127\.0\.0\.1|localhost:|api\.openai" src/test/java/.../OpenAiChatClientTest.java` — only `http://test.local` (mock URI).

### AC-9: Fail-fast at startup without env vars [depends: AC-3]
Без env vars `OPENAI_*` приложение **НЕ стартует**, бросая `BindValidationException` (или эквивалент) на старте Spring context'а.
- [ ] `EnglishAiMentorApplicationTests` (модифицирован) включает stub-значения `app.llm.*` через `@TestPropertySource` — context loads успешно (этот тест Phase A не должен сломаться).
- [ ] **Manual verify (RF §6 fact candidate):** `unset OPENAI_API_KEY OPENAI_BASE_URL OPENAI_MODEL` и `./mvnw -q spring-boot:run` падает с понятной ошибкой (упоминающей `app.llm` и/или `apiKey`/`baseUrl`/`model` field). Лог-фрагмент копируется в RF §6.
- [ ] **Manual verify (RF §6):** аналогично, если задан `OPENAI_API_KEY` но **без** `OPENAI_BASE_URL` — тоже падает (валидация per-field).
- [ ] **Manual verify (RF §6):** если `OPENAI_BASE_URL=not-a-url` — падает с `@Pattern` violation на `baseUrl`.
- [ ] Никаких NPE / silent default к `api.openai.com` или к пустой строке.

Gate: ручной запуск executor'ом, лог в RF §6 fact candidate. Не блокирует AC-11 если ручной verify не выполнен (опционально), но `EnglishAiMentorApplicationTests` обязан остаться зелёным.

### AC-10: README has "## LLM provider" section
README дополнен секцией `## LLM provider` после `## Команды`, перед `## Методология: Trace-First Workflow (TFW)`.
- [ ] Секция содержит 3 env vars: `OPENAI_BASE_URL`, `OPENAI_API_KEY`, `OPENAI_MODEL` — описание + пример значения.
- [ ] Опционально: 2 env vars для timeouts (`LLM_CONNECT_TIMEOUT_MS`, `LLM_READ_TIMEOUT_MS`) с дефолтами 10000/60000.
- [ ] **Минимум 3 примера** конфигурации:
  - **OpenAI cloud:** `OPENAI_BASE_URL=https://api.openai.com/v1`, `OPENAI_API_KEY=sk-...`, `OPENAI_MODEL=gpt-4o-mini` (или подобное).
  - **Ollama (local):** `OPENAI_BASE_URL=http://localhost:11434/v1`, `OPENAI_API_KEY=ollama` (любая non-blank строка), `OPENAI_MODEL=llama3.1:8b` (пример).
  - **LM Studio (local):** `OPENAI_BASE_URL=http://localhost:1234/v1`, `OPENAI_API_KEY=lm-studio`, `OPENAI_MODEL=<выбранная модель в LM Studio>`.
- [ ] Явное предупреждение: «Без всех 3 env vars приложение не стартует (fail-fast валидация)».
- [ ] **НЕ** включать полный CLI quickstart (`:new`/`:list`/`:switch` примеры) — это Phase C scope.
- [ ] Содержимое на русском (контент-язык проекта); идентификаторы и команды — английский (Principle 8).

Gate: ручной просмотр; `grep -A 30 "## LLM provider" README.md` показывает все 3 env vars + 3 провайдера.

### AC-11: Verify gate green [depends: AC-1..AC-10]
`./mvnw clean install` зелёный, без regression Phase A тестов.
- [ ] Maven Surefire: Phase A тесты остаются зелёными (`SessionRepositoryIntegrationTest` 4 теста, `MessageRepositoryIntegrationTest` 3 теста, `EnglishAiMentorApplicationTests` 1 тест) + Phase B `OpenAiChatClientTest` ≥ 6 тестов.
- [ ] Total: **Tests run: ≥ 14, Failures: 0, Errors: 0, Skipped: 0**.
- [ ] Никаких WARN/ERROR в Liquibase log (Phase A регрессий нет).
- [ ] Никаких WARN'ов о dependency mediation для validation starter.
- [ ] Build logs (Surefire summary tail) сохранены в RF §4.

Gate: `./mvnw clean install` exit code = 0; tail of build log в RF.

## 6. Technical Guidance

> Reference material, не предписание. Executor может deviate с justification в RF §2 Decisions.

### `application.yml` — добавляемая секция

```yaml
# (существующие spring.* блоки остаются нетронутыми — см. RF Phase A)

app:
  llm:
    base-url: ${OPENAI_BASE_URL}
    api-key: ${OPENAI_API_KEY}
    model: ${OPENAI_MODEL}
    connect-timeout-ms: ${LLM_CONNECT_TIMEOUT_MS:10000}
    read-timeout-ms: ${LLM_READ_TIMEOUT_MS:60000}
```

**Notes:**
- `${OPENAI_BASE_URL}` без default → fail-fast в `BindValidationException` если env не задан (`@NotBlank` сработает с null binding'ом). То же для `api-key` и `model`.
- `${LLM_CONNECT_TIMEOUT_MS:10000}` — default 10s, override через env. То же для read-timeout (60s).
- Не добавлять `spring.docker.compose.enabled` повторно — уже в Phase A yml.

### `LlmProperties` — record pattern

```java
package kz.mentor.englishaimentor.llm;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.validation.annotation.Validated;

@ConfigurationProperties(prefix = "app.llm")
@Validated
public record LlmProperties(
        @NotBlank @Pattern(regexp = "^https?://.+") String baseUrl,
        @NotBlank String apiKey,
        @NotBlank String model,
        @Min(1000) int connectTimeoutMs,
        @Min(1000) int readTimeoutMs
) {}
```

> **Если record + bean validation не работает в Spring Boot 4.0.6** (Q-B2 fail-case) — fallback на класс с явным constructor + Lombok `@Getter`:
>
> ```java
> @ConfigurationProperties(prefix = "app.llm")
> @Validated
> @Getter
> @ConstructorBinding
> public class LlmProperties {
>     @NotBlank @Pattern(...) private final String baseUrl;
>     // ...
>     public LlmProperties(String baseUrl, ...) { this.baseUrl = baseUrl; ... }
> }
> ```
>
> Документировать deviation в RF §2 Decisions.

### `LlmException` + nested `LlmErrorKind` (D-A8 grouping)

```java
package kz.mentor.englishaimentor.llm;

import lombok.Getter;

@Getter
public class LlmException extends RuntimeException {
    private final LlmErrorKind kind;
    private final Integer httpStatus;   // nullable for NETWORK, PARSING

    public LlmException(LlmErrorKind kind, Integer httpStatus, String message, Throwable cause) {
        super(message, cause);
        this.kind = kind;
        this.httpStatus = httpStatus;
    }

    public LlmException(LlmErrorKind kind, String message, Throwable cause) {
        this(kind, null, message, cause);
    }

    public enum LlmErrorKind { AUTH, RATE_LIMIT, CLIENT_ERROR, SERVER, NETWORK, PARSING }
}
```

### `LlmClientConfig` — bean wiring + timeouts

**Option A — `JdkClientHttpRequestFactory` (Spring 6.1+ default factory):**

```java
package kz.mentor.englishaimentor.llm;

import lombok.RequiredArgsConstructor;
import org.springframework.boot.context.properties.EnableConfigurationProperties;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpHeaders;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.time.Duration;

@Configuration
@EnableConfigurationProperties(LlmProperties.class)
public class LlmClientConfig {

    @Bean
    public RestClient llmRestClient(RestClient.Builder builder, LlmProperties props) {
        var httpClient = HttpClient.newBuilder()
                .connectTimeout(Duration.ofMillis(props.connectTimeoutMs()))
                .build();
        var factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(Duration.ofMillis(props.readTimeoutMs()));
        return builder
                .baseUrl(props.baseUrl())
                .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + props.apiKey())
                .requestFactory(factory)
                .build();
    }
}
```

**Option B — `SimpleClientHttpRequestFactory` (HttpURLConnection, более старый API но широко известный):**

```java
var factory = new SimpleClientHttpRequestFactory();
factory.setConnectTimeout(props.connectTimeoutMs());
factory.setReadTimeout(props.readTimeoutMs());
```

Executor выбирает A или B и фиксирует выбор + причину в RF §2 Decisions. Default рекомендация — **A** (JDK 21 native HttpClient, без дополнительных deps).

### `OpenAiChatClient` — error mapping

```java
package kz.mentor.englishaimentor.llm;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.util.List;

import static kz.mentor.englishaimentor.llm.LlmException.LlmErrorKind.*;

@Component
@RequiredArgsConstructor
public class OpenAiChatClient {

    private final @Qualifier("llmRestClient") RestClient llmRestClient;
    private final LlmProperties llmProperties;

    public String chat(List<ChatMessage> messages) {
        var request = new ChatCompletionRequest(
                llmProperties.model(), messages, null, null, null, null);
        ChatCompletionResponse response;
        try {
            response = llmRestClient.post()
                    .uri("/chat/completions")
                    .body(request)
                    .retrieve()
                    .body(ChatCompletionResponse.class);
        } catch (HttpClientErrorException.Unauthorized e) {
            throw new LlmException(AUTH, 401, "LLM authentication failed", e);
        } catch (HttpClientErrorException.TooManyRequests e) {
            throw new LlmException(RATE_LIMIT, 429, "LLM rate limit exceeded", e);
        } catch (HttpClientErrorException e) {
            throw new LlmException(CLIENT_ERROR, e.getStatusCode().value(),
                    "LLM client error: " + e.getStatusCode(), e);
        } catch (HttpServerErrorException e) {
            throw new LlmException(SERVER, e.getStatusCode().value(),
                    "LLM server error: " + e.getStatusCode(), e);
        } catch (ResourceAccessException e) {
            throw new LlmException(NETWORK, "LLM network failure", e);
        } catch (RestClientException e) {
            throw new LlmException(PARSING, "LLM response parse failure", e);
        }
        if (response == null || response.choices() == null || response.choices().isEmpty()) {
            throw new LlmException(PARSING, "LLM returned empty choices", null);
        }
        return response.choices().get(0).message().content();
    }
}
```

> **Замечание про порядок catch'ей:** более узкие `HttpClientErrorException.Unauthorized`/`TooManyRequests` ловятся **до** общего `HttpClientErrorException`. `RestClientException` — суперкласс остальных, ставится последним.

### `OpenAiChatClientTest` — `MockRestServiceServer` binding

**Ключевая особенность:** `MockRestServiceServer.bindTo(RestClient.Builder)` модифицирует builder так, что любой RestClient, собранный из этого builder'а после `bindTo`, перехватывается мок-сервером. Однако `LlmClientConfig` вызывает `.requestFactory(...)` **после** получения builder'а — это **может** перебить mock binding.

**Безопасный паттерн (recommended):** в test-контексте переопределить `RestClient.Builder` бин и не вызывать `.requestFactory(...)` в test override `LlmClientConfig`.

```java
@SpringBootTest
@TestPropertySource(properties = {
    "app.llm.base-url=http://test.local",
    "app.llm.api-key=test-key",
    "app.llm.model=test-model",
    "app.llm.connect-timeout-ms=1000",
    "app.llm.read-timeout-ms=2000"
})
class OpenAiChatClientTest {

    @TestConfiguration
    static class TestRestClientConfig {
        // Перекрываем production bean: тестовый RestClient собирается из mock-bound builder
        @Bean @Primary
        public RestClient llmRestClient(LlmProperties props) {
            var builder = RestClient.builder();
            mockServer = MockRestServiceServer.bindTo(builder).build();
            return builder
                    .baseUrl(props.baseUrl())
                    .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + props.apiKey())
                    .build();
            // НЕТ requestFactory(...) — mock binding должен сохраниться
        }
    }

    private static MockRestServiceServer mockServer;
    @Autowired OpenAiChatClient client;

    @Test
    void shouldSendValidRequestAndParseResponse() {
        mockServer.expect(once(), requestTo("http://test.local/chat/completions"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(header(HttpHeaders.AUTHORIZATION, "Bearer test-key"))
                .andExpect(jsonPath("$.model").value("test-model"))
                .andExpect(jsonPath("$.messages[0].role").value("system"))
                .andExpect(jsonPath("$.messages[1].role").value("user"))
                .andExpect(jsonPath("$.messages[1].content").value("Hi mentor"))
                .andRespond(withSuccess("""
                    {"id":"x","model":"test-model","created":1,
                     "choices":[{"index":0,"message":{"role":"assistant","content":"Hello!"},"finish_reason":"stop"}],
                     "usage":{"prompt_tokens":4,"completion_tokens":2,"total_tokens":6}}
                    """, MediaType.APPLICATION_JSON));

        String reply = client.chat(List.of(
                new ChatMessage("system", "You are an English mentor."),
                new ChatMessage("user", "Hi mentor")));

        assertThat(reply).isEqualTo("Hello!");
        mockServer.verify();
    }

    @Test
    void shouldThrowAuthExceptionOn401() {
        mockServer.expect(once(), requestTo("http://test.local/chat/completions"))
                .andRespond(withUnauthorizedRequest());

        assertThatThrownBy(() -> client.chat(List.of(new ChatMessage("user", "x"))))
                .isInstanceOf(LlmException.class)
                .hasFieldOrPropertyWithValue("kind", LlmException.LlmErrorKind.AUTH)
                .hasMessageNotContaining("test-key")
                .hasMessageNotContaining("Bearer");
    }
    // ... аналогично для 429/500/network/malformed
}
```

> **Если mock binding всё равно не работает с `JdkClientHttpRequestFactory`** (Q-B1 fail-case) — fallback:
> 1. Использовать `SimpleClientHttpRequestFactory` (option B выше) в production — он лучше совместим с `MockRestServiceServer`.
> 2. Или переключиться на `WireMock` (требует +1 test dep `wiremock-jetty12` или `wiremock-standalone`); Coordinator notify до RF.
> Документировать deviation в RF §2.

### `EnglishAiMentorApplicationTests` modification

Добавить в существующий `@TestPropertySource` (или отдельный `@TestPropertySource` если тот уже занят SQLite props) stub-значения:

```java
@TestPropertySource(properties = {
    // Phase A SQLite props (carry over)
    "spring.datasource.url=jdbc:sqlite:target/test-data/test-bootstrap-${random.uuid}.db",
    // Phase B LLM stub props (новые)
    "app.llm.base-url=http://test.local",
    "app.llm.api-key=test-bootstrap-key",
    "app.llm.model=test-bootstrap-model"
    // connect/read timeout — оставляем default'ы (10000/60000 уже > 1000 min)
})
```

> Без этих props `LlmProperties @Validated @NotBlank` сломает context load → `EnglishAiMentorApplicationTests.contextLoads()` упадёт с `BindValidationException`.

### `README.md` — секция `## LLM provider`

Вставить **после** секции `## Команды`, **перед** `## Методология: Trace-First Workflow (TFW)`.

```markdown
## LLM provider

Приложение работает поверх любого OpenAI-совместимого endpoint. Провайдер настраивается через 3 переменные окружения; **без всех трёх — приложение не стартует** (fail-fast валидация).

| Env var | Описание | Пример |
|---------|----------|--------|
| `OPENAI_BASE_URL` | Base URL endpoint'а (без `/chat/completions`) | `https://api.openai.com/v1` |
| `OPENAI_API_KEY` | API ключ (для локальных провайдеров — любая non-blank строка) | `sk-...` |
| `OPENAI_MODEL` | Имя модели у провайдера | `gpt-4o-mini` |

Опциональные таймауты (мс): `LLM_CONNECT_TIMEOUT_MS` (default 10000), `LLM_READ_TIMEOUT_MS` (default 60000).

### Примеры

**OpenAI cloud:**
```bash
export OPENAI_BASE_URL=https://api.openai.com/v1
export OPENAI_API_KEY=sk-your-real-key
export OPENAI_MODEL=gpt-4o-mini
```

**Ollama (локально):**
```bash
export OPENAI_BASE_URL=http://localhost:11434/v1
export OPENAI_API_KEY=ollama
export OPENAI_MODEL=llama3.1:8b
```

**LM Studio (локально):**
```bash
export OPENAI_BASE_URL=http://localhost:1234/v1
export OPENAI_API_KEY=lm-studio
export OPENAI_MODEL=<имя модели, выбранной в LM Studio>
```

> Никогда не коммить реальный `OPENAI_API_KEY` в `application.yml` или `.env` — все секреты только через окружение.
```

### References (1:1 mapping для executor)

| Phase B decision | Master HL D-record | Phase B HL section | Clarifying-question |
|------------------|---------------------|---------------------|---------------------|
| Strict OpenAI DTO | D-B1 / iter1 D-R3 | DoD §4 | — |
| `LlmProperties` + 3 env vars + fail-fast | D-B2 / briefing Q3 | DoD §2, §3 | Q1=A (validation starter) |
| Configurable timeouts | D-B3 | DoD §3 | Q3=A (yml properties) |
| Single LlmException + enum kind | — | DoD §6 | Q2=A (single + enum) |
| README scope: section only | Master HL §4 Phase B Deliverable #5 | DoD §8 | Q4=A (section, not full quickstart) |
| File budget grouping (nested Choice/Usage/LlmErrorKind) | iter2 D-A8 pattern | §4 Affected Files | — |

## 7. Definition of Failure

- ❌ `./mvnw clean install` red → REVISE.
- ❌ `EnglishAiMentorApplicationTests.contextLoads()` упал (Phase A регрессия) — REVISE: добавить stub `app.llm.*` props.
- ❌ Приложение стартует и работает без `OPENAI_API_KEY` (или другого `app.llm` required field) → REVISE: проверить `@Validated` и `@NotBlank`, проверить что starter-validation в pom.
- ❌ Использован Spring AI / LangChain4j / OpenAI-java SDK → **REJECT** (нарушение DoF 7 master HL = переписать с нуля).
- ❌ Хардкод `api.openai.com` или ключа в `application.yml` без `${ENV}` → REVISE.
- ❌ API ключ или body в exception message / log → REVISE: проверить все `LlmException` constructors + log statements.
- ❌ Голый `RestClientException` / `RuntimeException` бросается из `OpenAiChatClient` (не обёрнуто в `LlmException`) → REVISE.
- ❌ `MockRestServiceServer` не binds (test использует реальный network call к `localhost:11434` или подобному) → REVISE: проверить binding pattern, либо fallback на WireMock.
- ❌ Phase B модифицирует существующие `spring.*` блоки в `application.yml` или Phase A файлы в `session/` пакете → REVISE: откатить out-of-scope изменения.
- ❌ Файловый бюджет нарушен (>8 new files без явного override от Coordinator) → REVISE: пересмотреть grouping (например, объединить `LlmClientConfig` через `@Bean` метод в `LlmException`?? — нет, идиоматически плохо).
- ❌ TS scope расширен (например, добавлены `ChatService`, `embed` метод, retry) → executor документирует в RF Observations, **НЕ коммитит**, передаёт Phase C/D.

## 8. Phase Risks

| Risk | Mitigation |
|------|------------|
| `MockRestServiceServer.bindTo(RestClient.Builder)` regression в Spring 7 / Boot 4.0.6 (Q-B1) | Test override pattern из §6 (test `@TestConfiguration` собирает свой `RestClient` из mock-bound builder, без `.requestFactory(...)`); fallback на WireMock — Coordinator notify |
| `@ConfigurationProperties` + `@Validated` на record не срабатывает (Q-B2) | Fallback на class + `@ConstructorBinding` (см. §6 Technical Guidance); документировать deviation в RF |
| `JdkClientHttpRequestFactory.setReadTimeout(Duration)` API изменён в минор-версии Spring 7 | Альтернатива — `SimpleClientHttpRequestFactory.setReadTimeout(int)` (option B); executor выбирает в §6 |
| `EnglishAiMentorApplicationTests` сломается без stub `app.llm.*` props | TS §4 explicit: модифицировать tests **до** создания `LlmProperties` (порядок execution loops через `[depends:]` AC) |
| API key утечёт в exception message при сетевой ошибке (внутренний Spring stack trace может dump headers) | `OpenAiChatClient.chat(...)` оборачивает все throwables в `LlmException` с message **без** `e.getMessage()` если есть риск; AC-8 extra test проверяет explicit |
| Jackson сериализует null поля DTO как явные `"temperature":null` → Ollama может отклонить | Spring Boot Jackson default — `Include.NON_NULL` обычно НЕ выставлен глобально. Альтернативы: 1) `@JsonInclude(JsonInclude.Include.NON_NULL)` на каждом DTO record; 2) выставить глобально через `spring.jackson.default-property-inclusion: non_null` в application.yml. Executor выбирает (recommend: per-class аннотация — explicit) и фиксирует в RF |
| Phase B executor добавляет out-of-scope методы (`embed`, `models`) или CLI runner | TS §2 Out of Scope explicit; budget overflow → coord notify |

## 9. Cross-Phase Modifications

| File | Also modified in | Coordination note |
|------|-----------------|-------------------|
| `pom.xml` | Phase A (jdbc), Phase B (validation) | Phase B читает **актуальный** `pom.xml` (after Phase A merge). Добавляет ТОЛЬКО `spring-boot-starter-validation`. Не трогать существующие зависимости. Phase C может потребовать ещё деps — coord-notify в Phase C TS |
| `src/main/resources/application.yml` | Phase A (`spring.*`), Phase B (`app.llm.*`), Phase C опционально (`app.cli.*`) | Phase B **строго** не трогает `spring.*` блоки. Добавляет новый top-level `app:` блок. Phase C добавит `app.cli.*` под тот же `app:` namespace |
| `src/test/java/.../EnglishAiMentorApplicationTests.java` | Phase A (создал), Phase B (extends `@TestPropertySource`), Phase C опционально | Phase B **расширяет** существующую `@TestPropertySource` (в Phase A был один `@TestPropertySource(properties=...)` с SQLite). Phase B добавляет 3-5 строк app.llm.* properties в тот же массив. Не дублировать аннотацию (один `@TestPropertySource` на class) |
| `README.md` | Phase B (`## LLM provider`), Phase C (`## Quickstart` с CLI commands) | Phase B вставляет секцию между `## Команды` и `## Методология`. Phase C добавит секцию `## Quickstart` (полный CLI пример) — позже, после `## LLM provider` |

> **Cross-references**: D-B1..D-B3 → see [Master HL §4 Phase B](../HL-MENTOR-2__llm_mentor_cli.md). DTO Strict OpenAI schema → see Master HL §4 Phase B Deliverables list. Test pattern → see [RES iter1](../research/iter1/RES.md) H2 confirmation.

---

*TS — MENTOR-2 / Phase B: LLM Client | 2026-05-10*
