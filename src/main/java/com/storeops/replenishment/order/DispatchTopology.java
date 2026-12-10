package com.storeops.replenishment.order;

import org.springframework.amqp.core.BindingBuilder;
import org.springframework.amqp.core.Declarables;
import org.springframework.amqp.core.DirectExchange;
import org.springframework.amqp.core.QueueBuilder;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Profile;
import org.springframework.context.annotation.Configuration;
import org.springframework.scheduling.annotation.EnableScheduling;

@Configuration(proxyBeanMethods = false)
@EnableScheduling
@Profile("!stock")
@ConditionalOnProperty(prefix = "app.orders", name = "messaging-enabled", havingValue = "true")
class DispatchTopology {

    static final String EXCHANGE = "store.replenishment";
    static final String ROUTING_KEY = "order.confirmed";
    static final String QUEUE = "store.replenishment.warehouse";
    static final String DEAD_LETTER_QUEUE = QUEUE + ".failed";

    @Bean
    Declarables replenishmentQueues() {
        var exchange = new DirectExchange(EXCHANGE);
        var queue = QueueBuilder.durable(QUEUE)
                .deadLetterExchange("")
                .deadLetterRoutingKey(DEAD_LETTER_QUEUE)
                .build();
        return new Declarables(exchange, queue, QueueBuilder.durable(DEAD_LETTER_QUEUE).build(),
                BindingBuilder.bind(queue).to(exchange).with(ROUTING_KEY));
    }
}
