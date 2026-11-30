package com.cloudsec.monitor.blocklist;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface IpAllowlistRepository extends JpaRepository<IpAllowlist, UUID> {
    Optional<IpAllowlist> findByCidr(String cidr);
    boolean existsByCidr(String cidr);
}
