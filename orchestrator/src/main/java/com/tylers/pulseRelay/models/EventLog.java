package com.tylers.pulseRelay.models;

import com.tylers.pulseRelay.enums.EventStatus;
import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.JdbcTypeCode;
import org.hibernate.annotations.UpdateTimestamp;
import org.hibernate.annotations.UuidGenerator;
import org.hibernate.type.SqlTypes;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "event_logs",uniqueConstraints = @UniqueConstraint(columnNames = {"tenant_id","idempotency_key"}))
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class EventLog {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id",nullable = false)
    private long id;

    @UuidGenerator
    @Column(name = "event_id",unique = true,nullable = false,updatable = false)
    private UUID eventId;

    @UuidGenerator
    @Column(name = "tenant_id",nullable = false,unique = true,updatable = false)
    private UUID tenantId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "endpoint_id", nullable = false)
    private WebhookEndpoint webhookEndpoint;

    @Column(name = "idempotency_key",nullable = false)
    private String idempotencyKey;

    @Column(name = "event_type",nullable = false)
    private String eventType;
    @JdbcTypeCode(SqlTypes.JSON)
    @Column(columnDefinition = "jsonb",nullable = false)
    private String payload;

    @Enumerated(EnumType.STRING)
    @Column(name= "status",nullable = false)
    private EventStatus status;
    @Column(name = "last_http_status",nullable = false)
    private Integer lastHttpStatus;
    @Column(name= "attempt_count",nullable = false)
    @Builder.Default
    private int attemptCount = 0;
    @CreationTimestamp
    @Column(name= "created_at",nullable = false)
    private Instant createdAt;
    @UpdateTimestamp
    @Column(name= "updated_at",nullable = false)
    private Instant updatedAt;
}
