package com.het.docmind.repository;

import com.het.docmind.entity.DocumentMetadata;
import com.het.docmind.entity.DocumentStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.UUID;

public interface DocumentMetadataRepo extends JpaRepository<DocumentMetadata, UUID> {

    List<DocumentMetadata> findAllByOrderByCreatedAtDesc();

    List<DocumentMetadata> findByStatus(DocumentStatus status);
}
