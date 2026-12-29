package com.tylers.pulseRelay.messaging;

import com.tylers.pulseRelay.config.RabbitMQConfig;
import com.tylers.pulseRelay.dto.DeliveryCommandMessage;
import com.tylers.pulseRelay.service.EventService;
import jakarta.persistence.Table;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.amqp.rabbit.annotation.RabbitListener;
import org.springframework.amqp.rabbit.connection.CorrelationData;
import org.springframework.amqp.rabbit.core.RabbitTemplate;
import tools.jackson.databind.node.JsonNodeFactory;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("Delivery Publisher Testing")
class DeliveryPublisherTest {

    private final UUID eventID = UUID.randomUUID();

    private final DeliveryCommandMessage commandMessage = DeliveryCommandMessage.builder()
            .eventId(eventID)
            .endpointId(UUID.randomUUID())
            .targetUrl("http://example.com")
            .payload(JsonNodeFactory.instance.objectNode())
            .attemptNumber(0)
            .eventType(null)
            .signingSecret("whsec_secretKey")
            .build();

    private final CorrelationData data = new CorrelationData(commandMessage.eventId().toString());

    @Mock
    private RabbitTemplate rabbitTemplate;

    @InjectMocks
    private DeliveryPublisher deliveryPublisher;

    @DisplayName("Publish successfully to rabbitmq")
    @Test
    void publishSuccessfully(){

        deliveryPublisher.publish(commandMessage);

        ArgumentCaptor<CorrelationData> dataArgumentCaptor = ArgumentCaptor.captor();

        verify(rabbitTemplate,times(1)).convertAndSend(
                eq(RabbitMQConfig.EXCHANGE),
                eq("delivery.command"),
                eq(commandMessage),
                dataArgumentCaptor.capture());

        assertEquals(commandMessage.eventId().toString(),dataArgumentCaptor.getValue().getId());
    }

    @DisplayName("Publish null obj")
    @Test
    void publishNullObj(){

        deliveryPublisher.publish(null);

        verifyNoInteractions(rabbitTemplate);
    }
}