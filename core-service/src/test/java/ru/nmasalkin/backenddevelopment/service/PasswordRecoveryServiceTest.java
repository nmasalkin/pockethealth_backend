package ru.nmasalkin.backenddevelopment.service;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.AmqpException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.web.server.ResponseStatusException;
import ru.nmasalkin.backenddevelopment.entity.User;
import ru.nmasalkin.backenddevelopment.repository.UserRepository;

import java.time.Clock;
import java.util.Optional;
import java.util.stream.IntStream;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class PasswordRecoveryServiceTest {
    private static final String EMAIL = "test@example.com";
    @Mock UserRepository users;
    @Mock PasswordEncoder encoder;
    @Mock RecoveryPublisher publisher;
    @Mock Clock clock;
    private User user;
    private PasswordRecoveryService recovery;

    @BeforeEach
    void setUp() {
        user = User.builder().email(EMAIL).password("old").build();
        recovery = new PasswordRecoveryService(publisher, users, encoder, clock);
    }

    private void send() {
        when(users.findByEmail(EMAIL)).thenReturn(Optional.of(user));
        recovery.sendRecoveryCode(EMAIL, "123456");
    }

    @Test
    void generateCode_ShouldReturnCode() {
        assertTrue(recovery.generateCode().matches("[1-9][0-9]{5}"));
    }

    @Test
    void sendRecoveryCode_ShouldPublishAndStoreCode() {
        send();
        recovery.sendRecoveryCode(EMAIL, "987654");
        verify(publisher).publish(EMAIL, "123456", 900000L);
        verifyNoMoreInteractions(publisher);
        assertTrue(recovery.verifyCode(EMAIL, "123456"));
    }

    @Test
    void sendRecoveryCode_ShouldThrowException_WhenUserNotFound() {
        assertThrows(ResponseStatusException.class, () -> recovery.sendRecoveryCode(EMAIL, "123456"));
        verifyNoInteractions(publisher);
    }

    @Test
    void verifyCode_ShouldReturnFalse_WhenCodeExpired() {
        send();
        when(clock.millis()).thenReturn(900000L);
        assertFalse(recovery.verifyCode(EMAIL, "123456"));
    }

    @Test
    void verifyCode_ShouldReturnFalse_WhenNoCodeStored() {
        assertFalse(recovery.verifyCode(EMAIL, "123456"));
    }

    @Test
    void resetPassword_ShouldChangePasswordAndClearCodes() {
        send();
        when(encoder.encode("newPassword")).thenReturn("encodedPassword");
        assertThrows(ResponseStatusException.class, () -> recovery.resetPassword(EMAIL, "newPassword", "123456"));
        assertTrue(recovery.verifyCode(EMAIL, "123456"));
        assertThrows(ResponseStatusException.class, () -> recovery.resetPassword(EMAIL, "newPassword", null));
        assertEquals("old", user.getPassword());
        recovery.resetPassword(EMAIL, "newPassword", "123456");
        assertEquals("encodedPassword", user.getPassword());
        verify(users).save(user);
        assertFalse(recovery.verifyCode(EMAIL, "123456"));
        assertThrows(ResponseStatusException.class, () -> recovery.resetPassword(EMAIL, "newPassword", "123456"));
    }

    @Test
    void failedPublicationDoesNotActivateCode() {
        doThrow(new AmqpException("down")).when(publisher).publish(anyString(), anyString(), anyLong());
        assertThrows(AmqpException.class, this::send);
        assertFalse(recovery.verifyCode(EMAIL, "123456"));
    }

    @Test
    void attemptsAreBoundedAcrossCheckAndReset() {
        send();
        assertTrue(recovery.verifyCode(EMAIL, "123456"));
        IntStream.range(0, 5).forEach(i ->
                assertThrows(ResponseStatusException.class, () -> recovery.resetPassword(EMAIL, "pw", "000000")));
        assertFalse(recovery.verifyCode(EMAIL, "123456"));
        assertThrows(ResponseStatusException.class, () -> recovery.resetPassword(EMAIL, "pw", "123456"));
        verifyNoInteractions(encoder);
    }
}
