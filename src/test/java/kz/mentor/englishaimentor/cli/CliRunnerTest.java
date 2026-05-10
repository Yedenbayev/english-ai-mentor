package kz.mentor.englishaimentor.cli;

import kz.mentor.englishaimentor.llm.LlmException;
import kz.mentor.englishaimentor.llm.LlmException.LlmErrorKind;
import kz.mentor.englishaimentor.service.ChatService;
import kz.mentor.englishaimentor.service.SessionService;
import kz.mentor.englishaimentor.session.Message;
import kz.mentor.englishaimentor.session.Message.MessageRole;
import kz.mentor.englishaimentor.session.Session;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.boot.ApplicationArguments;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.io.PrintStream;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Optional;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class CliRunnerTest {

    @Mock
    private SessionService sessionService;

    @Mock
    private ChatService chatService;

    @Mock
    private ApplicationArguments args;

    private CliState cliState;
    private CliRunner cliRunner;
    private ByteArrayOutputStream outContent;

    @BeforeEach
    void setUp() {
        cliState = new CliState();
        cliRunner = new CliRunner(sessionService, chatService, cliState);
        cliRunner.setCliEnabled(true);
        outContent = new ByteArrayOutputStream();
        cliRunner.setOut(new PrintStream(outContent));
    }

    private void runWithInput(String input) {
        InputStream in = new ByteArrayInputStream(input.getBytes(StandardCharsets.UTF_8));
        cliRunner.setIn(in);
        cliRunner.run(args);
    }

    /** Mock answer that streams chunks via the Consumer arg and returns the joined string. */
    private static org.mockito.stubbing.Answer<String> streaming(int consumerArgIndex, String... chunks) {
        return inv -> {
            @SuppressWarnings("unchecked")
            Consumer<String> handler = inv.getArgument(consumerArgIndex);
            StringBuilder sb = new StringBuilder();
            for (String c : chunks) {
                handler.accept(c);
                sb.append(c);
            }
            return sb.toString();
        };
    }

    @Test
    void shouldExitOnExitCommand() {
        runWithInput(":exit\n");
        assertThat(outContent.toString()).contains("Bye. State saved.");
    }

    @Test
    void shouldHandleHelpCommand() {
        runWithInput(":help\n:exit\n");
        assertThat(outContent.toString()).contains("Available commands:");
    }

    @Test
    void shouldCreateNewSession() {
        when(sessionService.createSession("Topic", "Style")).thenReturn(new Session(1L, "Topic", "Style", null, null));
        when(chatService.generateInitialGreeting(eq(1L), any())).thenAnswer(streaming(1, "Hello! ", "Let's start."));

        runWithInput(":new \"Topic\" --style \"Style\"\n:exit\n");

        assertThat(cliState.getActiveSessionId()).isEqualTo(1L);
        assertThat(outContent.toString())
                .contains("✔ Session #1 created. Topic: Topic. Style: Style.")
                .contains("[mentor] Hello! Let's start.");
    }

    @Test
    void shouldCreateNewSessionWithoutQuotes() {
        when(sessionService.createSession("Topic", "strict")).thenReturn(new Session(2L, "Topic", "strict", null, null));
        when(chatService.generateInitialGreeting(eq(2L), any())).thenAnswer(streaming(1, "Hi!"));

        runWithInput(":new Topic --style strict\n:exit\n");

        assertThat(cliState.getActiveSessionId()).isEqualTo(2L);
        assertThat(outContent.toString())
                .contains("✔ Session #2 created")
                .contains("[mentor] Hi!");
    }

    @Test
    void shouldCreateNewSessionWithoutStyle() {
        when(sessionService.createSession("Past Simple", null)).thenReturn(new Session(3L, "Past Simple", null, null, null));
        when(chatService.generateInitialGreeting(eq(3L), any()))
                .thenAnswer(streaming(1, "Welcome! ", "We will study Past Simple."));

        runWithInput(":new \"Past Simple\"\n:exit\n");

        assertThat(cliState.getActiveSessionId()).isEqualTo(3L);
        assertThat(outContent.toString())
                .contains("✔ Session #3 created. Topic: Past Simple.")
                .doesNotContain("Style:")
                .contains("[mentor] Welcome! We will study Past Simple.");
    }

    @Test
    void shouldKeepSessionWhenGreetingFails() {
        when(sessionService.createSession("Topic", null)).thenReturn(new Session(4L, "Topic", null, null, null));
        when(chatService.generateInitialGreeting(eq(4L), any()))
                .thenThrow(new LlmException(LlmErrorKind.NETWORK, null, "Timeout", null));

        runWithInput(":new Topic\n:exit\n");

        assertThat(cliState.getActiveSessionId()).isEqualTo(4L);
        assertThat(outContent.toString())
                .contains("✔ Session #4 created")
                .contains("[Error] LLM provider failed: NETWORK (Timeout)");
    }

    @Test
    void shouldRejectMalformedNewCommand() {
        runWithInput(":new \"\"\n:exit\n");

        assertThat(outContent.toString()).contains("Usage: :new \"Topic\" [--style \"Style\"]");
        verifyNoInteractions(sessionService, chatService);
    }

    @Test
    void shouldListSessions() {
        when(sessionService.listSessions()).thenReturn(List.of(new Session(1L, "T", "S", null, null)));
        runWithInput(":list\n:exit\n");
        assertThat(outContent.toString()).contains("[1] Topic: T (Style: S)");
    }

    @Test
    void shouldSwitchSession() {
        when(sessionService.getSession(5L)).thenReturn(Optional.of(new Session(5L, "T", "S", null, null)));
        runWithInput(":switch 5\n:exit\n");

        assertThat(cliState.getActiveSessionId()).isEqualTo(5L);
        assertThat(outContent.toString()).contains("Switched to session #5");
    }

    @Test
    void shouldShowHistory() {
        cliState.setActiveSessionId(1L);
        when(sessionService.getHistory(1L)).thenReturn(List.of(
                new Message(1L, 1L, MessageRole.SYSTEM, "Sys prompt", 0, null),
                new Message(2L, 1L, MessageRole.USER, "Hi", 1, null)
        ));

        runWithInput(":history\n:exit\n");
        assertThat(outContent.toString()).contains("[system] Sys prompt");
        assertThat(outContent.toString()).contains("[user] Hi");
    }

    @Test
    void shouldDeleteSession() {
        runWithInput(":delete 1\n:exit\n");
        verify(sessionService).deleteSession(1L);
        assertThat(outContent.toString()).contains("Session #1 deleted.");
    }

    @Test
    void shouldProcessChatAndStreamMentorResponse() {
        cliState.setActiveSessionId(1L);
        when(chatService.processUserMessage(eq(1L), eq("Hello mentor"), any()))
                .thenAnswer(streaming(2, "Hi ", "there!"));

        runWithInput("Hello mentor\n:exit\n");

        String output = outContent.toString();
        assertThat(output).contains("[mentor] Hi there!");
        // chunks must appear before the trailing newline that completes the line
        assertThat(output.indexOf("[mentor] ")).isLessThan(output.indexOf("Hi "));
        assertThat(output.indexOf("Hi ")).isLessThan(output.indexOf("there!"));
    }

    @Test
    void shouldCatchLlmExceptionAndNotCrash() {
        cliState.setActiveSessionId(1L);
        when(chatService.processUserMessage(eq(1L), eq("Fail"), any()))
                .thenThrow(new LlmException(LlmErrorKind.NETWORK, null, "Timeout", null));

        runWithInput("Fail\n:exit\n");

        assertThat(outContent.toString()).contains("[Error] LLM provider failed: NETWORK (Timeout)");
        assertThat(outContent.toString()).contains("Bye. State saved.");
    }
}
