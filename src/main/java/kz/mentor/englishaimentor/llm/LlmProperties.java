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
) {
}
