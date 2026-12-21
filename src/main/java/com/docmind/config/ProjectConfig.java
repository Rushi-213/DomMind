package com.docmind.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.modelmapper.ModelMapper;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.client.advisor.MessageChatMemoryAdvisor;
import org.springframework.ai.chat.client.advisor.SimpleLoggerAdvisor;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.document.Document;
import org.springframework.ai.embedding.AbstractEmbeddingModel;
import org.springframework.ai.embedding.Embedding;
import org.springframework.ai.embedding.EmbeddingModel;
import org.springframework.ai.embedding.EmbeddingRequest;
import org.springframework.ai.embedding.EmbeddingResponse;
import org.springframework.ai.vectorstore.SimpleVectorStore;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.http.MediaType;
import org.springframework.web.client.RestClient;

import java.io.File;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

@Configuration
public class ProjectConfig {

    private static final Logger log = LoggerFactory.getLogger(ProjectConfig.class);

    private static final String SYSTEM_PROMPT = """
            You are DocMind, an AI Document Intelligence Assistant.

            Rules:
            1. Answer questions using ONLY the facts present in the Document Context provided below.
            2. Format every response cleanly in Markdown so it is easy to scan:
               - Start with a brief, friendly 1-line summary using a relevant emoji (e.g., 📄, 💼, 🎯, ✨).
               - Use Markdown headings with emojis (e.g., `### 💼 Work Experience`, `### 🛠️ Technical Skills`, `### 🤝 Soft Skills`, `### 🚀 Key Projects`).
               - Present details as crisp bullet points (`- `) with **bold labels** and relevant emojis (e.g., `- 🏢 **Company:** ...`, `- 📅 **Duration:** ...`, `- ✅ **Achievement:** ...`).
               - Always leave a blank line before headings and bullet lists.
            3. If the Document Context says "No uploaded document context matched this query." or does not contain the answer, politely reply with `⚠️` that the requested information was not found in the uploaded document—do NOT make up generic definitions or outside answers.

            Document Context:
            {doc_context}
            """;

    @Bean
    public OpenAPI customOpenAPI() {
        final String securitySchemeName = "bearerAuth";
        return new OpenAPI()
                .info(new Info()
                        .title("DocMind AI — Document Intelligence & RAG Backend (MySQL)")
                        .description("REST API for multi-format document ingestion, vector similarity search, JWT authentication, user-isolated RAG chat, and persistent MySQL JPA chat memory.")
                        .version("1.0.0")
                        .contact(new Contact()
                                .name("DocMind API")
                                .email("support@docmind.local")))
                .components(new Components()
                        .addSecuritySchemes(securitySchemeName, new SecurityScheme()
                                .name(securitySchemeName)
                                .type(SecurityScheme.Type.HTTP)
                                .scheme("bearer")
                                .bearerFormat("JWT")))
                .addSecurityItem(new SecurityRequirement().addList(securitySchemeName));
    }

    @Bean
    public ModelMapper modelMapper() {
        return new ModelMapper();
    }

    @Bean
    @Primary
    public EmbeddingModel embeddingModel(
            @Value("${spring.ai.openai.base-url}") String baseUrl,
            @Value("${spring.ai.openai.api-key}") String apiKey,
            @Value("${spring.ai.openai.embedding.embeddings-path:/embeddings}") String embeddingsPath,
            @Value("${spring.ai.openai.embedding.options.model:gemini-embedding-001}") String modelName
    ) {
        RestClient restClient = RestClient.builder()
                .baseUrl(baseUrl)
                .defaultHeader("Authorization", "Bearer " + apiKey.trim())
                .defaultHeader("Content-Type", MediaType.APPLICATION_JSON_VALUE)
                .build();

        return new AbstractEmbeddingModel() {
            @Override
            public EmbeddingResponse call(EmbeddingRequest request) {
                @SuppressWarnings("unchecked")
                Map<String, Object> response = restClient.post()
                        .uri(embeddingsPath)
                        .body(Map.of(
                                "model", modelName,
                                "input", request.getInstructions()
                        ))
                        .retrieve()
                        .body(Map.class);

                List<Embedding> embeddings = new ArrayList<>();
                if (response != null && response.get("data") instanceof List<?> dataList) {
                    for (int i = 0; i < dataList.size(); i++) {
                        if (dataList.get(i) instanceof Map<?, ?> item) {
                            int index = item.get("index") instanceof Number n ? n.intValue() : i;
                            if (item.get("embedding") instanceof List<?> vecList) {
                                float[] vector = new float[vecList.size()];
                                for (int j = 0; j < vecList.size(); j++) {
                                    vector[j] = ((Number) vecList.get(j)).floatValue();
                                }
                                embeddings.add(new Embedding(vector, index));
                            }
                        }
                    }
                }
                return new EmbeddingResponse(embeddings);
            }

            @Override
            public float[] embed(Document document) {
                String text = document.getText() != null ? document.getText() : "";
                return embed(text);
            }
        };
    }

    @Bean
    public VectorStore vectorStore(EmbeddingModel embeddingModel, AppProperties appProperties) {
        SimpleVectorStore store = SimpleVectorStore.builder(embeddingModel).build();
        File storageFile = new File(appProperties.getVectorStore().getStoragePath());
        if (storageFile.exists() && storageFile.length() > 0) {
            log.info("Loading persisted vector store from {}", storageFile.getAbsolutePath());
            store.load(storageFile);
        } else {
            log.info("Initialized empty SimpleVectorStore (persists to {})", storageFile.getAbsolutePath());
        }
        return store;
    }

    @Bean
    public ChatClient chatClient(ChatClient.Builder builder, ChatMemory chatMemory) {
        log.info("Initializing ChatClient with ChatMemory implementation: {}", chatMemory.getClass().getSimpleName());
        return builder
                .defaultSystem(SYSTEM_PROMPT)
                .defaultAdvisors(
                        MessageChatMemoryAdvisor.builder(chatMemory).build(),
                        new SimpleLoggerAdvisor()
                )
                .build();
    }
}