package com.tylers.pulseRelay.messaging;

import com.tylers.pulseRelay.dto.DeliveryCommandMessage;
import com.tylers.pulseRelay.dto.EventIngestedMessage;
import com.tylers.pulseRelay.service.EventService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import tools.jackson.databind.node.JsonNodeFactory;

import java.time.Instant;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("Event Consumer Testing")
class EventConsumerTest {

    private final EventIngestedMessage eventIngestedMessage = EventIngestedMessage.builder()
            .eventId(UUID.randomUUID())
            .tenantId(UUID.randomUUID()).endpointId(UUID.randomUUID())
            .idempotencyKey("idempotency_key")
            .eventType(null)
            .payload(JsonNodeFactory.instance.objectNode())
            .createdAt(Instant.now())
            .build();

    @Mock
    private EventService eventService;
    @Mock
    private DeliveryPublisher publisher;

    @InjectMocks
    private EventConsumer eventConsumer;

    @DisplayName("Handle Ingested Queue Successfully")
    @Test
    void handleIngestedQueueSuccessfully(){

        DeliveryCommandMessage expectedCommand = DeliveryCommandMessage.builder()
                .eventId(eventIngestedMessage.eventId())
                .build();
        when(eventService.registerAndBuildCommand(eventIngestedMessage))
                .thenReturn(expectedCommand);

        eventConsumer.handleIngestedQueue(eventIngestedMessage);

        verify(eventService,times(1))
                .registerAndBuildCommand(eventIngestedMessage);
        verify(publisher,times(1))
                .publish(expectedCommand);
    }

    @DisplayName("Handle Ingested Queue Null Obj")
    @Test
    void handleIngestedQueueNullObj(){

        assertThrows(IllegalArgumentException.class,
                () -> eventConsumer.handleIngestedQueue(null));

        verifyNoInteractions(eventService,publisher);
    }
}