package com.abc.icbtc.service;

import com.abc.icbtc.domain.ApprovalDelegation;
import com.abc.icbtc.repository.ApprovalDelegationRepository;
import com.abc.icbtc.repository.UserRepository;
import java.time.Instant;
import java.util.List;
import java.util.NoSuchElementException;
import java.util.Optional;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

/**
 * Approval delegations. Only ADMINISTRATORs may create or
 * deactivate delegations (enforced in SecurityConfig); this service
 * validates the delegation itself.
 *
 * <p>A delegation is usable only while it is active and its expiry (if
 * any) is in the future. Creating a delegation that is already expired is
 * rejected with 400.
 */
@Service
public class DelegationService {

    /** The four human-gated item types a delegation may cover. */
    public static final List<String> TARGET_TYPES = List.of(
            "RECOMMENDATION", "MIGRATION_MAPPING", "API_PLAN", "TEST_CASE",
            "REQUIREMENT_ANALYSIS");

    private final ApprovalDelegationRepository delegations;
    private final UserRepository users;

    public DelegationService(ApprovalDelegationRepository delegations, UserRepository users) {
        this.delegations = delegations;
        this.users = users;
    }

    @Transactional
    public ApprovalDelegation create(String delegator, String delegate,
                                     String targetType, Instant expiresAt) {
        if (delegator == null || delegator.isBlank()
                || delegate == null || delegate.isBlank()) {
            throw new IllegalArgumentException("Delegator and delegate are required");
        }
        String from = delegator.trim();
        String to = delegate.trim();
        if (from.equalsIgnoreCase(to)) {
            throw new IllegalArgumentException("A user cannot delegate approval power to themselves");
        }
        if (!users.existsByUsername(from)) {
            throw new IllegalArgumentException("Unknown delegator: " + from);
        }
        if (!users.existsByUsername(to)) {
            throw new IllegalArgumentException("Unknown delegate: " + to);
        }
        String type = targetType == null || targetType.isBlank() ? null : targetType.trim().toUpperCase();
        if (type != null && !TARGET_TYPES.contains(type)) {
            throw new IllegalArgumentException("Unknown delegation target type: " + targetType);
        }
        if (expiresAt != null && !expiresAt.isAfter(Instant.now())) {
            throw new IllegalArgumentException("Delegation expiry must be in the future");
        }
        return delegations.save(new ApprovalDelegation(from, to, type, expiresAt));
    }

    /** Delegations visible to a user: all for an admin, their own otherwise. */
    @Transactional(readOnly = true)
    public List<ApprovalDelegation> listFor(String username, boolean isAdmin) {
        if (isAdmin) {
            return delegations.findAll();
        }
        List<ApprovalDelegation> own = new java.util.ArrayList<>(delegations.findByDelegator(username));
        for (ApprovalDelegation d : delegations.findByDelegate(username)) {
            if (!own.contains(d)) {
                own.add(d);
            }
        }
        return own;
    }

    /** Deactivates a delegation. The row is kept as an audit trail. */
    @Transactional
    public ApprovalDelegation deactivate(Long id) {
        ApprovalDelegation delegation = delegations.findById(id)
                .orElseThrow(() -> new NoSuchElementException("Delegation not found: " + id));
        delegation.setActive(false);
        return delegations.save(delegation);
    }

    /**
     * The usable delegation under which {@code delegateUsername} is acting
     * for {@code targetType}, if any. A delegation covering all types
     * (targetType null) matches every type.
     */
    @Transactional(readOnly = true)
    public Optional<ApprovalDelegation> activeDelegationFor(String delegateUsername, String targetType) {
        return delegations.findByDelegateAndActiveTrue(delegateUsername).stream()
                .filter(ApprovalDelegation::isUsable)
                .filter(d -> d.getTargetType() == null
                        || d.getTargetType().equalsIgnoreCase(targetType))
                .findFirst();
    }
}
