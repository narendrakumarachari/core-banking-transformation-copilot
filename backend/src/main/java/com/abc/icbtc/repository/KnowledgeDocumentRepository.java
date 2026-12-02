package com.abc.icbtc.repository;

import com.abc.icbtc.domain.DocumentVisibility;
import com.abc.icbtc.domain.KnowledgeDocument;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;

public interface KnowledgeDocumentRepository extends JpaRepository<KnowledgeDocument, Long> {

    /** Documents of one visibility, for role-filtered listing. */
    Page<KnowledgeDocument> findByVisibility(DocumentVisibility visibility, Pageable pageable);
}
