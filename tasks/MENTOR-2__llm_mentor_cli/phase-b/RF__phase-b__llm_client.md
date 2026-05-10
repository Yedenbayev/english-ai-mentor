# RF — MENTOR-2 / Phase B: LLM Client

> **Date**: 2026-05-10
> **Author**: Executor (AI)
> **Status**: 🟢 RF
> **Parent HL**: [Phase B HL](HL__phase-b__llm_client.md) → [Master HL](../HL-MENTOR-2__llm_mentor_cli.md)
> **TS**: [TS Phase B](TS__phase-b__llm_client.md)
> **ONB**: [ONB Phase B](ONB__phase-b__llm_client.md)

---

## 1. What Was Done

- Добавлен `spring-boot-starter-validation` в `pom.xml`.
- Расширен `application.yml` секцией `app.llm.*` с placeholder'ами `${OPENAI_*}`.
- Добавлена секция `## LLM provider` в `README.md`.
- Обновлён тест `EnglishAiMentorApplicationTests` (добавлены stub properties `app.llm.*`).
- Создан новый пакет `kz.mentor.englishaimentor.llm` с 7 production классами:
  - `ChatMessage` (wire-format record)
  - `ChatCompletionRequest` (record с `@JsonInclude(NON_NULL)`)
  - `ChatCompletionResponse` (nested `Choice`, `Usage`)
  - `LlmProperties` (`@Validated`, fail-fast конфигурация)
  - `LlmException` (`RuntimeException` с nested `LlmErrorKind`)
  - `LlmClientConfig` (`@Bean llmRestClient`)
  - `OpenAiChatClient` (wrapper над Spring `RestClient`)
- Создан модульный тест `OpenAiChatClientTest` (8 сценариев с `MockRestServiceServer`).

## 2. Key Decisions

1. **Manual constructor в `OpenAiChatClient`:** Не использован Lombok `@RequiredArgsConstructor`, так как он по умолчанию не пробрасывает `@Qualifier("llmRestClient")` в параметры конструктора, что могло бы привести к ambiguity (вывод из ONB Recommendation 2).
2. **`@JsonInclude(NON_NULL)` на DTO:** Использована аннотация `per-class` (только на `ChatCompletionRequest`), чтобы не включать глобальную сериализацию `spring.jackson.default-property-inclusion`, которая могла бы затронуть Phase C (ONB Q2=a).
3. **Игнорирование factory в `OpenAiChatClientTest`:** `MockRestClientConfig` переопределяет бин `llmRestClient`, чтобы привязать `MockRestServiceServer`. Из-за этого тест не покрывает инициализацию `JdkClientHttpRequestFactory` и таймауты (ONB Q1=a). Пробел зафиксирован в §5.
4. **Изоляция базы в тестах LLM:** В `OpenAiChatClientTest` использован `spring.datasource.url` с `test-llm-${random.uuid}.db` и метод `@BeforeAll`, чтобы не трогать production-базу `mentor.db` (ONB Q3=a).
5. **Требование Java 21:** Для прохождения билда (с учётом наличия Text Blocks `"""`) в `JAVA_HOME` нужно обязательно прописывать Java 21 (например, `/usr/lib/jvm/java-21-openjdk-amd64`).

## 3. Acceptance Criteria

- [x] AC-1: pom.xml adds validation starter without conflicts
- [x] AC-2: application.yml has app.llm.* section
- [x] AC-3: LlmProperties record validates on startup
- [x] AC-4: DTOs match Strict OpenAI schema
- [x] AC-5: LlmException with nested LlmErrorKind enum
- [x] AC-6: LlmClientConfig builds RestClient with timeouts
- [x] AC-7: OpenAiChatClient.chat sends valid request and parses response
- [x] AC-8: OpenAiChatClientTest covers ≥6 scenarios on MockRestServiceServer (8 тестов)
- [x] AC-9: Fail-fast at startup without env vars
- [x] AC-10: README has "## LLM provider" section
- [x] AC-11: Verify gate green

## 4. Verification

Запуск билда и тестов:
```bash
$ JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64 ./mvnw clean install
[INFO] ------------------------------------------------------------------------
[INFO] BUILD SUCCESS
[INFO] ------------------------------------------------------------------------
```

Проверка fail-fast при отсутствии env vars:
```bash
$ unset OPENAI_API_KEY OPENAI_BASE_URL OPENAI_MODEL
$ JAVA_HOME=/usr/lib/jvm/java-21-openjdk-amd64 ./mvnw -q spring-boot:run
Binding to target kz.mentor.englishaimentor.llm.LlmProperties failed:

    Property: app.llm.baseUrl
    Value: "${OPENAI_BASE_URL}"
    Origin: class path resource [application.yml] - 21:15
    Reason: must match "^https?://.+"
```

## 5. Observations

| # | File | Line(s) | Type | Description |
|---|------|---------|------|-------------|
| 1 | `EnglishAiMentorApplicationTests.java` | 21-24 | duplication | Блок с `Files.createDirectories` дублируется с Phase A `IntegrationTest` классами и `OpenAiChatClientTest`. |
| 2 | `OpenAiChatClientTest.java` | 51-62 | missing-test | Переопределённый `MockRestClientConfig` скрывает production логику сборки фабрики с таймаутами (принято через ONB Q1=a). |
| 3 | `README.md` | 9 | docs-stale | Раздел "Стек" упоминает `Spring Data`, хотя Phase A использует `JdbcClient`. Требуется мелкая поправка. |
| 4 | `OpenAiChatClient.java` | 74 | naming | Exception с `LlmErrorKind.PARSING` бросается при пустом массиве `choices`. Семантически это не ошибка парсинга JSON, но оставлено для совместимости с TS. |

## 6. Fact Candidates

- **FC24**: Валидация `app.llm.*` успешно работает при старте Spring (выдаёт `BindValidationException`), так как используется `@Validated` на records. Приложение 100% fail-fast'ит без env vars.
- **FC25**: Фаза C должна быть осторожной с автоинжекцией `RestClient`. Добавлен бин с именем `llmRestClient`. Для получения именно LLM-клиента в Phase C необходимо использовать `@Qualifier("llmRestClient")`.

## 7. Strategic Insights

- **S13**: Сборка проекта и тесты (`./mvnw clean install`) строго требуют `JAVA_HOME` с Java 21, поскольку кодовая база Phase A/B повсеместно применяет Text Blocks `"""` и records. На окружениях с default Java 8 билд упадёт с ошибками `';' expected`.
- **S14**: Прямая интеграция `MockRestServiceServer` с `RestClient` через builder в Spring 7 / Boot 4 может быть хрупкой при нестандартных конфигурациях фабрик. Переопределение конфигурационного бина через `@TestConfiguration` (как сделано в Phase B) — надёжный паттерн обхода.

## 8. Diagrams

No diagrams.
