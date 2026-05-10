package kz.mentor.englishaimentor.llm;

import lombok.Getter;

@Getter
public class LlmException extends RuntimeException {

    private final LlmErrorKind kind;
    private final Integer httpStatus;

    public LlmException(LlmErrorKind kind, Integer httpStatus, String message, Throwable cause) {
        super(message, cause);
        this.kind = kind;
        this.httpStatus = httpStatus;
    }

    public LlmException(LlmErrorKind kind, String message, Throwable cause) {
        this(kind, null, message, cause);
    }

    public enum LlmErrorKind {
        AUTH,
        RATE_LIMIT,
        CLIENT_ERROR,
        SERVER,
        NETWORK,
        PARSING
    }
}
