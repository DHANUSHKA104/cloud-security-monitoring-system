package com.cloudsec.monitor.blocklist;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface IpBlocklistRepository extends JpaRepository<IpBlocklist, UUID> {

    Optional<IpBlocklist> findByIpAddress(String ipAddress);

    List<IpBlocklist> findByExpiresAtAfterOrderByBlockedAtDesc(Instant now);

    @Modifying
    @Query("DELETE FROM IpBlocklist b WHERE b.ipAddress = :ipAddress")
    void deleteByIpAddress(String ipAddress);

    @Modifying
    @Query("DELETE FROM IpBlocklist b WHERE b.expiresAt <= :now")
    void deleteByExpiresAtBefore(Instant now);
}
