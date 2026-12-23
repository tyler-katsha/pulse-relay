package com.tylers.pulseRelay.repository;

import com.tylers.pulseRelay.enums.EventStatus;
import com.tylers.pulseRelay.models.EventLog;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface EventLogRepository extends JpaRepository<EventLog,Long> {
    Optional<EventLog> findByEventId(UUID eventId);

    List<EventLog> findByTenantIdAndStatusOrderByCreatedAtDesc(UUID tenantId, EventStatus eventStatus);

    Optional<EventLog> findByEventIdAndTenantId(UUID eventId, UUID tenantId);
}
