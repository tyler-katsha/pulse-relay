package com.tylers.pulseRelay.models;

import jakarta.persistence.*;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;
import org.hibernate.annotations.CreationTimestamp;

import java.time.Instant;
import java.util.UUID;

@Entity
@Table(name = "incidents")
@Data
@Builder
@AllArgsConstructor
@NoArgsConstructor
public class Incident {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    @Column(name = "id",nullable = false)
    private long id;

    @Column(name = "incident_id",unique = true,nullable = false,updatable = false)
    private UUID incidentId;

    @Column(name = "endpoint_id",nullable = false,updatable = false)
    private UUID endpointId;

    @Column(name = "anomaly_type",nullable = false)
    private String anomalyType;
    @Column(name = "severity",nullable = false)
    private String severity;
    @Column(name = "z_score",nullable = false)
    private double zScore;

    @Column(name = "observed_value",nullable = false)
    private double observedValue;

    @Column(name = "baseline_mean",nullable = false)
    private double baselineMean;

    @Column(name = "summary",nullable = false)
    private String summary;

    @Builder.Default
    @Column(name = "resolved",nullable = false)
    private boolean resolved = false;
    @CreationTimestamp
    @Column(name = "detected_at",nullable = false)
    private Instant detectedAt;
}
