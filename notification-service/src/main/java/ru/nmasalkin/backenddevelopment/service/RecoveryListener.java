package ru.nmasalkin.backenddevelopment.service;

import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.mail.internet.InternetAddress;
import lombok.RequiredArgsConstructor;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mail.javamail.JavaMailSender;
import org.springframework.mail.javamail.MimeMessageHelper;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.sql.Timestamp;
import java.util.UUID;

@Component
@RequiredArgsConstructor
public class RecoveryListener {
    private final ObjectMapper json;
    private final JavaMailSender mail;
    private final JdbcTemplate db;

    @Value("${spring.mail.username}")
    private String sender;

    record Event(UUID eventId, String email, String code, long expiresAt) {}

    // Spring AMQP acknowledges only after this transaction commits. On failure,
    // roll back our claim, retry a bounded number of times, then reject to DLQ.
    @RabbitListener(queues = "pockethealth.recovery")
    @Transactional
    public void receive(org.springframework.amqp.core.Message message) {
        try {
            var event = json.readValue(message.getBody(), Event.class);
            if (event.eventId == null || event.code == null || !event.code.matches("[0-9]{6}")
                    || event.email == null || event.expiresAt <= 0) {
                throw new IllegalArgumentException();
            }
            if (event.expiresAt <= System.currentTimeMillis()) return;
            var recipient = new InternetAddress(event.email, true);
            recipient.validate();
            db.update("DELETE FROM notification_deliveries WHERE expires_at < now()");
            int claimed = db.update("""
                    INSERT INTO notification_deliveries(event_id, expires_at) VALUES (?, ?)
                    ON CONFLICT (event_id) DO NOTHING
                    """, event.eventId, new Timestamp(event.expiresAt));
            if (claimed == 0) return;

            var mime = mail.createMimeMessage();
            var helper = new MimeMessageHelper(mime, false, "UTF-8");
            helper.setFrom(sender);
            helper.setTo(recipient);
            helper.setSubject("Код для восстановления пароля");
            helper.setText("""
                    <h2>Восстановление пароля PocketHealth</h2>
                    <p>Ваш код: <strong>%s</strong></p>
                    <p>Код действует 15 минут с момента запроса.
                    Если вы не запрашивали код, просто проигнорируйте письмо.</p>
                    """.formatted(event.code), true);
            mail.send(mime);
        } catch (Exception failure) {
            // Broker exception logs must never contain the payload or SMTP diagnostics.
            throw new IllegalStateException("Recovery notification was not delivered");
        }
    }
}
