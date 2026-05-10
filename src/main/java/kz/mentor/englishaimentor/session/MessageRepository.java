package kz.mentor.englishaimentor.session;

import kz.mentor.englishaimentor.session.Message.MessageRole;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Repository
@RequiredArgsConstructor
public class MessageRepository {

    private static final RowMapper<Message> ROW_MAPPER = (rs, rowNum) -> new Message(
            rs.getLong("id"),
            rs.getLong("session_id"),
            MessageRole.valueOf(rs.getString("role")),
            rs.getString("content"),
            rs.getInt("position"),
            Instant.parse(rs.getString("created_at"))
    );

    private final JdbcClient jdbcClient;

    @Transactional
    public Message save(Message message) {
        Instant createdAt = message.createdAt() != null ? message.createdAt() : Instant.now();

        jdbcClient.sql("""
                        INSERT INTO messages (session_id, role, content, position, created_at)
                        VALUES (:sessionId, :role, :content, :position, :createdAt)
                        """)
                .param("sessionId", message.sessionId())
                .param("role", message.role().name())
                .param("content", message.content())
                .param("position", message.position())
                .param("createdAt", createdAt.toString())
                .update();

        Long id = jdbcClient.sql("SELECT last_insert_rowid()")
                .query(Long.class)
                .single();

        return new Message(id, message.sessionId(), message.role(),
                message.content(), message.position(), createdAt);
    }

    public List<Message> findBySessionIdOrderByPosition(Long sessionId) {
        return jdbcClient.sql("""
                        SELECT id, session_id, role, content, position, created_at
                        FROM messages
                        WHERE session_id = :sessionId
                        ORDER BY position ASC
                        """)
                .param("sessionId", sessionId)
                .query(ROW_MAPPER)
                .list();
    }

    public long countBySessionId(Long sessionId) {
        return jdbcClient.sql("SELECT COUNT(*) FROM messages WHERE session_id = :sessionId")
                .param("sessionId", sessionId)
                .query(Long.class)
                .single();
    }

    @Transactional
    public void deleteBySessionId(Long sessionId) {
        jdbcClient.sql("DELETE FROM messages WHERE session_id = :sessionId")
                .param("sessionId", sessionId)
                .update();
    }
}
