package ru.nmasalkin.backenddevelopment.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.mail.Session;
import jakarta.mail.internet.MimeMessage;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.amqp.core.Message;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.MailSendException;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.test.util.ReflectionTestUtils;

import java.sql.Timestamp;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

class RecoveryListenerTest {
    private final JavaMailSender mail = mock(JavaMailSender.class);
    private final JdbcTemplate db = mock(JdbcTemplate.class);
    private final UUID event = UUID.randomUUID();
    private final ObjectMapper json = new ObjectMapper();
    private final RecoveryListener listener = new RecoveryListener(json, mail, db);

    private Message event(long expires) throws Exception {
        return new Message(json.writeValueAsBytes(
                new RecoveryListener.Event(event, "recipient@example.invalid", "123456", expires)));
    }

    @BeforeEach
    void setUp() {
        ReflectionTestUtils.setField(listener, "sender", "sender@example.invalid");
        when(db.update(contains("INSERT"), eq(event), any(Timestamp.class))).thenReturn(1, 0);
        when(mail.createMimeMessage()).thenReturn(new MimeMessage((Session) null));
    }

    @Test
    void duplicateDoesNotSendAgain() throws Exception {
        var request = event(System.currentTimeMillis() + 60000);
        listener.receive(request);
        listener.receive(request);
        verify(mail, times(1)).send(any(MimeMessage.class));
    }

    @Test
    void expiredEventIsAcknowledgedWithoutSending() throws Exception {
        listener.receive(event(1));
        verifyNoInteractions(mail, db);
    }

    @Test
    void mailFailureIsRethrownForRetryWithoutPrivateDetails() {
        doThrow(new MailSendException("recipient@example.invalid")).when(mail).send(any(MimeMessage.class));
        var error = assertThrows(IllegalStateException.class,
                () -> listener.receive(event(System.currentTimeMillis() + 60000)));
        assertFalse(error.toString().contains("recipient"));
        assertNull(error.getCause());
    }
}
