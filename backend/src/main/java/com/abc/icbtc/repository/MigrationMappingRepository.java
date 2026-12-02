package com.abc.icbtc.repository;

import com.abc.icbtc.domain.MigrationMapping;
import java.util.List;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MigrationMappingRepository extends JpaRepository<MigrationMapping, Long> {

    Page<MigrationMapping> findByStatus(MigrationMapping.MappingStatus status, Pageable pageable);

    /** Mappings in any of the given statuses (the pending queue covers AI_SUGGESTED too). */
    List<MigrationMapping> findByStatusIn(List<MigrationMapping.MappingStatus> statuses);

    long countByStatus(MigrationMapping.MappingStatus status);

    Page<MigrationMapping> findByApplicationName(String applicationName, Pageable pageable);

    Page<MigrationMapping> findByStatusAndApplicationName(
            MigrationMapping.MappingStatus status, String applicationName, Pageable pageable);

    long countByApplicationName(String applicationName);

    long countByApplicationNameAndStatus(
            String applicationName, MigrationMapping.MappingStatus status);
}
