package com.abc.icbtc.repository;

import com.abc.icbtc.domain.MigrationTemplate;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface MigrationTemplateRepository extends JpaRepository<MigrationTemplate, Long> {

    Optional<MigrationTemplate> findFirstByApplicationNameOrderByGeneratedAtDescIdDesc(
            String applicationName);
}
