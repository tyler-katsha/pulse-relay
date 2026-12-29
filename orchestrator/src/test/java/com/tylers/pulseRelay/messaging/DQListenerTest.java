package com.tylers.pulseRelay.messaging;

import com.tylers.pulseRelay.dto.DeliveryCommandMessage;
import com.tylers.pulseRelay.service.EventService;
import jakarta.persistence.Table;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.ArgumentCaptor;
import org.mockito.Captor;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.util.UUID;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("Deal-Letter Queue Listener Testing")
class DQListenerTest {

    private final UUID eventID = UUID.randomUUID();
    private final DeliveryCommandMessage deliveryCommandMessage = DeliveryCommandMessage.builder()
            .eventId(eventID)
            .eventType(null)
            .endpointId(UUID.randomUUID())
            .attemptNumber(2)
            .build();

    @Mock
    private EventService eventService;

    @InjectMocks
    private DQListener dqListener;

    @DisplayName("Process Failed Messages Successfully")
    @Test
    void processFailedMessagesSuccessfully(){

        dqListener.processFailedMessages(deliveryCommandMessage);

        verify(eventService,times(1)).markAsFailed(eventID);

    }

    @DisplayName("Process Failed Messages null obj")
    @Test
    void processFailedMessagesNullObj(){

        dqListener.processFailedMessages(null);

        verifyNoInteractions(eventService);
    }
}