package ru.nmasalkin.backenddevelopment.config;

import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

import java.time.Clock;

@Configuration
@EnableScheduling
public class RecoveryQueueConfig {
    public static final String EXCHANGE = "pockethealth.notifications";
    public static final String ROUTE = "password.recovery";
    public static final String QUEUE = "pockethealth.recovery";

    @Bean
    Clock clock() { return Clock.systemUTC(); }

    @Bean
    Declarables recoveryTopology() {
        var events = new DirectExchange(EXCHANGE);
        var dead = new DirectExchange(EXCHANGE + ".dead");
        var queue = QueueBuilder.durable(QUEUE)
                .deadLetterExchange(dead.getName()).deadLetterRoutingKey(ROUTE).build();
        var failed = QueueBuilder.durable(QUEUE + ".dlq").ttl(900_000).maxLength(1000).build();
        return new Declarables(events, dead, queue, failed,
                BindingBuilder.bind(queue).to(events).with(ROUTE),
                BindingBuilder.bind(failed).to(dead).with(ROUTE));
    }
}
