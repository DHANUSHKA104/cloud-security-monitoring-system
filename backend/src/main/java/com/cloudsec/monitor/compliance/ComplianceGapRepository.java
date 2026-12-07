package com.cloudsec.monitor.compliance;

import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.JpaSpecificationExecutor;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;
import org.springframework.stereotype.Repository;

import java.util.Collection;
import java.util.List;
import java.util.UUID;

@Repository
public interface ComplianceGapRepository
        extends JpaRepository<ComplianceGap, UUID>, JpaSpecificationExecutor<ComplianceGap> {

    List<ComplianceGap> findByAssetId(UUID assetId);

    long countByAssetIdAndStatusNotIn(UUID assetId, Collection<ComplianceStatus> statuses);

    @Query("""
            SELECT c.severity, COUNT(c)
            FROM ComplianceGap c
            WHERE c.asset.id = :assetId
              AND c.status NOT IN :excludedStatuses
            GROUP BY c.severity
            """)
    List<Object[]> countBySeverityForAsset(
            @Param("assetId") UUID assetId,
            @Param("excludedStatuses") Collection<ComplianceStatus> excludedStatuses
    );

    @Query("""
            SELECT c.severity, COUNT(c)
            FROM ComplianceGap c
            WHERE c.status NOT IN :excludedStatuses
            GROUP BY c.severity
            """)
    List<Object[]> countBySeverityGlobal(
            @Param("excludedStatuses") Collection<ComplianceStatus> excludedStatuses
    );

    long countByStatus(ComplianceStatus status);
}
