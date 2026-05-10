package kz.mentor.englishaimentor.service;

import kz.mentor.englishaimentor.llm.ChatMessage;
import kz.mentor.englishaimentor.llm.OpenAiChatClient;
import kz.mentor.englishaimentor.session.Message;
import kz.mentor.englishaimentor.session.Message.MessageRole;
import kz.mentor.englishaimentor.session.MessageRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.function.Consumer;

@Service
@RequiredArgsConstructor
public class ChatService {

    private final MessageRepository messageRepository;
    private final OpenAiChatClient openAiChatClient;

    @Transactional
    public String processUserMessage(Long sessionId, String content, Consumer<String> chunkHandler) {
        long count = messageRepository.countBySessionId(sessionId);

        Message userMessage = new Message(null, sessionId, MessageRole.USER, content, (int) count, null);
        messageRepository.save(userMessage);

        List<Message> history = messageRepository.findBySessionIdOrderByPosition(sessionId);

        List<ChatMessage> chatMessages = history.stream()
                .map(m -> new ChatMessage(m.role().name().toLowerCase(), m.content()))
                .toList();

        String assistantResponse = openAiChatClient.chatStream(chatMessages, chunkHandler);

        Message assistantMessage = new Message(null, sessionId, MessageRole.ASSISTANT, assistantResponse, (int) count + 1, null);
        messageRepository.save(assistantMessage);

        return assistantResponse;
    }

    @Transactional
    public String generateInitialGreeting(Long sessionId, Consumer<String> chunkHandler) {
        List<Message> history = messageRepository.findBySessionIdOrderByPosition(sessionId);

        List<ChatMessage> chatMessages = history.stream()
                .map(m -> new ChatMessage(m.role().name().toLowerCase(), m.content()))
                .toList();

        String assistantResponse = openAiChatClient.chatStream(chatMessages, chunkHandler);

        Message assistantMessage = new Message(
                null, sessionId, MessageRole.ASSISTANT, assistantResponse, history.size(), null);
        messageRepository.save(assistantMessage);

        return assistantResponse;
    }
}
