package com.abc.icbtc.repository;

import com.abc.icbtc.domain.ApprovalDelegation;
import java.util.List;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ApprovalDelegationRepository extends JpaRepository<ApprovalDelegation, Long> {

    List<ApprovalDelegation> findByDelegateAndActiveTrue(String delegate);

    List<ApprovalDelegation> findByDelegator(String delegator);

    List<ApprovalDelegation> findByDelegate(String delegate);
}
