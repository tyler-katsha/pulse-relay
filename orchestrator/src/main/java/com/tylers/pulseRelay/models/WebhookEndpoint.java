package com.tylers.pulseRelay.models;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;
import org.hibernate.annotations.UuidGenerator;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "webhook_endpoints")
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class WebhookEndpoint {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id",nullable = false)
    private Long id;

    @UuidGenerator
    @Column(name = "public_id",unique = true,nullable = false,updatable = false)
    private UUID publicId;
    @UuidGenerator
    @Column(name= "tenant_id",unique = true,nullable = false,updatable = false)
    private UUID tenantId;
    @Column(name = "target_url",nullable = false)
    private String targetUrl;
    @Column(name = "signing_secret",nullable = false)
    private String signingSecret; // Used by go for HMAC-SHA256
    @Column(name = "active",nullable = false)
    private boolean isActive;

    @CreationTimestamp
    @Column(name = "created_at",nullable = false)
    private Instant createdAt;
}
