package com.docmind.config;

import lombok.AllArgsConstructor;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;
import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.context.annotation.Configuration;

@Configuration
@ConfigurationProperties(prefix = "app")
@Getter
@Setter
public class AppProperties {

    private VectorStoreProperties vectorStore = new VectorStoreProperties();
    private RagProperties rag = new RagProperties();
    private CorsProperties cors = new CorsProperties();

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class VectorStoreProperties {
        private String storagePath = "./data/vector-store.json";
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class RagProperties {
        private Integer chunkSize = 700;
        private Integer minChunkSizeChars = 350;
        private Integer minChunkLengthToEmbed = 5;
        private Integer maxNumChunks = 10000;
        private Integer chunkOverlap = 100;
        private Integer topK = 5;
        private Double similarityThreshold = 0.0;
    }

    @Getter
    @Setter
    @NoArgsConstructor
    @AllArgsConstructor
    public static class CorsProperties {
        private String allowedOrigins = "*";
        private String allowedMethods = "GET,POST,PUT,DELETE,OPTIONS";
        private String allowedHeaders = "*";
    }
}
