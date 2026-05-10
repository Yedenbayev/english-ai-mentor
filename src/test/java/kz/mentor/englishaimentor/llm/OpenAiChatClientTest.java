package kz.mentor.englishaimentor.llm;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.test.context.TestPropertySource;
import org.springframework.test.web.client.MockRestServiceServer;
import org.springframework.web.client.RestClient;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.springframework.test.web.client.ExpectedCount.once;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.header;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.jsonPath;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.method;
import static org.springframework.test.web.client.match.MockRestRequestMatchers.requestTo;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withServerError;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withStatus;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withSuccess;
import static org.springframework.test.web.client.response.MockRestResponseCreators.withUnauthorizedRequest;

@SpringBootTest
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:sqlite:target/test-data/test-llm-${random.uuid}.db",
        "spring.main.allow-bean-definition-overriding=true",
        "app.llm.base-url=http://test.local",
        "app.llm.api-key=test-key",
        "app.llm.model=test-model",
        "app.cli.enabled=false",
        "app.llm.connect-timeout-ms=1000",
        "app.llm.read-timeout-ms=2000"
})
class OpenAiChatClientTest {

    private static MockRestServiceServer mockServer;

    @TestConfiguration
    static class MockRestClientConfig {
        @Bean
        @Primary
        public RestClient llmRestClient(LlmProperties properties) {
            RestClient.Builder builder = RestClient.builder();
            mockServer = MockRestServiceServer.bindTo(builder).build();
            return builder
                    .baseUrl(properties.baseUrl())
                    .defaultHeader(HttpHeaders.AUTHORIZATION, "Bearer " + properties.apiKey())
                    .build();
        }
    }

    @Autowired
    private OpenAiChatClient client;

    @BeforeAll
    static void ensureTestDataDir() throws IOException {
        Files.createDirectories(Paths.get("target/test-data"));
    }

