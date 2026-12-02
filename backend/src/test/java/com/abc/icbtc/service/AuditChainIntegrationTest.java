package com.abc.icbtc.service;

import static org.assertj.core.api.Assertions.assertThat;

import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.transaction.annotation.Transactional;

/** The audit trail is hash-chained: any edit or deletion of a row is detected. */
@SpringBootTest
@Transactional
class AuditChainIntegrationTest {

    @Autowired
    private AuditService auditService;

    @Autowired
    private JdbcTemplate jdbc;

    @Autowired
    private EntityManager em;

    /** Writes pending rows, then forgets cached entities so verify reads what the database holds. */
    private void tamper(String sql, Object... args) {
        em.flush();
        jdbc.update(sql, args);
        em.clear();
    }

    @Test
    void untouchedChainVerifies() {
        auditService.record("tester", "CHAIN_TEST", "first");
        auditService.record("tester", "CHAIN_TEST", "second");
        AuditChainVerification v = auditService.verifyChain();
        assertThat(v.intact()).as(v.message()).isTrue();
        assertThat(v.chainedRows()).isGreaterThanOrEqualTo(2);
    }

    @Test
    void editedRowIsDetected() {
        auditService.record("tester", "CHAIN_TEST", "approved by alice");
        auditService.record("tester", "CHAIN_TEST", "later event");
        Long id = jdbc.queryForObject(
                "SELECT id FROM audit_events WHERE details = 'approved by alice'", Long.class);
        tamper("UPDATE audit_events SET details = 'approved by mallory' WHERE id = ?", id);

        AuditChainVerification v = auditService.verifyChain();
        assertThat(v.intact()).isFalse();
        assertThat(v.firstBrokenId()).isEqualTo(id);
        assertThat(v.message()).contains("changed");
    }

    @Test
    void deletedRowIsDetected() {
        auditService.record("tester", "CHAIN_TEST", "a");
        auditService.record("tester", "CHAIN_TEST", "b");
        auditService.record("tester", "CHAIN_TEST", "c");
        tamper("DELETE FROM audit_events WHERE details = 'b' AND action = 'CHAIN_TEST'");
        assertThat(auditService.verifyChain().intact()).isFalse();
    }

    @Test
    void deletedNewestRowIsDetectedByTheHead() {
        auditService.record("tester", "CHAIN_TEST", "only-newest");
        tamper("DELETE FROM audit_events WHERE details = 'only-newest'");
        AuditChainVerification v = auditService.verifyChain();
        assertThat(v.intact()).isFalse();
        assertThat(v.headMatches()).isFalse();
    }
}
