package ru.nmasalkin.backenddevelopment.service;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.amqp.AmqpException;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.stereotype.Component;

import java.util.UUID;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.TimeoutException;

import static ru.nmasalkin.backenddevelopment.config.RecoveryQueueConfig.EXCHANGE;
import static ru.nmasalkin.backenddevelopment.config.RecoveryQueueConfig.ROUTE;

@Component
@RequiredArgsConstructor
public class RecoveryPublisher {
    private final RabbitTemplate rabbit;
    private final ObjectMapper json;

    record Event(UUID eventId, String email, String code, long expiresAt) {}

    public void publish(String email, String code, long expiresAt) {
        UUID id = UUID.randomUUID();
        var confirmation = new CorrelationData(id.toString());
        try {
            var body = json.writeValueAsBytes(new Event(id, email, code, expiresAt));
            var message = MessageBuilder.withBody(body)
                    .setContentType(MessageProperties.CONTENT_TYPE_JSON)
                    .setMessageId(id.toString())
                    .setDeliveryMode(MessageDeliveryMode.PERSISTENT)
                    .build();
            rabbit.send(EXCHANGE, ROUTE, message, confirmation);
            if (!confirmation.getFuture().get(5, TimeUnit.SECONDS).isAck() || confirmation.getReturned() != null) {
                throw new AmqpException("Notification not routed");
            }
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new AmqpException("Interrupted while publishing notification");
        } catch (JsonProcessingException | TimeoutException | ExecutionException ex) {
            throw new AmqpException("Notification not confirmed");
        }
    }
}
