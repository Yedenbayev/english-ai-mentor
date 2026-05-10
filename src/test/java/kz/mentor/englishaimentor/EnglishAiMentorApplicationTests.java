package kz.mentor.englishaimentor;

import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.TestPropertySource;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Paths;

@SpringBootTest
@org.springframework.test.context.TestPropertySource(properties = "app.cli.enabled=false")
@TestPropertySource(properties = {
        "spring.datasource.url=jdbc:sqlite:target/test-data/test-context-${random.uuid}.db",
        "app.llm.base-url=http://test.local",
        "app.llm.api-key=test-bootstrap-key",
        "app.llm.model=test-bootstrap-model"
})
class EnglishAiMentorApplicationTests {

    @BeforeAll
    static void ensureTestDataDir() throws IOException {
        Files.createDirectories(Paths.get("target/test-data"));
    }

    @Test
    void contextLoads() {
    }

}
