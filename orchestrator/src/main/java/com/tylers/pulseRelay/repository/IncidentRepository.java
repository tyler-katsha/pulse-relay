package com.tylers.pulseRelay.repository;

import com.tylers.pulseRelay.dto.IncidentAlertMessage;
import com.tylers.pulseRelay.models.Incident;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface IncidentRepository extends JpaRepository<Incident,Long> {
    @Query("""
        SELECT i FROM Incident i
        JOIN WebhookEndpoint e ON i.endpointId = e.publicId
        WHERE e.tenantId = :tenantId
        ORDER BY i.detectedAt DESC
    """)
    List<Incident> findAllByTenantIdOrderByDetectedAtDesc(@Param("tenantId") UUID tenantId);

    @Query("""
        SELECT i FROM Incident i
        JOIN WebhookEndpoint e ON i.endpointId = e.publicId
        WHERE i.incidentId = :incidentId AND e.tenantId = :tenantId
    """)
    Optional<Incident> findByIncidentIdAndTenantId(
            @Param("incidentId") UUID incidentId,
            @Param("tenantId") UUID tenantId
    );
}
