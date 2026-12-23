package com.tylers.pulseRelay.repository;

import com.tylers.pulseRelay.dto.WebhookEndpointResponse;
import com.tylers.pulseRelay.models.WebhookEndpoint;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface WebhookEndpointRepository extends JpaRepository<WebhookEndpoint,Long> {
    Optional<WebhookEndpoint> findByPublicIdAndTenantId(UUID publicId, UUID tenantId);

    List<WebhookEndpoint> findByTenantIdOrderByCreatedAtDesc(UUID tenantId);
}
