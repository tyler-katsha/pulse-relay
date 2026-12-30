package com.tylers.pulseRelay.service;

import com.tylers.pulseRelay.dto.DeliveryCommandMessage;
import com.tylers.pulseRelay.dto.DeliveryTelemetryMessage;
import com.tylers.pulseRelay.dto.EventIngestedMessage;
import com.tylers.pulseRelay.dto.EventLogResponse;
import com.tylers.pulseRelay.enums.EventStatus;
import com.tylers.pulseRelay.exception.ResourceNotFoundException;
import com.tylers.pulseRelay.messaging.DeliveryPublisher;
import com.tylers.pulseRelay.models.EventLog;
import com.tylers.pulseRelay.models.WebhookEndpoint;
import com.tylers.pulseRelay.repository.EventLogRepository;
import com.tylers.pulseRelay.repository.WebhookEndpointRepository;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.*;
import org.mockito.junit.jupiter.MockitoExtension;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import tools.jackson.databind.json.JsonMapper;
import tools.jackson.databind.node.JsonNodeFactory;

import java.time.Instant;
import java.util.*;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
@DisplayName("Event Service Testing")
class EventServiceTest {

    private final UUID tenantID = UUID.randomUUID();
    private final UUID endpointID = UUID.randomUUID();
    private final UUID eventID = UUID.randomUUID();

    private final JsonNode payload = JsonNodeFactory.instance.objectNode()
            .put("order_id", "ord_123")
            .put("amount", 4999)
            .put("paid", true);

    private final EventIngestedMessage message = EventIngestedMessage.builder()
            .eventId(eventID)
            .tenantId(tenantID)
            .endpointId(endpointID)
            .idempotencyKey(UUID.randomUUID().toString())
            .eventType("DELIVERED")
            .payload(payload)
            .createdAt(Instant.now())
            .build();

    private final WebhookEndpoint endpoint = WebhookEndpoint.builder()
            .id(1L)
            .publicId(endpointID)
            .tenantId(tenantID)
            .targetUrl("http://localhost:8081/chaos/sink")
            .signingSecret("whsec_test_secret")
            .isActive(true)
            .build();

    private final DeliveryTelemetryMessage deliveryTelemetryMessage = DeliveryTelemetryMessage.builder()
            .eventId(eventID)
            .endpointId(endpointID)
            .attemptNumber(1)
            .status("DELIVERED")
            .httpStatusCode(200)
            .latencyMs(2000L)
            .errorMessage(null)
            .deliveryAt(Instant.now())
            .build();

    @Spy
    private ObjectMapper objectMapper = JsonMapper.builder().build();

    @Mock
    private EventLogRepository eventLogRepository;
    @Mock
    private WebhookEndpointRepository webhookEndpointRepository;
    @Mock
    private DeliveryPublisher publisher;

    @Captor
    private ArgumentCaptor<EventLog> captor;

    @InjectMocks
    private EventService eventService;

    @DisplayName("Register and build command successfully")
    @Test
    void registerAndBuildCommandSuccessfully() throws ResourceNotFoundException {

        when(webhookEndpointRepository.findByPublicIdAndTenantId(endpointID,tenantID))
                .thenReturn(Optional.of(endpoint));
        when(eventLogRepository.saveAndFlush(any(EventLog.class)))
                .thenAnswer(invocation -> invocation.getArgument(0));

        DeliveryCommandMessage command = eventService.registerAndBuildCommand(message);

        verify(webhookEndpointRepository,times(1))
                .findByPublicIdAndTenantId(endpointID,tenantID);
        verify(eventLogRepository,times(1))
                .saveAndFlush(captor.capture());

        EventLog saved = captor.getValue();
        assertEquals(message.eventId(),saved.getEventId());
        assertEquals(message.eventType(),saved.getEventType());
        assertEquals(message.payload().toString(),saved.getPayload());
        assertEquals(message.tenantId(),saved.getTenantId());
        assertEquals(endpoint,saved.getWebhookEndpoint());
        assertEquals(message.idempotencyKey(),saved.getIdempotencyKey());

        assertNotNull(command);
        assertEquals(message.eventId(),command.eventId());
        assertEquals(endpoint.getTargetUrl(),command.targetUrl());
        assertEquals(endpoint.getSigningSecret(),command.signingSecret());

    }

