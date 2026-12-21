package com.docmind.service;

import com.docmind.config.AppProperties;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.vectorstore.SimpleVectorStore;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.stereotype.Service;

import java.io.File;

@Service
@RequiredArgsConstructor
public class VectorStorePersistenceService {

    private static final Logger log = LoggerFactory.getLogger(VectorStorePersistenceService.class);

    private final VectorStore vectorStore;
    private final AppProperties appProperties;
    private final Object lock = new Object();

    public void persist() {
        if (vectorStore instanceof SimpleVectorStore simpleVectorStore) {
            synchronized (lock) {
                File storageFile = new File(appProperties.getVectorStore().getStoragePath());
                File parentDir = storageFile.getParentFile();
                if (parentDir != null && !parentDir.exists() && !parentDir.mkdirs()) {
                    log.warn("Could not create parent directory for vector store: {}", parentDir.getAbsolutePath());
                }
                simpleVectorStore.save(storageFile);
                log.debug("Persisted vector store to {}", storageFile.getAbsolutePath());
            }
        }
    }
}
