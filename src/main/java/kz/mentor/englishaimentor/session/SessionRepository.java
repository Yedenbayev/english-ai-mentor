package kz.mentor.englishaimentor.session;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class SessionRepository {

    private static final RowMapper<Session> ROW_MAPPER = (rs, rowNum) -> new Session(
            rs.getLong("id"),
            rs.getString("topic"),
            rs.getString("style"),
            Instant.parse(rs.getString("created_at")),
            Instant.parse(rs.getString("updated_at"))
    );

    private final JdbcClient jdbcClient;

    @Transactional
    public Session save(Session session) {
        Instant now = Instant.now();
        Instant createdAt = session.createdAt() != null ? session.createdAt() : now;
        Instant updatedAt = now;

        jdbcClient.sql("""
                        INSERT INTO sessions (topic, style, created_at, updated_at)
                        VALUES (:topic, :style, :createdAt, :updatedAt)
                        """)
                .param("topic", session.topic())
                .param("style", session.style())
                .param("createdAt", createdAt.toString())
                .param("updatedAt", updatedAt.toString())
                .update();

        Long id = jdbcClient.sql("SELECT last_insert_rowid()")
                .query(Long.class)
                .single();

        return new Session(id, session.topic(), session.style(), createdAt, updatedAt);
    }

    public Optional<Session> findById(Long id) {
        return jdbcClient.sql("""
                        SELECT id, topic, style, created_at, updated_at
                        FROM sessions
                        WHERE id = :id
                        """)
                .param("id", id)
                .query(ROW_MAPPER)
                .optional();
    }

    public List<Session> findAll() {
        return jdbcClient.sql("""
                        SELECT id, topic, style, created_at, updated_at
                        FROM sessions
                        ORDER BY updated_at DESC
                        """)
                .query(ROW_MAPPER)
                .list();
    }

    @Transactional
    public void update(Session session) {
        Instant updatedAt = Instant.now();
        jdbcClient.sql("""
                        UPDATE sessions
                        SET topic = :topic,
                            style = :style,
                            updated_at = :updatedAt
                        WHERE id = :id
                        """)
                .param("topic", session.topic())
                .param("style", session.style())
                .param("updatedAt", updatedAt.toString())
                .param("id", session.id())
                .update();
    }

    @Transactional
    public void deleteById(Long id) {
        jdbcClient.sql("DELETE FROM sessions WHERE id = :id")
                .param("id", id)
                .update();
    }
}
