package com.cloudsec.monitor.event;

import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

@Repository
public interface SecurityEventRepository extends JpaRepository<SecurityEvent, UUID> {

    @Query(value = "SELECT * FROM security_events e WHERE " +
            "(CAST(:eventType AS varchar) IS NULL OR e.event_type = CAST(:eventType AS varchar)) AND " +
            "(CAST(:sourceIp AS varchar) IS NULL OR e.source_ip = CAST(:sourceIp AS varchar)) AND " +
            "(CAST(:username AS varchar) IS NULL OR LOWER(e.username) = LOWER(CAST(:username AS varchar))) AND " +
            "(CAST(:hostName AS varchar) IS NULL OR LOWER(e.host_name) = LOWER(CAST(:hostName AS varchar))) AND " +
            "(CAST(:severity AS varchar) IS NULL OR e.severity = CAST(:severity AS varchar)) AND " +
            "(CAST(:startTime AS timestamptz) IS NULL OR e.event_timestamp >= CAST(:startTime AS timestamptz)) AND " +
            "(CAST(:endTime AS timestamptz) IS NULL OR e.event_timestamp <= CAST(:endTime AS timestamptz)) AND " +
            "(CAST(:q AS varchar) IS NULL OR e.username ILIKE CAST(:qPattern AS varchar) OR e.host_name ILIKE CAST(:qPattern AS varchar) OR e.source_ip ILIKE CAST(:qPattern AS varchar) OR CAST(e.raw_payload AS TEXT) ILIKE CAST(:qPattern AS varchar)) " +
            "ORDER BY e.event_timestamp DESC",
            countQuery = "SELECT COUNT(*) FROM security_events e WHERE " +
                    "(CAST(:eventType AS varchar) IS NULL OR e.event_type = CAST(:eventType AS varchar)) AND " +
                    "(CAST(:sourceIp AS varchar) IS NULL OR e.source_ip = CAST(:sourceIp AS varchar)) AND " +
                    "(CAST(:username AS varchar) IS NULL OR LOWER(e.username) = LOWER(CAST(:username AS varchar))) AND " +
                    "(CAST(:hostName AS varchar) IS NULL OR LOWER(e.host_name) = LOWER(CAST(:hostName AS varchar))) AND " +
                    "(CAST(:severity AS varchar) IS NULL OR e.severity = CAST(:severity AS varchar)) AND " +
                    "(CAST(:startTime AS timestamptz) IS NULL OR e.event_timestamp >= CAST(:startTime AS timestamptz)) AND " +
                    "(CAST(:endTime AS timestamptz) IS NULL OR e.event_timestamp <= CAST(:endTime AS timestamptz)) AND " +
                    "(CAST(:q AS varchar) IS NULL OR e.username ILIKE CAST(:qPattern AS varchar) OR e.host_name ILIKE CAST(:qPattern AS varchar) OR e.source_ip ILIKE CAST(:qPattern AS varchar) OR CAST(e.raw_payload AS TEXT) ILIKE CAST(:qPattern AS varchar))",
            nativeQuery = true)
    Page<SecurityEvent> searchEventsSafe(
            @Param("eventType") String eventType,
            @Param("sourceIp") String sourceIp,
            @Param("username") String username,
            @Param("hostName") String hostName,
            @Param("severity") String severity,
            @Param("startTime") Instant startTime,
            @Param("endTime") Instant endTime,
            @Param("q") String q,
            @Param("qPattern") String qPattern,
            Pageable pageable
    );

    List<SecurityEvent> findTop50ByOrderByEventTimestampDesc();

    long countByEventTypeAndEventTimestampAfter(String eventType, Instant after);

    long countByEventTimestampAfter(Instant after);

    long countByHostNameAndEventTimestampAfter(String hostName, Instant after);

    long countByHostNameAndBlockedSourceTrueAndEventTimestampAfter(String hostName, Instant after);

    @Query("SELECT COUNT(e) FROM SecurityEvent e WHERE e.sourceIp = :sourceIp AND e.eventType = :eventType AND e.eventTimestamp >= :since")
    long countMatchingBySourceIpSince(@Param("sourceIp") String sourceIp, @Param("eventType") String eventType, @Param("since") Instant since);

    @Query("SELECT COUNT(e) FROM SecurityEvent e WHERE e.username = :username AND e.eventType = :eventType AND e.eventTimestamp >= :since")
    long countMatchingByUsernameSince(@Param("username") String username, @Param("eventType") String eventType, @Param("since") Instant since);

    @Query("SELECT COUNT(e) FROM SecurityEvent e WHERE e.correlationKey = :correlationKey AND e.eventTimestamp >= :since")
    long countByCorrelationKeySince(@Param("correlationKey") String correlationKey, @Param("since") Instant since);

    @Query("SELECT e.eventType, COUNT(e) FROM SecurityEvent e WHERE e.eventTimestamp >= :after GROUP BY e.eventType")
    List<Object[]> countByEventTypeGroup(@Param("after") Instant after);

    @Query("SELECT e FROM SecurityEvent e WHERE e.correlationKey = :correlationKey AND e.eventTimestamp >= :windowStart ORDER BY e.eventTimestamp ASC")
    List<SecurityEvent> findByCorrelationKeyAndWindow(
            @Param("correlationKey") String correlationKey,
            @Param("windowStart") Instant windowStart
    );

    @Query("SELECT e FROM SecurityEvent e WHERE e.sourceIp = :sourceIp AND e.eventType = :eventType AND e.eventTimestamp >= :windowStart ORDER BY e.eventTimestamp ASC")
    List<SecurityEvent> findBySourceIpAndEventTypeAndWindow(
            @Param("sourceIp") String sourceIp,
            @Param("eventType") String eventType,
            @Param("windowStart") Instant windowStart
    );

    @Query("SELECT e FROM SecurityEvent e WHERE e.username = :username AND e.eventType = :eventType AND e.eventTimestamp >= :windowStart ORDER BY e.eventTimestamp ASC")
    List<SecurityEvent> findByUsernameAndEventTypeAndWindow(
            @Param("username") String username,
            @Param("eventType") String eventType,
            @Param("windowStart") Instant windowStart
    );

    List<SecurityEvent> findByEventTimestampAfterOrderByEventTimestampAsc(Instant after);
}
