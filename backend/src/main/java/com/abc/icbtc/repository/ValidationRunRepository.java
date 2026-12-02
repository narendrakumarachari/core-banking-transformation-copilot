package com.abc.icbtc.repository;

import com.abc.icbtc.domain.ValidationRun;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ValidationRunRepository extends JpaRepository<ValidationRun, Long> {

    /** Latest validation run for an application. */
    Optional<ValidationRun> findFirstByApplicationNameOrderByRunAtDesc(String applicationName);
}
