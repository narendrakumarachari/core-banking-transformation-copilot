package com.abc.icbtc.repository;

import com.abc.icbtc.domain.LegacyCodeSample;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface LegacyCodeSampleRepository extends JpaRepository<LegacyCodeSample, Long> {

    List<LegacyCodeSample> findByApplicationName(String applicationName);
}
