package com.docmind.service;

import com.docmind.dto.DocumentMetadataDto;
import com.docmind.dto.DocumentResponseDto;
import com.docmind.entity.DocumentMetadata;
import com.docmind.entity.DocumentStatus;
import com.docmind.entity.User;
import com.docmind.exception.DocumentProcessingException;
import com.docmind.exception.ResourceNotFoundException;
import com.docmind.repository.DocumentMetadataRepository;
import lombok.RequiredArgsConstructor;
import org.modelmapper.ModelMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.ai.vectorstore.filter.Filter;
import org.springframework.ai.vectorstore.filter.FilterExpressionBuilder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@Service
@RequiredArgsConstructor
public class DocumentMetadataService {

    private static final Logger log = LoggerFactory.getLogger(DocumentMetadataService.class);

    private final DocumentMetadataRepository documentMetadataRepository;
    private final VectorStore vectorStore;
    private final VectorStorePersistenceService vectorStorePersistenceService;
    private final DocumentParserService parserService;
    private final DocumentIngestionService ingestionService;
    private final ModelMapper modelMapper;

    public DocumentResponseDto uploadAndProcess(MultipartFile file, User user) {
        String fileName = file.getOriginalFilename() != null ? file.getOriginalFilename() : "document";
        String contentType = file.getContentType() != null ? file.getContentType() : "application/octet-stream";

        DocumentMetadata metadata = DocumentMetadata.builder()
                .fileName(fileName)
                .contentType(contentType)
                .fileSize(file.getSize())
                .status(DocumentStatus.UPLOADING)
                .createdAt(LocalDateTime.now())
                .updatedAt(LocalDateTime.now())
                .user(user)
                .build();

        metadata = documentMetadataRepository.save(metadata);

        int chunksCreated;
        try {
            List<Document> parsedDocs = parserService.parse(file);
            chunksCreated = ingestionService.ingest(metadata, parsedDocs);
        } catch (DocumentProcessingException ex) {
            log.info("Deleting DocumentMetadata id={} due to failed processing", metadata.getId());
            documentMetadataRepository.delete(metadata);
            throw ex;
        }

        return DocumentResponseDto.builder()
                .id(metadata.getId())
                .fileName(metadata.getFileName())
                .fileSize(metadata.getFileSize())
                .status(metadata.getStatus())
                .chunksCreated(chunksCreated)
                .message("Document successfully processed and indexed")
                .userId(user.getId())
                .build();
    }

    public List<DocumentResponseDto> uploadMultipleDocuments(List<MultipartFile> files, User user) {
        List<DocumentResponseDto> responses = new ArrayList<>();
        for (MultipartFile file : files) {
            responses.add(uploadAndProcess(file, user));
        }
        return responses;
    }

    public List<DocumentMetadataDto> getAllDocuments() {
        return documentMetadataRepository.findAllByOrderByCreatedAtDesc()
                .stream()
                .map(doc -> modelMapper.map(doc, DocumentMetadataDto.class))
                .toList();
    }

    public List<DocumentMetadataDto> getAllDocumentsByUser(User user) {
        return documentMetadataRepository.findByUserOrderByCreatedAtDesc(user)
                .stream()
                .map(doc -> modelMapper.map(doc, DocumentMetadataDto.class))
                .toList();
    }

    public DocumentMetadataDto getDocumentById(UUID id, User user) {
        DocumentMetadata document = documentMetadataRepository.findByIdAndUser(id, user)
                .orElseThrow(() -> new ResourceNotFoundException("Document with id " + id + " not found"));
        return modelMapper.map(document, DocumentMetadataDto.class);
    }

    @Transactional
    public void deleteDocument(UUID id, User user) {
        DocumentMetadata document = documentMetadataRepository.findByIdAndUser(id, user)
                .orElseThrow(() -> new ResourceNotFoundException("Document with id " + id + " not found"));

        try {
            Filter.Expression deleteFilter = new FilterExpressionBuilder()
                    .eq("document_id", id.toString())
                    .build();
            vectorStore.delete(deleteFilter);
            vectorStorePersistenceService.persist();
            log.info("Deleted vector chunks for document id={}", id);
        } catch (Exception ex) {
            log.warn("Could not delete vectors from vector store: {}", ex.getMessage());
        }

        documentMetadataRepository.delete(document);
        log.info("Deleted document metadata id={} for user={}", id, user.getUsername());
    }
}
