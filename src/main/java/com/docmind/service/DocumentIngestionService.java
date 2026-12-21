package com.docmind.service;

import com.docmind.config.AppProperties;
import com.docmind.entity.DocumentMetadata;
import com.docmind.entity.DocumentStatus;
import com.docmind.exception.DocumentProcessingException;
import com.docmind.repository.DocumentMetadataRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.document.Document;
import org.springframework.ai.transformer.splitter.TokenTextSplitter;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.stereotype.Service;

import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

@Service
@RequiredArgsConstructor
public class DocumentIngestionService {

    private static final Logger log = LoggerFactory.getLogger(DocumentIngestionService.class);

    private final VectorStore vectorStore;
    private final VectorStorePersistenceService vectorStorePersistenceService;
    private final DocumentMetadataRepository documentMetadataRepository;
    private final AppProperties appProperties;

    public int ingest(DocumentMetadata metadata, List<Document> parsedDocs) {
        log.info("Ingesting document id={} fileName={} size={}",
                metadata.getId(), metadata.getFileName(), metadata.getFileSize());

        try {
            metadata.setStatus(DocumentStatus.PROCESSING);
            metadata.setTotalPages(parsedDocs.size());
            metadata.setUpdatedAt(LocalDateTime.now());
            documentMetadataRepository.save(metadata);

            // 1. Split parsed documents into token-based chunks
            TokenTextSplitter splitter = TokenTextSplitter.builder()
                    .withChunkSize(appProperties.getRag().getChunkSize())
                    .withMinChunkSizeChars(appProperties.getRag().getMinChunkSizeChars())
                    .withMinChunkLengthToEmbed(appProperties.getRag().getMinChunkLengthToEmbed())
                    .withMaxNumChunks(appProperties.getRag().getMaxNumChunks())
                    .withKeepSeparator(true)
                    .build();

            List<Document> chunks = splitter.apply(parsedDocs);

            if (chunks.isEmpty()) {
                metadata.setStatus(DocumentStatus.FAILED);
                metadata.setErrorMessage("Document appears to be empty or unscannable.");
                metadata.setUpdatedAt(LocalDateTime.now());
                documentMetadataRepository.save(metadata);
                throw new DocumentProcessingException("Document appears to be empty or unscannable.");
            }

            // 2. Enrich each chunk with document & user isolation metadata
            List<Document> enrichedChunks = new ArrayList<>(chunks.size());
            for (int i = 0; i < chunks.size(); i++) {
                Document chunk = chunks.get(i);
                Map<String, Object> enrichedMetadata = new HashMap<>(chunk.getMetadata());
                enrichedMetadata.put("document_id", metadata.getId().toString());
                enrichedMetadata.put("file_name", metadata.getFileName());
                enrichedMetadata.put("content_type", metadata.getContentType());
                enrichedMetadata.put("chunk_index", i);
                // Store user_id as String for exact metadata filter matching
                enrichedMetadata.put("user_id", String.valueOf(metadata.getUser().getId()));

                Object pageNumber = chunk.getMetadata().get("page_number");
                if (pageNumber == null) {
                    pageNumber = chunk.getMetadata().get("pageNumber");
                }
                if (pageNumber != null) {
                    enrichedMetadata.put("page_number", pageNumber);
                }

                String text = chunk.getText() != null ? chunk.getText() : "";
                enrichedChunks.add(new Document(text, enrichedMetadata));
            }

            // 3. Generate embeddings, store in VectorStore, and persist locally
            log.info("Storing {} enriched chunks into VectorStore for {}", enrichedChunks.size(), metadata.getFileName());
            vectorStore.add(enrichedChunks);
            vectorStorePersistenceService.persist();

            // 4. Mark metadata record as INDEXED in MySQL
            metadata.setStatus(DocumentStatus.INDEXED);
            metadata.setTotalChunks(enrichedChunks.size());
            metadata.setErrorMessage(null);
            metadata.setUpdatedAt(LocalDateTime.now());
            documentMetadataRepository.save(metadata);

            log.info("Successfully indexed document {} with {} chunks", metadata.getFileName(), enrichedChunks.size());
            return enrichedChunks.size();

        } catch (DocumentProcessingException ex) {
            throw ex;
        } catch (Exception ex) {
            log.error("Failed to ingest document {}: {}", metadata.getFileName(), ex.getMessage(), ex);
            metadata.setStatus(DocumentStatus.FAILED);
            metadata.setErrorMessage(ex.getMessage());
            metadata.setUpdatedAt(LocalDateTime.now());
            documentMetadataRepository.save(metadata);
            throw new DocumentProcessingException("Failed to ingest document: " + ex.getMessage(), ex);
        }
    }
}
