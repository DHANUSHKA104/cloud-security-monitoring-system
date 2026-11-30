package com.cloudsec.monitor.detection;

import jakarta.persistence.LockModeType;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Lock;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface SequenceTrackingRepository extends JpaRepository<SequenceTrackingInstance, UUID> {

    Optional<SequenceTrackingInstance> findByRuleIdAndCorrelationKey(UUID ruleId, String correlationKey);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT s FROM SequenceTrackingInstance s WHERE s.rule.id = :ruleId AND s.correlationKey = :correlationKey")
    Optional<SequenceTrackingInstance> findForUpdate(
            @Param("ruleId") UUID ruleId,
            @Param("correlationKey") String correlationKey
    );

    @Modifying
    @Query("DELETE FROM SequenceTrackingInstance s WHERE s.rule.id = :ruleId AND s.correlationKey = :correlationKey")
    void deleteByRuleAndCorrelationKey(
            @Param("ruleId") UUID ruleId,
            @Param("correlationKey") String correlationKey
    );

    @Modifying
    @Query("DELETE FROM SequenceTrackingInstance s WHERE s.expiresAt <= :now")
    int deleteExpired(@Param("now") Instant now);
}
