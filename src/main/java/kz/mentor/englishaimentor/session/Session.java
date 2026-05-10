package kz.mentor.englishaimentor.session;

import java.time.Instant;

public record Session(
        Long id,
        String topic,
        String style,
        Instant createdAt,
        Instant updatedAt
) {
}
