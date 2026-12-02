package com.abc.icbtc.repository;

import com.abc.icbtc.domain.AskRecord;
import org.springframework.data.jpa.repository.JpaRepository;

public interface AskRecordRepository extends JpaRepository<AskRecord, Long> {
}
