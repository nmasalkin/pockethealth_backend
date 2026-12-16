package ru.nmasalkin.backenddevelopment.service;

import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.web.server.ResponseStatusException;
import ru.nmasalkin.backenddevelopment.repository.UserRepository;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.SecureRandom;
import java.time.Clock;
import java.time.Duration;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicBoolean;

@Service
@RequiredArgsConstructor
public class PasswordRecoveryService {
    private static final long TTL = Duration.ofMinutes(15).toMillis();
    private static final long RESEND_INTERVAL = Duration.ofSeconds(30).toMillis();
    private static final SecureRandom RANDOM = new SecureRandom();

    private final RecoveryPublisher publisher;
    private final UserRepository userRepository;
    private final PasswordEncoder passwordEncoder;
    private final Clock clock;
    private final ConcurrentHashMap<String, Challenge> challenges = new ConcurrentHashMap<>();

    private record Challenge(String code, long expiresAt, int attemptsLeft, boolean verified) {
        boolean matches(String supplied) {
            return supplied != null && MessageDigest.isEqual(code.getBytes(StandardCharsets.UTF_8),
                    supplied.getBytes(StandardCharsets.UTF_8));
        }
    }

    public String generateCode() {
        return Integer.toString(100000 + RANDOM.nextInt(900000));
    }

    public void sendRecoveryCode(String email, String code) {
        userRepository.findByEmail(email).orElseThrow(PasswordRecoveryService::denied);
        challenges.compute(email, (key, previous) -> {
            long expiresAt = clock.millis() + TTL;
            if (previous != null && expiresAt - previous.expiresAt < RESEND_INTERVAL) return previous;
            publisher.publish(email, code, expiresAt);
            return new Challenge(code, expiresAt, 5, false);
        });
    }

    public boolean verifyCode(String email, String code) {
        return authorize(email, code, false);
    }

    public void resetPassword(String email, String newPassword, String code) {
        if (!authorize(email, code, true)) throw denied();
        var user = userRepository.findByEmail(email).orElseThrow(PasswordRecoveryService::denied);
        user.setPassword(passwordEncoder.encode(newPassword));
        userRepository.save(user);
    }

    // Consume the same secret atomically. An email address alone never proves a reset.
    private boolean authorize(String email, String code, boolean consume) {
        var allowed = new AtomicBoolean(false);
        challenges.computeIfPresent(email, (key, challenge) -> {
            if (clock.millis() >= challenge.expiresAt) return null;
            if (challenge.attemptsLeft == 0 || code == null) return challenge;
            if (!challenge.matches(code)) {
                return new Challenge(challenge.code, challenge.expiresAt, challenge.attemptsLeft - 1, challenge.verified);
            }
            if (consume && !challenge.verified) return challenge;
            allowed.set(true);
            return consume ? null : new Challenge(challenge.code, challenge.expiresAt, challenge.attemptsLeft, true);
        });
        return allowed.get();
    }

    @Scheduled(fixedDelay = 60000)
    void expire() {
        challenges.entrySet().removeIf(entry -> entry.getValue().expiresAt <= clock.millis());
    }

    private static ResponseStatusException denied() {
        return new ResponseStatusException(HttpStatus.FORBIDDEN);
    }
}
