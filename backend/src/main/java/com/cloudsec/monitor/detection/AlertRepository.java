package com.cloudsec.monitor.detection;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface AlertRepository extends JpaRepository<Alert, UUID> {

    @Query("SELECT a FROM Alert a WHERE a.dedupKey = :dedupKey AND a.status NOT IN ('RESOLVED', 'CLOSED')")
    Optional<Alert> findActiveByDedupKey(@Param("dedupKey") String dedupKey);

    List<Alert> findByStatusNotInOrderByLastSeenAtDesc(Collection<String> statuses);

    List<Alert> findByIncidentIdOrderByLastSeenAtDesc(UUID incidentId);

    @Query("SELECT a FROM Alert a WHERE a.correlationKey = :correlationKey AND a.incidentId IS NOT NULL AND a.status NOT IN ('RESOLVED', 'CLOSED') ORDER BY a.lastSeenAt DESC")
    List<Alert> findOpenAlertsForCorrelation(@Param("correlationKey") String correlationKey);

    Page<Alert> findAllByOrderByLastSeenAtDesc(Pageable pageable);

    long countByStatusNotIn(Collection<String> statuses);

    long countBySeverityAndStatusNotIn(String severity, Collection<String> statuses);

    @Query("SELECT a.severity, COUNT(a) FROM Alert a WHERE a.status NOT IN ('RESOLVED', 'CLOSED') GROUP BY a.severity")
    List<Object[]> countActiveGroupedBySeverity();

    List<Alert> findByHostNameIgnoreCaseAndStatusNotIn(String hostName, Collection<String> statuses);

    List<Alert> findByUsernameIgnoreCaseAndStatusNotIn(String username, Collection<String> statuses);
}
