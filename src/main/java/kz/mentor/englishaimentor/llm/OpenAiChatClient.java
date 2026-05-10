package kz.mentor.englishaimentor.llm;

import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.HttpClientErrorException;
import org.springframework.web.client.HttpServerErrorException;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;

import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.function.Consumer;

import static kz.mentor.englishaimentor.llm.LlmException.LlmErrorKind.AUTH;
import static kz.mentor.englishaimentor.llm.LlmException.LlmErrorKind.CLIENT_ERROR;
import static kz.mentor.englishaimentor.llm.LlmException.LlmErrorKind.NETWORK;
import static kz.mentor.englishaimentor.llm.LlmException.LlmErrorKind.PARSING;
import static kz.mentor.englishaimentor.llm.LlmException.LlmErrorKind.RATE_LIMIT;
import static kz.mentor.englishaimentor.llm.LlmException.LlmErrorKind.SERVER;

@Component
public class OpenAiChatClient {

    private final RestClient llmRestClient;
    private final LlmProperties properties;
    private final ObjectMapper objectMapper;

    public OpenAiChatClient(@Qualifier("llmRestClient") RestClient llmRestClient,
                            LlmProperties properties,
                            ObjectMapper objectMapper) {
        this.llmRestClient = llmRestClient;
        this.properties = properties;
        this.objectMapper = objectMapper;
    }

    public String chat(List<ChatMessage> messages) {
        ChatCompletionRequest request = new ChatCompletionRequest(
                properties.model(), messages, null, null, null, null);
        ChatCompletionResponse response;
        try {
            response = llmRestClient.post()
                    .uri("/chat/completions")
                    .body(request)
                    .retrieve()
                    .body(ChatCompletionResponse.class);
        } catch (HttpClientErrorException e) {
            int status = e.getStatusCode().value();
            LlmException.LlmErrorKind kind = switch (status) {
                case 401 -> AUTH;
                case 429 -> RATE_LIMIT;
                default -> CLIENT_ERROR;
            };
            throw new LlmException(kind, status, "LLM client error: HTTP " + status, e);
        } catch (HttpServerErrorException e) {
            int status = e.getStatusCode().value();
            throw new LlmException(SERVER, status, "LLM server error: HTTP " + status, e);
        } catch (ResourceAccessException e) {
            throw new LlmException(NETWORK, "LLM network failure", e);
        } catch (RestClientException e) {
            throw new LlmException(PARSING, "LLM response parse failure", e);
        }

        if (response == null || response.choices() == null || response.choices().isEmpty()) {
            throw new LlmException(PARSING, "LLM returned empty choices", null);
        }
        ChatCompletionResponse.Choice choice = response.choices().get(0);
        if (choice.message() == null || choice.message().content() == null) {
            throw new LlmException(PARSING, "LLM choice missing message content", null);
        }
        return choice.message().content();
    }

    public String chatStream(List<ChatMessage> messages, Consumer<String> chunkHandler) {
        ChatCompletionRequest request = new ChatCompletionRequest(
                properties.model(), messages, null, null, null, true);
        StringBuilder full = new StringBuilder();
        try {
            llmRestClient.post()
                    .uri("/chat/completions")
                    .accept(MediaType.TEXT_EVENT_STREAM)
                    .body(request)
                    .exchange((req, resp) -> {
                        int status = resp.getStatusCode().value();
                        if (status >= 400) {
                            LlmException.LlmErrorKind kind = switch (status) {
                                case 401 -> AUTH;
                                case 429 -> RATE_LIMIT;
                                default -> status >= 500 ? SERVER : CLIENT_ERROR;
                            };
                            throw new LlmException(kind, status, "LLM stream error: HTTP " + status, null);
                        }
                        readSseStream(resp.getBody(), full, chunkHandler);
                        return null;
                    });
        } catch (LlmException e) {
            throw e;
        } catch (HttpClientErrorException e) {
            int status = e.getStatusCode().value();
            LlmException.LlmErrorKind kind = switch (status) {
                case 401 -> AUTH;
                case 429 -> RATE_LIMIT;
                default -> CLIENT_ERROR;
            };
            throw new LlmException(kind, status, "LLM client error: HTTP " + status, e);
        } catch (HttpServerErrorException e) {
            int status = e.getStatusCode().value();
            throw new LlmException(SERVER, status, "LLM server error: HTTP " + status, e);
        } catch (ResourceAccessException e) {
            throw new LlmException(NETWORK, "LLM network failure", e);
        } catch (RestClientException e) {
            throw new LlmException(PARSING, "LLM stream parse failure", e);
        }

        if (full.isEmpty()) {
            throw new LlmException(PARSING, "LLM stream returned no content", null);
        }
        return full.toString();
    }

    private void readSseStream(java.io.InputStream body, StringBuilder full, Consumer<String> chunkHandler) {
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(body, StandardCharsets.UTF_8))) {
            String line;
            while ((line = reader.readLine()) != null) {
                if (line.isEmpty() || !line.startsWith("data:")) {
                    continue;
                }
                String payload = line.substring("data:".length()).trim();
                if ("[DONE]".equals(payload)) {
                    break;
                }
                JsonNode node;
                try {
                    node = objectMapper.readTree(payload);
                } catch (JacksonException e) {
                    throw new LlmException(PARSING, "LLM stream chunk parse failure", e);
                }
                JsonNode contentNode = node.path("choices").path(0).path("delta").path("content");
                if (contentNode.isTextual()) {
                    String chunk = contentNode.asText();
                    if (!chunk.isEmpty()) {
                        full.append(chunk);
                        if (chunkHandler != null) {
                            chunkHandler.accept(chunk);
                        }
                    }
                }
            }
        } catch (IOException e) {
            throw new LlmException(NETWORK, "LLM stream read failure", e);
        }
    }
}
