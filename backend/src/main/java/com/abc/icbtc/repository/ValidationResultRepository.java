package com.abc.icbtc.repository;

import com.abc.icbtc.domain.ValidationResult;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ValidationResultRepository extends JpaRepository<ValidationResult, Long> {

    List<ValidationResult> findByValidationRunIdOrderByIdAsc(Long validationRunId);
}
