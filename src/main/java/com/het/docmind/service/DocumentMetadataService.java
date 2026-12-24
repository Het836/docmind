package com.het.docmind.service;

import com.het.docmind.dto.DocumentMetadataDto;
import com.het.docmind.dto.DocumentResponseDto;
import com.het.docmind.entity.DocumentMetadata;
import com.het.docmind.entity.DocumentStatus;
import com.het.docmind.entity.User;
import com.het.docmind.exception.DocumentProcessingException;
import com.het.docmind.exception.ResourceNotFoundException;
import com.het.docmind.repository.DocumentMetadataRepo;
import jakarta.transaction.Transactional;
import lombok.RequiredArgsConstructor;
import org.modelmapper.ModelMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class DocumentMetadataService {

    private static final Logger log = LoggerFactory.getLogger(DocumentMetadataService.class);

    private final DocumentMetadataRepo documentMetadataRepo;
    private final JdbcTemplate jdbcTemplate;
    private final DocumentParserService parserService;
    private final DocumentIngestionService ingestionService;
    private final ModelMapper modelMapper;

    @Value("${spring.ai.vectorstore.pgvector.table-name:vector_store}")
    private String vectorTableName;

    @Value("${spring.ai.vectorstore.pgvector.schema-name:public}")
    private String vectorSchemaName;

    // Method to upload and parse document
//    @Transactional
    public DocumentResponseDto uploadAndProcess(MultipartFile file, User user) {

        String fileName = file.getOriginalFilename() == null ? "document" : file.getOriginalFilename();
        String contentType = file.getContentType() == null ? "application/octet-stream" : file.getContentType();

        // document meta data create
        // Storing user details with document metadata
        DocumentMetadata documentMetadata = DocumentMetadata
                .builder()
                .fileName(fileName)
                .contentType(contentType)
                .status(DocumentStatus.UPLOADING)
                .fileSize(file.getSize())
                .createdAt(LocalDateTime.now())
                .user(user)
                .build();

        // save the document meta data
        documentMetadata = documentMetadataRepo.save(documentMetadata);

        try {
            List<Document> parsedDocs = parserService.parse(file);
            int chunksCreated = ingestionService.ingest(documentMetadata, parsedDocs);

            return DocumentResponseDto.builder()
                    .id(documentMetadata.getId())
                    .fileName(documentMetadata.getFileName())
                    .fileSize(documentMetadata.getFileSize())
                    .chunksCreated(chunksCreated)
                    .status(documentMetadata.getStatus())
                    .message("Document successfully processed and indexed.")
                    .userId(user.getId())
                    .build();
        } catch (Exception ex) {
            documentMetadata.setStatus(DocumentStatus.FAILED);
            documentMetadata.setErrorMessage(ex.getMessage());
            documentMetadataRepo.save(documentMetadata);
            log.error("Failed to process document [id={}, name={}]", documentMetadata.getId(), fileName, ex);

            if (ex instanceof DocumentProcessingException) {
                throw (DocumentProcessingException) ex;
            }
            throw new DocumentProcessingException("Failed to process document: " + fileName, ex);
        }
    }

//    @Transactional
    public List<DocumentResponseDto> uploadMultipleDocuments(List<MultipartFile> files, User user) {
        List<DocumentResponseDto> responses = new ArrayList<>();

        for (MultipartFile file : files) {
            String fileName = file.getOriginalFilename() == null ? "document" : file.getOriginalFilename();
            try {
                responses.add(this.uploadAndProcess(file, user));
            } catch (Exception ex) {
                log.warn("Skipping failed document upload: {}", fileName, ex);
                responses.add(DocumentResponseDto.builder()
                        .fileName(fileName)
                        .fileSize(file.getSize())
                        .status(DocumentStatus.FAILED)
                        .chunksCreated(0)
                        .message("Document failed to process: " + ex.getMessage())
                        .build());
            }
        }
        return responses;
    }


    // to get all the documents: This method is useful for admin
    public List<DocumentMetadataDto> getAllDocuments() {
        List<DocumentMetadata> allDocs = documentMetadataRepo.findAllByOrderByCreatedAtDesc();

        return allDocs
                .stream()
                .map(docMetadata -> modelMapper.map(docMetadata, DocumentMetadataDto.class))
                .toList();
    }

    public List<DocumentMetadataDto> getAllDocumentsByUser(User user) {
        List<DocumentMetadata> userDocs = documentMetadataRepo.findByUserOrderByCreatedAtDesc(user);

        return userDocs
                .stream()
                .map(docMetadata -> modelMapper.map(docMetadata, DocumentMetadataDto.class))
                .toList();
    }

    public DocumentMetadataDto getDocumentById(UUID id) {
        DocumentMetadata documentMetadata = documentMetadataRepo.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Document with given id not found !!"));

        return modelMapper.map(documentMetadata, DocumentMetadataDto.class);
    }

//    @Transactional
    public void deleteDocument(UUID id) {
        DocumentMetadata documentMetadata = documentMetadataRepo.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Document with given id not found !!"));

        try {
            String qualifiedTable = quoteIdentifier(vectorSchemaName) + "." + quoteIdentifier(vectorTableName);
            String deleteVectorSql = "DELETE FROM " + qualifiedTable
                    + " WHERE metadata->>'documentId' = ?";
            int deletedCount = jdbcTemplate.update(deleteVectorSql, id.toString());
            log.info("Deleted {} vector chunks for document id {}", deletedCount, id);
        } catch (Exception ex) {
            log.error("Could not delete vectors for document id {}", id, ex);
            throw new DocumentProcessingException("Could not delete document vectors", ex);
        }

        documentMetadataRepo.delete(documentMetadata);
    }

    private String quoteIdentifier(String identifier) {
        if (identifier == null || !identifier.matches("[A-Za-z_][A-Za-z0-9_$]*")) {
            throw new IllegalArgumentException("Invalid vector store database identifier: " + identifier);
        }
        return "\"" + identifier + "\"";
    }
}

