package kz.mentor.englishaimentor.service;

import kz.mentor.englishaimentor.cli.SystemPromptTemplate;
import kz.mentor.englishaimentor.session.Message;
import kz.mentor.englishaimentor.session.Message.MessageRole;
import kz.mentor.englishaimentor.session.MessageRepository;
import kz.mentor.englishaimentor.session.Session;
import kz.mentor.englishaimentor.session.SessionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Optional;

@Service
@RequiredArgsConstructor
public class SessionService {

    private final SessionRepository sessionRepository;
    private final MessageRepository messageRepository;

    @Transactional
    public Session createSession(String topic, String style) {
        Session session = sessionRepository.save(new Session(null, topic, style, null, null));
        
        String systemPrompt = SystemPromptTemplate.generate(topic, style);
        Message systemMessage = new Message(null, session.id(), MessageRole.SYSTEM, systemPrompt, 0, null);
        messageRepository.save(systemMessage);
        
        return session;
    }

    public List<Session> listSessions() {
        return sessionRepository.findAll();
    }

    public Optional<Session> getSession(Long id) {
        return sessionRepository.findById(id);
    }

    @Transactional
    public void deleteSession(Long id) {
        messageRepository.deleteBySessionId(id);
        sessionRepository.deleteById(id);
    }

    public List<Message> getHistory(Long sessionId) {
        return messageRepository.findBySessionIdOrderByPosition(sessionId);
    }
}
