package com.manacommunity.common.outbox;

import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface DomainEventOutboxRepository extends JpaRepository<DomainEventOutboxEntity, Long> {

    List<DomainEventOutboxEntity> findByStatusAndNextAttemptAtLessThanEqualOrderByCreatedAtAsc(
            OutboxStatus status,
            Instant dueBefore,
            Pageable pageable
    );

    List<DomainEventOutboxEntity> findByStatusOrderByCreatedAtDesc(OutboxStatus status, Pageable pageable);

    Optional<DomainEventOutboxEntity> findByEventId(String eventId);

    long countByStatus(OutboxStatus status);
}
