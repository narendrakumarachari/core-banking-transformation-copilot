-- ICBTC Flyway migration V14 — knowledge-document visibility.
-- Postgres profile only; the H2 default profile creates the schema from the
-- JPA entities instead. Keep this migration in sync with the entity in
-- com.abc.icbtc.domain.KnowledgeDocument.
--
-- RESTRICTED documents are visible only to ADMINISTRATOR and
-- COMPLIANCE_OFFICER (list, detail and ask retrieval). All documents
-- created before default to GENERAL.

ALTER TABLE knowledge_documents
    ADD COLUMN IF NOT EXISTS visibility VARCHAR(20) NOT NULL DEFAULT 'GENERAL';

CREATE INDEX IF NOT EXISTS idx_knowledge_documents_visibility
    ON knowledge_documents (visibility);
