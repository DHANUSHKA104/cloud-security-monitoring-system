package com.cloudsec.monitor.risk;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;

@Repository
public interface RiskScoreHistoryRepository extends JpaRepository<RiskScoreHistory, Long> {

    List<RiskScoreHistory> findByEntityTypeAndEntityIdOrderByRecordedAtAsc(String entityType, String entityId);

    List<RiskScoreHistory> findTop30ByEntityTypeAndEntityIdOrderByRecordedAtDesc(String entityType, String entityId);

    RiskScoreHistory findTop1ByEntityTypeAndEntityIdOrderByRecordedAtDesc(String entityType, String entityId);

    @Query("SELECT r FROM RiskScoreHistory r WHERE r.entityType = :entityType AND r.recordedAt >= :cutoff ORDER BY r.recordedAt ASC")
    List<RiskScoreHistory> findRecentHistory(@Param("entityType") String entityType, @Param("cutoff") Instant cutoff);
}
