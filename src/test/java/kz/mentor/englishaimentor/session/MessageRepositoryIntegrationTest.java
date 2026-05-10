package kz.mentor.englishaimentor.session;

import kz.mentor.englishaimentor.session.Message.MessageRole;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.dao.DataAccessException;
import org.springframework.test.context.TestPropertySource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@SpringBootTest
@org.springframework.test.context.TestPropertySource(properties = "app.cli.enabled=false")
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:sqlite:target/test-data/test-messages-${random.uuid}.db",
        "app.llm.base-url=http://test.local",
        "app.llm.api-key=test-messages-key",
        "app.llm.model=test-messages-model"
})
class MessageRepositoryIntegrationTest {

    @Autowired
    SessionRepository sessionRepository;

    @Autowired
    MessageRepository messageRepository;

    @BeforeAll
    static void ensureTestDataDir() throws IOException {
        Files.createDirectories(Paths.get("target/test-data"));
    }

    @Test
    void shouldPersistMessagesAndQueryByPosition() {
        Session session = sessionRepository.save(
                new Session(null, "Past Simple drills", "strict", null, null));

        Message m1 = messageRepository.save(new Message(null, session.id(), MessageRole.SYSTEM,
                "You are an English mentor focused on Past Simple.", 0, null));
        Message m2 = messageRepository.save(new Message(null, session.id(), MessageRole.USER,
                "Yesterday I go to the cinema.", 1, null));
        Message m3 = messageRepository.save(new Message(null, session.id(), MessageRole.ASSISTANT,
                "Almost! 'go' needs to switch to its past form.", 2, null));

        assertThat(m1.id()).isNotNull().isPositive();
        assertThat(m2.id()).isNotNull().isPositive().isGreaterThan(m1.id());
        assertThat(m3.id()).isNotNull().isPositive().isGreaterThan(m2.id());

        List<Message> history = messageRepository.findBySessionIdOrderByPosition(session.id());
        assertThat(history).hasSize(3);
        assertThat(history).extracting(Message::position).containsExactly(0, 1, 2);
        assertThat(history).extracting(Message::role)
                .containsExactly(MessageRole.SYSTEM, MessageRole.USER, MessageRole.ASSISTANT);
        assertThat(history.get(0).content()).contains("English mentor");
        assertThat(messageRepository.countBySessionId(session.id())).isEqualTo(3L);
    }

    /**
     * D-A6 / iter2 D-R8: FK enforcement test-guard.
     * Если этот тест зелёный (нет exception) — pragma не применилась → silent regression.
     */
    @Test
    void shouldEnforceForeignKey() {
        long nonExistentSessionId = 999_999_999L;
        Message orphan = new Message(null, nonExistentSessionId, MessageRole.USER,
                "orphan message — should be rejected by FK", 0, null);

        assertThatThrownBy(() -> messageRepository.save(orphan))
                .isInstanceOfAny(DataAccessException.class, RuntimeException.class)
                .hasMessageContaining("FOREIGN KEY constraint failed");
    }

    @Test
    void shouldDeleteBySessionId() {
        Session session = sessionRepository.save(new Session(null, "Topic", null, null, null));
        messageRepository.save(new Message(null, session.id(), MessageRole.USER, "hi", 0, null));
        messageRepository.save(new Message(null, session.id(), MessageRole.ASSISTANT, "hello", 1, null));

        messageRepository.deleteBySessionId(session.id());

        assertThat(messageRepository.countBySessionId(session.id())).isZero();
    }
}
