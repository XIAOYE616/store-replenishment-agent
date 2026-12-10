package com.storeops.replenishment.order;

import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.time.Clock;
import java.time.LocalDateTime;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.amqp.core.Message;
import org.springframework.amqp.core.MessageBuilder;
import org.springframework.amqp.core.MessageDeliveryMode;
import org.springframework.amqp.core.MessageProperties;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;

@Component
@Profile("!stock")
@ConditionalOnProperty(prefix = "app.orders", name = "messaging-enabled", havingValue = "true")
class DispatchWorker {

    private static final Logger LOGGER = LoggerFactory.getLogger(DispatchWorker.class);

    private final DispatchMapper mapper;
    private final RabbitTemplate rabbit;
    private final ObjectMapper json;
    private final Clock clock;

    DispatchWorker(DispatchMapper mapper, RabbitTemplate rabbit, ObjectMapper json, Clock clock) {
        this.mapper = mapper;
        this.rabbit = rabbit;
        this.json = json;
        this.clock = clock;
    }

    @Scheduled(fixedDelayString = "${app.orders.relay-delay:2000}")
    void relay() {
        for (var event : mapper.pending()) {
            try {
                publish(event);
                mapper.markSent(event.eventId(), LocalDateTime.now(clock));
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                return;
            } catch (Exception exception) {
                LOGGER.warn("Will retry dispatch event {}: {}", event.eventId(), exception.getMessage());
                return;
            }
        }
    }

    private void publish(DispatchMapper.Event event) throws Exception {
        var confirmation = new CorrelationData();
        var message = MessageBuilder.withBody(json.writeValueAsBytes(event))
                .setContentType(MessageProperties.CONTENT_TYPE_JSON)
                .setMessageId(Long.toString(event.eventId()))
                .setDeliveryMode(MessageDeliveryMode.PERSISTENT)
                .build();
        rabbit.send(DispatchTopology.EXCHANGE, DispatchTopology.ROUTING_KEY, message, confirmation);
        var result = confirmation.getFuture().get(3, TimeUnit.SECONDS);
        if (!result.isAck() || confirmation.getReturned() != null) {
            throw new IllegalStateException("RabbitMQ did not accept and route the message");
        }
    }

    @RabbitListener(queues = DispatchTopology.QUEUE)
    void receive(Message message) throws java.io.IOException {
        var event = json.readValue(message.getBody(), DispatchMapper.Event.class);
        mapper.recordTask(event.orderId(), event.skuId(), event.quantity(), LocalDateTime.now(clock));
    }
}
