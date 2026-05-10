package kz.mentor.englishaimentor.service;

import kz.mentor.englishaimentor.session.Message;
import kz.mentor.englishaimentor.session.Message.MessageRole;
import kz.mentor.englishaimentor.session.MessageRepository;
import kz.mentor.englishaimentor.session.Session;
import kz.mentor.englishaimentor.session.SessionRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.List;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class SessionServiceTest {

    @Mock
    private SessionRepository sessionRepository;

    @Mock
    private MessageRepository messageRepository;

    private SessionService sessionService;

    @BeforeEach
    void setUp() {
        sessionService = new SessionService(sessionRepository, messageRepository);
    }

    @Test
    void shouldCreateSessionAndSaveSystemMessage() {
        Session savedSession = new Session(1L, "Topic", "Style", null, null);
        when(sessionRepository.save(any(Session.class))).thenReturn(savedSession);

        Session result = sessionService.createSession("Topic", "Style");

        assertThat(result.id()).isEqualTo(1L);

        ArgumentCaptor<Message> messageCaptor = ArgumentCaptor.forClass(Message.class);
        verify(messageRepository).save(messageCaptor.capture());

        Message savedMessage = messageCaptor.getValue();
        assertThat(savedMessage.sessionId()).isEqualTo(1L);
        assertThat(savedMessage.role()).isEqualTo(MessageRole.SYSTEM);
        assertThat(savedMessage.position()).isEqualTo(0);
        assertThat(savedMessage.content())
                .startsWith("Ты — опытный и доброжелательный преподаватель английского языка.")
                .endsWith("Тема занятия: Topic.\nСтиль преподавания: Style.");
    }

    @Test
    void shouldListSessions() {
        when(sessionRepository.findAll()).thenReturn(List.of(new Session(1L, "T", "S", null, null)));
        assertThat(sessionService.listSessions()).hasSize(1);
    }

    @Test
    void shouldGetSession() {
        when(sessionRepository.findById(1L)).thenReturn(Optional.of(new Session(1L, "T", "S", null, null)));
        assertThat(sessionService.getSession(1L)).isPresent();
    }

    @Test
    void shouldDeleteSession() {
        sessionService.deleteSession(1L);
        verify(messageRepository).deleteBySessionId(1L);
        verify(sessionRepository).deleteById(1L);
    }

    @Test
    void shouldGetHistory() {
        when(messageRepository.findBySessionIdOrderByPosition(1L)).thenReturn(List.of(
                new Message(1L, 1L, MessageRole.SYSTEM, "S", 0, null)
        ));
        assertThat(sessionService.getHistory(1L)).hasSize(1);
    }
}
