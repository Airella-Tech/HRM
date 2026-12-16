package com.airella.hrm.rag.repository;

import com.airella.hrm.rag.entity.DocumentStatus;
import com.airella.hrm.rag.entity.RagDocument;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;
import java.util.UUID;
import java.util.List;

public interface RagDocumentRepository extends JpaRepository<RagDocument, UUID> {

    /** Same file already ingested for this company? */
    Optional<RagDocument> findFirstByContentHashAndStatusAndCompanyId(
            String contentHash, DocumentStatus status, Long companyId);

    /** Same, for a setup where the JWT has no company claim (company_id is null). */
    Optional<RagDocument> findFirstByContentHashAndStatusAndCompanyIdIsNull(
            String contentHash, DocumentStatus status);

    List<RagDocument> findAllByCompanyIdOrderByCreatedAtDesc(Long companyId);

    List<RagDocument> findAllByCompanyIdIsNullOrderByCreatedAtDesc();
}
