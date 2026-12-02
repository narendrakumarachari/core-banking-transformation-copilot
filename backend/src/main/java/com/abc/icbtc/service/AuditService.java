package com.abc.icbtc.service;

import com.abc.icbtc.common.AccountNumberMasker;
import com.abc.icbtc.domain.AuditChainHead;
import com.abc.icbtc.domain.AuditEvent;
import com.abc.icbtc.repository.AuditChainHeadRepository;
import com.abc.icbtc.repository.AuditEventRepository;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.HexFormat;
import java.util.List;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;

/**
 * Writes append-only audit records. Audit rows are never updated or deleted
 * by the application; they are the traceability record for sensitive actions
 * such as logins and approvals.
 *
 * <p>account numbers in audit details are masked before
 * the row is stored and before the log line is written, so a full account
 * number never lands in the audit history or the logs.
 *
 * <p>Tamper evidence: every row stores the hash of the previous row and a
 * SHA-256 over that link plus its own content, so editing or deleting any row
 * breaks the chain ({@link #verifyChain()}). Writers serialise on the single
 * {@code audit_chain_head} row. On PostgreSQL, migration V17 also adds triggers
 * that reject UPDATE, DELETE and TRUNCATE on {@code audit_events}.
 */
@Service
public class AuditService {

    private static final Logger log = LoggerFactory.getLogger(AuditService.class);

    private final AuditEventRepository auditEventRepository;
    private final AuditChainHeadRepository chainHeadRepository;

    public AuditService(AuditEventRepository auditEventRepository,
            AuditChainHeadRepository chainHeadRepository) {
        this.auditEventRepository = auditEventRepository;
        this.chainHeadRepository = chainHeadRepository;
    }

    @Transactional
    public void record(String username, String action, String details) {
        String safeDetails = AccountNumberMasker.maskInText(details);
        AuditChainHead head = chainHeadRepository.lockHead().orElseGet(() -> {
            chainHeadRepository.saveAndFlush(new AuditChainHead());
            return chainHeadRepository.lockHead().orElseThrow();
        });
        AuditEvent event = new AuditEvent(username, action, safeDetails);
        String prev = head.getLastHash();
        event.chain(prev, hash(prev, event));
        AuditEvent saved = auditEventRepository.save(event);
        head.advance(saved.getRowHash(), saved.getId());
        log.info("AUDIT user={} action={} details={}", username, action, safeDetails);
    }

    /**
     * Re-computes the whole chain in id order. Rows from before the chain
     * existed (no hash) are counted as legacy and skipped.
     */
    @Transactional(readOnly = true)
    public AuditChainVerification verifyChain() {
        List<AuditEvent> events = auditEventRepository.findAllByOrderByIdAsc();
        long legacy = 0;
        long chained = 0;
        String expectedPrev = AuditChainHead.GENESIS;
        AuditEvent last = null;
        for (AuditEvent e : events) {
            if (e.getRowHash() == null) {
                legacy++;
                continue;
            }
            chained++;
            boolean linkOk = expectedPrev.equals(e.getPrevHash());
            boolean hashOk = hash(e.getPrevHash(), e).equals(e.getRowHash());
            if (!linkOk || !hashOk) {
                String why = !hashOk ? "content of audit row " + e.getId() + " was changed"
                        : "a row before audit row " + e.getId() + " was removed or reordered";
                return new AuditChainVerification(false, chained, legacy, e.getId(), false,
                        "Chain broken: " + why + ".");
            }
            expectedPrev = e.getRowHash();
            last = e;
        }
        AuditChainHead head = chainHeadRepository.findById(AuditChainHead.ID).orElse(null);
        boolean headMatches = last == null
                ? head == null || AuditChainHead.GENESIS.equals(head.getLastHash())
                : head != null && last.getRowHash().equals(head.getLastHash());
        String message = headMatches
                ? "Audit chain intact: " + chained + " row(s) verified" + (legacy > 0 ? ", " + legacy + " legacy row(s) not covered." : ".")
                : "Chain head does not match the newest row: the latest audit row(s) were removed.";
        return new AuditChainVerification(headMatches, chained, legacy, null, headMatches, message);
    }

    static String hash(String prev, AuditEvent e) {
        String material = prev + "|" + e.getUsername() + "|" + e.getAction() + "|"
                + (e.getDetails() == null ? "" : e.getDetails()) + "|" + e.getCreatedAt().toEpochMilli();
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(material.getBytes(StandardCharsets.UTF_8));
            return HexFormat.of().formatHex(digest);
        } catch (NoSuchAlgorithmException ex) {
            throw new IllegalStateException("SHA-256 unavailable", ex);
        }
    }

    /**
     * Records a rejected Knowledge Assistant question (prompt-injection screening). Runs in its own transaction so the
     * rejection is still audited even though the asking transaction is
     * rolled back when the 400 is thrown. The question is stored only as
     * a short preview, with account numbers masked.
     */
    @Transactional(propagation = Propagation.REQUIRES_NEW)
    public void recordRejectedAsk(String username, String matchedPattern, String question) {
        String preview = question == null ? "" : question;
        if (preview.length() > 120) {
            preview = preview.substring(0, 120) + "…";
        }
        record(username, "KNOWLEDGE_ASK_REJECTED",
                "Rejected question (matched injection pattern '" + matchedPattern + "'): " + preview);
    }

    @Transactional
    public void recordLogin(String username) {
        record(username, "LOGIN", "User logged in");
    }

    /** Records an approval-type action. */
    @Transactional
    public void recordApproval(String username, String targetType, String targetId, String decision) {
        record(username, "APPROVAL_" + decision.toUpperCase(),
                targetType + " " + targetId + " " + decision.toLowerCase());
    }

    @Transactional(readOnly = true)
    public Page<AuditEvent> findAll(Pageable pageable) {
        return auditEventRepository.findAll(pageable);
    }
}
