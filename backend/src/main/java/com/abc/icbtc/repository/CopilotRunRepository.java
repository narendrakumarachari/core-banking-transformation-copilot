package com.abc.icbtc.repository;

import com.abc.icbtc.domain.CopilotRun;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface CopilotRunRepository extends JpaRepository<CopilotRun, Long> {

    List<CopilotRun> findTop20ByOrderByRequestedAtDesc();
}
