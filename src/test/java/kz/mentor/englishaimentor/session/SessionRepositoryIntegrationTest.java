package kz.mentor.englishaimentor.session;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.time.Instant;
import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@org.springframework.test.context.TestPropertySource(properties = "app.cli.enabled=false")
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:sqlite:target/test-data/test-sessions-${random.uuid}.db",
        "app.llm.base-url=http://test.local",
        "app.llm.api-key=test-sessions-key",
        "app.llm.model=test-sessions-model"
})
class SessionRepositoryIntegrationTest {

    @Autowired
    SessionRepository sessionRepository;

    @BeforeAll
    static void ensureTestDataDir() throws IOException {
        Files.createDirectories(Paths.get("target/test-data"));
    }

    @Test
    void shouldPersistAndReadBack() {
        Session saved = sessionRepository.save(
                new Session(null, "Past Simple drills", "strict but encouraging", null, null));

        assertThat(saved.id()).isNotNull().isPositive();
        assertThat(saved.createdAt()).isNotNull();
        assertThat(saved.updatedAt()).isNotNull();

        Optional<Session> loaded = sessionRepository.findById(saved.id());
        assertThat(loaded).isPresent();
        assertThat(loaded.get().topic()).isEqualTo("Past Simple drills");
        assertThat(loaded.get().style()).isEqualTo("strict but encouraging");
    }

    @Test
    void shouldUpdateBumpsUpdatedAt() throws InterruptedException {
        Session saved = sessionRepository.save(
                new Session(null, "Initial topic", "neutral", null, null));
        Instant initialUpdatedAt = saved.updatedAt();
        Thread.sleep(20);

        sessionRepository.update(new Session(saved.id(), "Updated topic", "strict", saved.createdAt(), null));

        Session reloaded = sessionRepository.findById(saved.id()).orElseThrow();
        assertThat(reloaded.topic()).isEqualTo("Updated topic");
        assertThat(reloaded.style()).isEqualTo("strict");
        assertThat(reloaded.updatedAt()).isAfter(initialUpdatedAt);
    }

    @Test
    void shouldFindAllOrderedByUpdatedAtDesc() throws InterruptedException {
        Session first = sessionRepository.save(new Session(null, "First", null, null, null));
        Thread.sleep(20);
        Session second = sessionRepository.save(new Session(null, "Second", null, null, null));

        List<Session> all = sessionRepository.findAll();

        assertThat(all).extracting(Session::id).containsSequence(second.id(), first.id());
    }

    @Test
    void shouldDeleteById() {
        Session saved = sessionRepository.save(new Session(null, "Topic to delete", null, null, null));

        sessionRepository.deleteById(saved.id());

        assertThat(sessionRepository.findById(saved.id())).isEmpty();
    }
}