    @DisplayName("Register and build command fails with RNF")
    @Test
    void registerAndBuildCommandThrowsRNF(){
        when(webhookEndpointRepository.findByPublicIdAndTenantId(endpointID,tenantID)).thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class,() -> eventService.registerAndBuildCommand(message));

        verify(webhookEndpointRepository,times(1)).findByPublicIdAndTenantId(endpointID,tenantID);
        verifyNoInteractions(eventLogRepository);

    }

    @DisplayName("Update From Telemetry successfully")
    @Test
    void updateFromTelemetrySuccessfully(){

        EventLog existingLog = EventLog.builder()
                .eventId(eventID)
                .status(EventStatus.PENDING)
                .attemptCount(0)
                .lastHttpStatus(null)
                .build();

        when(eventLogRepository.findByEventId(eventID)).thenReturn(Optional.of(existingLog));

        eventService.updateFromTelemetry(deliveryTelemetryMessage);

        verify(eventLogRepository,times(1)).save(captor.capture());

        EventLog saved = captor.getValue();
        assertEquals(eventID,saved.getEventId());
        assertEquals("DELIVERED",saved.getStatus().toString());
        assertEquals(1,saved.getAttemptCount());
        assertEquals(200,saved.getLastHttpStatus());

        assertNotNull(saved.getUpdatedAt());
    }

    @DisplayName("Update From Telemetry not found")
    @Test
    void updateFromTelemetryNotFound(){

        when(eventLogRepository.findByEventId(eventID)).thenReturn(Optional.empty());

        eventService.updateFromTelemetry(deliveryTelemetryMessage);

        verify(eventLogRepository,times(1)).findByEventId(eventID);
        verify(eventLogRepository,never()).save(any(EventLog.class));

    }

    @DisplayName("Mark as failed successfully and push to DLQ")
    @Test
    void markAsFailedSuccessfully(){

        EventLog existingLog = EventLog.builder()
                .eventId(eventID)
                .status(EventStatus.PENDING)
                .attemptCount(0)
                .lastHttpStatus(null)
                .build();

        when(eventLogRepository.findByEventId(eventID)).thenReturn(Optional.of(existingLog));

        eventService.markAsFailed(eventID);

        verify(eventLogRepository,times(1)).findByEventId(eventID);
        verify(eventLogRepository,times(1)).save(captor.capture());

        EventLog saved = captor.getValue();
        assertEquals("FAILED",saved.getStatus().toString());
        assertNotNull(saved.getUpdatedAt());
    }

    @DisplayName("Mark as failed not found")
    @Test
    void markAsFailedNotFound(){

        when(eventLogRepository.findByEventId(eventID))
                .thenReturn(Optional.empty());

        eventService.markAsFailed(eventID);

        verify(eventLogRepository,times(1)).findByEventId(eventID);
        verify(eventLogRepository,never()).save(any(EventLog.class));

    }

    @DisplayName("Get All failed events successfully")
    @Test
    void getFailedEventsSuccessfully(){

        List<EventLog> failedEvents = new ArrayList<>(List.of(
            EventLog.builder()
                    .tenantId(UUID.randomUUID())
                    .status(EventStatus.FAILED)
                    .webhookEndpoint(WebhookEndpoint.builder()
                            .publicId(UUID.randomUUID())
                            .build())
                    .build(),
                EventLog.builder()
                        .tenantId(UUID.randomUUID())
                        .status(EventStatus.FAILED)
                        .webhookEndpoint(WebhookEndpoint.builder()
                                .publicId(UUID.randomUUID())
                                .build())
                        .build(),
                EventLog.builder()
                        .tenantId(UUID.randomUUID())
                        .status(EventStatus.FAILED)
                        .webhookEndpoint(WebhookEndpoint.builder()
                                .publicId(UUID.randomUUID())
                                .build())
                        .build(),
                EventLog.builder()
                        .tenantId(UUID.randomUUID())
                        .status(EventStatus.FAILED)
                        .webhookEndpoint(WebhookEndpoint.builder()
                                .publicId(UUID.randomUUID())
                                .build())
                        .build(),
                EventLog.builder()
                        .tenantId(UUID.randomUUID())
                        .status(EventStatus.FAILED)
                        .webhookEndpoint(WebhookEndpoint.builder()
                                .publicId(UUID.randomUUID())
                                .build())
                        .build()
        ));

        when(eventLogRepository.findByTenantIdAndStatusOrderByCreatedAtDesc(tenantID,EventStatus.FAILED))
                .thenReturn(failedEvents);

        List<EventLogResponse> events = eventService.getFailedEvents(tenantID);

        assertEquals(5,events.size());
        assertEquals("FAILED",events.getFirst().status().toString());

        verify(eventLogRepository,times(1))
                .findByTenantIdAndStatusOrderByCreatedAtDesc(tenantID,EventStatus.FAILED);
    }

    @DisplayName("Get All failed events Not found")
    @Test
    void getFailedEventsNotFound(){
        List<EventLog> events = List.of();

        when(eventLogRepository.findByTenantIdAndStatusOrderByCreatedAtDesc(tenantID,EventStatus.FAILED))
                .thenReturn(events);

        List<EventLogResponse> response = eventService.getFailedEvents(tenantID);

        assertEquals(0,response.size());

        verify(eventLogRepository,times(1))
                .findByTenantIdAndStatusOrderByCreatedAtDesc(tenantID,EventStatus.FAILED);
    }

    @DisplayName("Replay event successfully")
    @Test
    void replayEventSuccessfully() throws ResourceNotFoundException {

        JsonNode lPayload = JsonNodeFactory.instance.objectNode()
                .put("Arg0","Arg1");

        EventLog existingLog = EventLog.builder()
                .eventId(eventID)
                .eventId(eventID)
                .tenantId(tenantID)
                .payload(lPayload.toString())
                .webhookEndpoint(endpoint)
                .status(EventStatus.FAILED)
                .build();

        when(eventLogRepository.findByEventIdAndTenantId(eventID,tenantID))
                .thenReturn(Optional.of(existingLog));

        eventService.replayEvent(tenantID,eventID);

        ArgumentCaptor<DeliveryCommandMessage> pCaptor = ArgumentCaptor.forClass(DeliveryCommandMessage.class);
        verify(eventLogRepository,times(1))
                .findByEventIdAndTenantId(eventID,tenantID);
        verify(eventLogRepository,times(1)).save(captor.capture());
        verify(publisher,times(1)).publish(pCaptor.capture());
        verify(objectMapper,times(1)).readTree(anyString());

        EventLog saved = captor.getValue();

        assertEquals(0,saved.getAttemptCount());
        assertEquals("PENDING",saved.getStatus().toString());

        assertNotNull(saved.getUpdatedAt());

        DeliveryCommandMessage savedCm = pCaptor.getValue();

        assertEquals(eventID,savedCm.eventId());
        assertEquals(endpointID,savedCm.endpointId());
        assertEquals(endpoint.getSigningSecret(),savedCm.signingSecret());
        assertEquals(lPayload.toString(),savedCm.payload().toString());
        assertEquals(1,savedCm.attemptNumber());
        assertEquals(3,savedCm.maxAttempts());


    }

    @DisplayName("Replay Event throws an RNF")
    @Test
    void replayEventThrowsAnRNF(){

        when(eventLogRepository.findByEventIdAndTenantId(eventID,tenantID))
                .thenReturn(Optional.empty());

        assertThrows(ResourceNotFoundException.class,() -> eventService.replayEvent(tenantID,eventID));

        verify(eventLogRepository,times(1))
                .findByEventIdAndTenantId(eventID,tenantID);
    }

    @DisplayName("Replay Event throws an ISE")
    @Test
    void replayEventThrowsAnISE(){

        EventLog existingLog = EventLog.builder()
                .status(EventStatus.RETRYING)
                .build();

        when(eventLogRepository.findByEventIdAndTenantId(eventID,tenantID))
                .thenReturn(Optional.of(existingLog));

        assertThrows(IllegalStateException.class,() -> eventService.replayEvent(tenantID,eventID));

        verify(eventLogRepository,times(1))
                .findByEventIdAndTenantId(eventID,tenantID);
    }

    @DisplayName("Replay All Event Successfully")
    @Test
    void replayAllEventSuccessfully(){

        JsonNode payloadLocal = JsonNodeFactory.instance.objectNode().put("Arg0","Arg0");
        List<EventLog> failedEvents = new ArrayList<>(List.of(
                EventLog.builder()
                        .tenantId(UUID.randomUUID())
                        .payload(payloadLocal.toString())
                        .webhookEndpoint(WebhookEndpoint
                                .builder()
                                .publicId(UUID.randomUUID())
                                .targetUrl("https://example.com")
                                .signingSecret("hsec_secret_key")
                                .build())
                        .status(EventStatus.FAILED)
                        .build(),
                EventLog.builder()
                        .tenantId(UUID.randomUUID())
                        .payload(payloadLocal.toString())
                        .webhookEndpoint(WebhookEndpoint
                                .builder()
                                .publicId(UUID.randomUUID())
                                .targetUrl("https://example1.com")
                                .signingSecret("hsec_secret_key1")
                                .build())
                        .status(EventStatus.FAILED)
                        .build(),
                EventLog.builder()
                        .tenantId(UUID.randomUUID())
                        .payload(payloadLocal.toString())
                        .webhookEndpoint(WebhookEndpoint
                                .builder()
                                .publicId(UUID.randomUUID())
                                .targetUrl("https://example2.com")
                                .signingSecret("hsec_secret_key2")
                                .build())
                        .status(EventStatus.FAILED)
                        .build(),
                EventLog.builder()
                        .tenantId(UUID.randomUUID())
                        .payload(payloadLocal.toString())
                        .webhookEndpoint(WebhookEndpoint
                                .builder()
                                .publicId(UUID.randomUUID())
                                .targetUrl("https://example3.com")
                                .signingSecret("hsec_secret_key3")
                                .build())
                        .status(EventStatus.FAILED)
                        .build(),
                EventLog.builder()
                        .tenantId(UUID.randomUUID())
                        .payload(payloadLocal.toString())
                        .webhookEndpoint(WebhookEndpoint
                                .builder()
                                .publicId(UUID.randomUUID())
                                .targetUrl("https://example4.com")
                                .signingSecret("hsec_secret_key4")
                                .build())
                        .status(EventStatus.FAILED)
                        .build()
        ));

        when(eventLogRepository.findByTenantIdAndStatusOrderByCreatedAtDesc(tenantID,EventStatus.FAILED))
                .thenReturn(failedEvents);

        int size = eventService.replayAllEvent(tenantID);

        assertEquals(5,size);

        verify(eventLogRepository,atLeastOnce())
                .findByTenantIdAndStatusOrderByCreatedAtDesc(tenantID,EventStatus.FAILED);
        verify(eventLogRepository,atMost(5)).save(any(EventLog.class));
        verify(publisher,atMost(5))
                .publish(any(DeliveryCommandMessage.class));
        verify(objectMapper,atMost(5))
                .readTree(anyString());
    }

    @DisplayName("Replay All Events None")
    @Test
    void replayAllEventNone(){
        List<EventLog> events = Collections.emptyList();

        when(eventLogRepository.findByTenantIdAndStatusOrderByCreatedAtDesc(tenantID,EventStatus.FAILED))
                .thenReturn(events);

        int size = eventService.replayAllEvent(tenantID);

        assertEquals(0,size);

        verify(eventLogRepository,atLeastOnce())
                .findByTenantIdAndStatusOrderByCreatedAtDesc(tenantID,EventStatus.FAILED);
        verify(eventLogRepository,never())
                .save(any(EventLog.class));
        verify(publisher,never())
                .publish(any(DeliveryCommandMessage.class));
        verify(objectMapper,never())
                .readTree(anyString());

    }

}