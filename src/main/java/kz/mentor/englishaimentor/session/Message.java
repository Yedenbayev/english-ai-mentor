package kz.mentor.englishaimentor.session;

import java.time.Instant;

public record Message(
        Long id,
        Long sessionId,
        MessageRole role,
        String content,
        int position,
        Instant createdAt
) {
    public enum MessageRole {
        SYSTEM,
        USER,
        ASSISTANT
    }
}
