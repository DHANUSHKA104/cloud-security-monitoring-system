package com.cloudsec.monitor.detection;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.List;
import java.util.UUID;

@Repository
public interface AlertEvidenceRepository extends JpaRepository<AlertEvidence, Long> {

    List<AlertEvidence> findByAlertIdOrderByStepOrderAsc(UUID alertId);

    boolean existsByAlertIdAndEventId(UUID alertId, UUID eventId);

    long countByAlertId(UUID alertId);
}
