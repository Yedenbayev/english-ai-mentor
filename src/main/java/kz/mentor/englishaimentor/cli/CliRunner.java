package kz.mentor.englishaimentor.cli;

import kz.mentor.englishaimentor.llm.LlmException;
import kz.mentor.englishaimentor.service.ChatService;
import kz.mentor.englishaimentor.service.SessionService;
import kz.mentor.englishaimentor.session.Message;
import kz.mentor.englishaimentor.session.Session;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.context.annotation.Profile;
import org.springframework.stereotype.Component;

import java.io.InputStream;
import java.io.PrintStream;
import java.util.List;
import java.util.Optional;
import java.util.Scanner;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

@Component
@Profile("!test")
@RequiredArgsConstructor
public class CliRunner implements ApplicationRunner {

    private final SessionService sessionService;
    private final ChatService chatService;
    private final CliState cliState;

    private InputStream in = System.in;
    private PrintStream out = System.out;

    @org.springframework.beans.factory.annotation.Value("${app.cli.enabled:true}")
    private boolean cliEnabled;

    // Allowed optional quotes: it matches optionally quoted strings. --style is optional.
    private static final Pattern NEW_CMD_WITH_STYLE = Pattern.compile(
            "^:new\\s+\"?([^\"]+?)\"?\\s+--style\\s+\"?([^\"]+?)\"?$");
    private static final Pattern NEW_CMD_TOPIC_ONLY = Pattern.compile(
            "^:new\\s+\"?([^\"]+?)\"?$");

    public void setIn(InputStream in) {
        this.in = in;
    }

    public void setOut(PrintStream out) {
        this.out = out;
    }
    
    public void setCliEnabled(boolean cliEnabled) {
        this.cliEnabled = cliEnabled;
    }

    @Override
    public void run(ApplicationArguments args) {
        if (!cliEnabled) {
            return;
        }
        
        Scanner scanner = new Scanner(in);
        out.println("english-ai-mentor v0.0.1-SNAPSHOT");
        out.println("Type :help for commands.");

        while (true) {
            out.print("\n> ");
            if (!scanner.hasNextLine()) {
                break;
            }
            String line = scanner.nextLine().trim();
            if (line.isEmpty()) {
                continue;
            }

            if (line.equals(":exit")) {
                out.println("Bye. State saved.");
                break;
            } else if (line.equals(":help")) {
                printHelp();
            } else if (line.equals(":list")) {
                handleList();
            } else if (line.startsWith(":switch ")) {
                handleSwitch(line);
            } else if (line.equals(":history")) {
                handleHistory();
            } else if (line.startsWith(":delete ")) {
                handleDelete(line);
            } else if (line.startsWith(":new ")) {
                handleNew(line);
            } else if (line.startsWith(":")) {
                out.println("Unknown command. Type :help for available commands.");
            } else {
                handleChat(line);
            }
        }
    }

    private void printHelp() {
        out.println("Available commands:");
        out.println("  :new \"Topic\" [--style \"Style\"]  - Create a new session (style optional)");
        out.println("  :list                           - List all sessions");
        out.println("  :switch <id>                    - Switch to session by id");
        out.println("  :history                        - Show history of current session");
        out.println("  :delete <id>                    - Delete session by id");
        out.println("  :help                           - Show this help message");
        out.println("  :exit                           - Exit application");
    }

    private void handleList() {
        List<Session> sessions = sessionService.listSessions();
        if (sessions.isEmpty()) {
            out.println("No sessions found.");
            return;
        }
        for (Session s : sessions) {
            String active = s.id().equals(cliState.getActiveSessionId()) ? "*" : " ";
            out.printf("%s [%d] Topic: %s (Style: %s)\n", active, s.id(), s.topic(), s.style());
        }
    }

    private void handleSwitch(String line) {
        try {
            Long id = Long.parseLong(line.substring(":switch ".length()).trim());
            Optional<Session> session = sessionService.getSession(id);
            if (session.isPresent()) {
                cliState.setActiveSessionId(id);
                out.printf("Switched to session #%d.\n", id);
            } else {
                out.printf("Session #%d not found.\n", id);
            }
        } catch (NumberFormatException e) {
            out.println("Usage: :switch <id>");
        }
    }

    private void handleHistory() {
        if (cliState.getActiveSessionId() == null) {
            out.println("No active session. Use :switch <id> or create one with :new.");
            return;
        }
        List<Message> history = sessionService.getHistory(cliState.getActiveSessionId());
        if (history.isEmpty()) {
            out.println("History is empty.");
            return;
        }
        for (Message m : history) {
            out.printf("[%s] %s\n", m.role().name().toLowerCase(), m.content());
        }
    }

    private void handleDelete(String line) {
        try {
            Long id = Long.parseLong(line.substring(":delete ".length()).trim());
            sessionService.deleteSession(id);
            if (id.equals(cliState.getActiveSessionId())) {
                cliState.setActiveSessionId(null);
            }
            out.printf("Session #%d deleted.\n", id);
        } catch (NumberFormatException e) {
            out.println("Usage: :delete <id>");
        }
    }

    private void handleNew(String line) {
        String topic;
        String style;
        Matcher matcher = NEW_CMD_WITH_STYLE.matcher(line);
        if (matcher.matches()) {
            topic = matcher.group(1).trim();
            style = matcher.group(2).trim();
        } else {
            matcher = NEW_CMD_TOPIC_ONLY.matcher(line);
            if (!matcher.matches()) {
                out.println("Usage: :new \"Topic\" [--style \"Style\"]");
                return;
            }
            topic = matcher.group(1).trim();
            style = null;
        }

        Session session = sessionService.createSession(topic, style);
        cliState.setActiveSessionId(session.id());
        if (style != null) {
            out.printf("✔ Session #%d created. Topic: %s. Style: %s.\n", session.id(), topic, style);
        } else {
            out.printf("✔ Session #%d created. Topic: %s.\n", session.id(), topic);
        }

        streamMentorReply(() -> chatService.generateInitialGreeting(session.id(), this::printChunk));
    }

    private void handleChat(String content) {
        if (cliState.getActiveSessionId() == null) {
            out.println("Please create or select a session first.");
            return;
        }
        streamMentorReply(() -> chatService.processUserMessage(
                cliState.getActiveSessionId(), content, this::printChunk));
    }

    private void streamMentorReply(Runnable streamingCall) {
        out.print("[mentor] ");
        out.flush();
        try {
            streamingCall.run();
            out.println();
        } catch (LlmException e) {
            out.println();
            out.printf("[Error] LLM provider failed: %s (%s)\n", e.getKind(), e.getMessage());
        } catch (Exception e) {
            out.println();
            out.printf("[Error] Unexpected error: %s\n", e.getMessage());
        }
    }

    private void printChunk(String chunk) {
        out.print(chunk);
        out.flush();
    }
}
