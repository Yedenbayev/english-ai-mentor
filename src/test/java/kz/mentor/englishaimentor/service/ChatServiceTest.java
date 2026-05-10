package kz.mentor.englishaimentor.service;

import kz.mentor.englishaimentor.llm.ChatMessage;
import kz.mentor.englishaimentor.llm.OpenAiChatClient;
import kz.mentor.englishaimentor.session.Message;
import kz.mentor.englishaimentor.session.Message.MessageRole;
import kz.mentor.englishaimentor.session.MessageRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class ChatServiceTest {

    @Mock
    private MessageRepository messageRepository;

    @Mock
    private OpenAiChatClient openAiChatClient;

    private ChatService chatService;

    @BeforeEach
    void setUp() {
        chatService = new ChatService(messageRepository, openAiChatClient);
    }

    @Test
    void shouldProcessUserMessageAndSaveAssistantResponse() {
        when(messageRepository.countBySessionId(1L)).thenReturn(1L);

        Message systemMessage = new Message(1L, 1L, MessageRole.SYSTEM, "SystemPrompt", 0, null);
        Message userMessage = new Message(2L, 1L, MessageRole.USER, "Hello", 1, null);

        when(messageRepository.findBySessionIdOrderByPosition(1L)).thenReturn(List.of(systemMessage, userMessage));

        when(openAiChatClient.chatStream(anyList(), any())).thenAnswer(inv -> {
            Consumer<String> handler = inv.getArgument(1);
            handler.accept("Hi ");
            handler.accept("there");
            return "Hi there";
        });

        List<String> received = new ArrayList<>();
        String result = chatService.processUserMessage(1L, "Hello", received::add);

        assertThat(result).isEqualTo("Hi there");
        assertThat(received).containsExactly("Hi ", "there");

        ArgumentCaptor<Message> messageCaptor = ArgumentCaptor.forClass(Message.class);
        verify(messageRepository, times(2)).save(messageCaptor.capture());

        List<Message> savedMessages = messageCaptor.getAllValues();
        assertThat(savedMessages).hasSize(2);

        Message savedUserMsg = savedMessages.get(0);
        assertThat(savedUserMsg.role()).isEqualTo(MessageRole.USER);
        assertThat(savedUserMsg.content()).isEqualTo("Hello");
        assertThat(savedUserMsg.position()).isEqualTo(1);

        Message savedAsstMsg = savedMessages.get(1);
        assertThat(savedAsstMsg.role()).isEqualTo(MessageRole.ASSISTANT);
        assertThat(savedAsstMsg.content()).isEqualTo("Hi there");
        assertThat(savedAsstMsg.position()).isEqualTo(2);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<ChatMessage>> chatCaptor = ArgumentCaptor.forClass(List.class);
        verify(openAiChatClient).chatStream(chatCaptor.capture(), any());

        List<ChatMessage> sentMessages = chatCaptor.getValue();
        assertThat(sentMessages).hasSize(2);
        assertThat(sentMessages.get(0).role()).isEqualTo("system");
        assertThat(sentMessages.get(1).role()).isEqualTo("user");
    }

    @Test
    void shouldGenerateInitialGreetingFromSystemPromptOnly() {
        Message systemMessage = new Message(1L, 1L, MessageRole.SYSTEM, "SystemPrompt", 0, null);
        when(messageRepository.findBySessionIdOrderByPosition(1L)).thenReturn(List.of(systemMessage));
        when(openAiChatClient.chatStream(anyList(), any())).thenReturn("Welcome!");

        String result = chatService.generateInitialGreeting(1L, s -> {});

        assertThat(result).isEqualTo("Welcome!");

        ArgumentCaptor<Message> messageCaptor = ArgumentCaptor.forClass(Message.class);
        verify(messageRepository).save(messageCaptor.capture());

        Message saved = messageCaptor.getValue();
        assertThat(saved.role()).isEqualTo(MessageRole.ASSISTANT);
        assertThat(saved.content()).isEqualTo("Welcome!");
        assertThat(saved.position()).isEqualTo(1);
        assertThat(saved.sessionId()).isEqualTo(1L);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<ChatMessage>> chatCaptor = ArgumentCaptor.forClass(List.class);
        verify(openAiChatClient).chatStream(chatCaptor.capture(), any());

        List<ChatMessage> sentMessages = chatCaptor.getValue();
        assertThat(sentMessages).hasSize(1);
        assertThat(sentMessages.get(0).role()).isEqualTo("system");
        assertThat(sentMessages.get(0).content()).isEqualTo("SystemPrompt");
    }
}
