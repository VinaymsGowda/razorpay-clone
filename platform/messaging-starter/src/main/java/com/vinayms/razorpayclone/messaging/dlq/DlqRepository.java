package com.vinayms.razorpayclone.messaging.dlq;

import jakarta.persistence.LockModeType;
import jakarta.persistence.QueryHint;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.QueryHints;
import org.springframework.data.repository.query.Param;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

public interface DlqRepository extends JpaRepository<DlqEvent, UUID> {

    /** Due PENDING rows, oldest first, locked with SKIP LOCKED so several instances never replay the same row. */
    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @QueryHints(@QueryHint(name = "jakarta.persistence.lock.timeout", value = "-2"))
    @Query("""
            SELECT d FROM DlqEvent d
            WHERE d.status = :status
              AND d.nextAttemptAt <= :now
            ORDER BY d.createdAt ASC, d.id ASC
            """)
    List<DlqEvent> findDue(@Param("status") DlqStatus status,
                           @Param("now") LocalDateTime now,
                           Pageable pageable);

    List<DlqEvent> findByStatusOrderByCreatedAtDesc(DlqStatus status, Pageable pageable);
}