    @BeforeEach
    void resetMockServer() {
        mockServer.reset();
    }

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
                .isInstanceOfSatisfying(LlmException.class, ex -> {
                    assertThat(ex.getKind()).isEqualTo(LlmException.LlmErrorKind.AUTH);
                    assertThat(ex.getHttpStatus()).isEqualTo(401);
                });
    }

    @Test
    void shouldThrowRateLimitExceptionOn429() {
        mockServer.expect(once(), requestTo("http://test.local/chat/completions"))
                .andRespond(withStatus(HttpStatus.TOO_MANY_REQUESTS));

        assertThatThrownBy(() -> client.chat(List.of(new ChatMessage("user", "x"))))
                .isInstanceOfSatisfying(LlmException.class, ex -> {
                    assertThat(ex.getKind()).isEqualTo(LlmException.LlmErrorKind.RATE_LIMIT);
                    assertThat(ex.getHttpStatus()).isEqualTo(429);
                });
    }

    @Test
    void shouldThrowServerExceptionOn500() {
        mockServer.expect(once(), requestTo("http://test.local/chat/completions"))
                .andRespond(withServerError());

        assertThatThrownBy(() -> client.chat(List.of(new ChatMessage("user", "x"))))
                .isInstanceOfSatisfying(LlmException.class, ex -> {
                    assertThat(ex.getKind()).isEqualTo(LlmException.LlmErrorKind.SERVER);
                    assertThat(ex.getHttpStatus()).isEqualTo(500);
                });
    }

    @Test
    void shouldThrowNetworkExceptionOnIoFail() {
        mockServer.expect(once(), requestTo("http://test.local/chat/completions"))
                .andRespond(request -> {
                    throw new IOException("simulated network failure");
                });

        assertThatThrownBy(() -> client.chat(List.of(new ChatMessage("user", "x"))))
                .isInstanceOfSatisfying(LlmException.class, ex -> {
                    assertThat(ex.getKind()).isEqualTo(LlmException.LlmErrorKind.NETWORK);
                    assertThat(ex.getHttpStatus()).isNull();
                });
    }

    @Test
    void shouldThrowParsingExceptionOnMalformedBody() {
        mockServer.expect(once(), requestTo("http://test.local/chat/completions"))
                .andRespond(withSuccess("{not valid json", MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.chat(List.of(new ChatMessage("user", "x"))))
                .isInstanceOfSatisfying(LlmException.class, ex -> {
                    assertThat(ex.getKind()).isEqualTo(LlmException.LlmErrorKind.PARSING);
                });
    }

    @Test
    void shouldNotLeakApiKeyInExceptionMessages() {
        mockServer.expect(once(), requestTo("http://test.local/chat/completions"))
                .andRespond(withUnauthorizedRequest());

        assertThatThrownBy(() -> client.chat(List.of(new ChatMessage("user", "x"))))
                .isInstanceOfSatisfying(LlmException.class, ex -> {
                    assertThat(ex.getMessage())
                            .doesNotContain("test-key")
                            .doesNotContain("Bearer");
                    Throwable cause = ex.getCause();
                    if (cause != null && cause.getMessage() != null) {
                        assertThat(cause.getMessage()).doesNotContain("test-key");
                    }
                });
    }

    @Test
    void shouldStreamSseChunksAndAssembleFullResponse() {
        String sseBody = """
                data: {"id":"x","choices":[{"index":0,"delta":{"role":"assistant"},"finish_reason":null}]}

                data: {"id":"x","choices":[{"index":0,"delta":{"content":"Hello"},"finish_reason":null}]}

                data: {"id":"x","choices":[{"index":0,"delta":{"content":" world"},"finish_reason":null}]}

                data: {"id":"x","choices":[{"index":0,"delta":{},"finish_reason":"stop"}]}

                data: [DONE]

                """;
        mockServer.expect(once(), requestTo("http://test.local/chat/completions"))
                .andExpect(method(HttpMethod.POST))
                .andExpect(jsonPath("$.stream").value(true))
                .andRespond(withSuccess(sseBody, MediaType.TEXT_EVENT_STREAM));

        List<String> chunks = new ArrayList<>();
        String full = client.chatStream(List.of(new ChatMessage("user", "hi")), chunks::add);

        assertThat(chunks).containsExactly("Hello", " world");
        assertThat(full).isEqualTo("Hello world");
        mockServer.verify();
    }

    @Test
    void shouldThrowAuthExceptionWhenStreamReturns401() {
        mockServer.expect(once(), requestTo("http://test.local/chat/completions"))
                .andRespond(withUnauthorizedRequest());

        assertThatThrownBy(() -> client.chatStream(List.of(new ChatMessage("user", "hi")), s -> {}))
                .isInstanceOfSatisfying(LlmException.class, ex -> {
                    assertThat(ex.getKind()).isEqualTo(LlmException.LlmErrorKind.AUTH);
                    assertThat(ex.getHttpStatus()).isEqualTo(401);
                });
    }

    @Test
    void shouldThrowParsingExceptionWhenStreamHasNoContent() {
        String sseBody = """
                data: {"id":"x","choices":[{"index":0,"delta":{"role":"assistant"},"finish_reason":null}]}

                data: [DONE]

                """;
        mockServer.expect(once(), requestTo("http://test.local/chat/completions"))
                .andRespond(withSuccess(sseBody, MediaType.TEXT_EVENT_STREAM));

        assertThatThrownBy(() -> client.chatStream(List.of(new ChatMessage("user", "hi")), s -> {}))
                .isInstanceOfSatisfying(LlmException.class, ex ->
                        assertThat(ex.getKind()).isEqualTo(LlmException.LlmErrorKind.PARSING));
    }

    @Test
    void shouldThrowParsingExceptionOnEmptyChoices() {
        mockServer.expect(once(), requestTo("http://test.local/chat/completions"))
                .andRespond(withSuccess("""
                        {"id":"x","model":"test-model","created":1,"choices":[],
                         "usage":{"prompt_tokens":0,"completion_tokens":0,"total_tokens":0}}
                        """, MediaType.APPLICATION_JSON));

        assertThatThrownBy(() -> client.chat(List.of(new ChatMessage("user", "x"))))
                .isInstanceOfSatisfying(LlmException.class, ex -> {
                    assertThat(ex.getKind()).isEqualTo(LlmException.LlmErrorKind.PARSING);
                });
    }
}
