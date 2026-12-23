package com.docmind.service;

import com.docmind.config.AppProperties;
import com.docmind.dto.*;
import com.docmind.entity.Conversation;
import com.docmind.entity.User;
import com.docmind.repository.ConversationRepository;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.ai.chat.client.ChatClient;
import org.springframework.ai.chat.memory.ChatMemory;
import org.springframework.ai.document.Document;
import org.springframework.ai.vectorstore.SearchRequest;
import org.springframework.ai.vectorstore.VectorStore;
import org.springframework.stereotype.Service;
import reactor.core.publisher.Flux;

import java.time.LocalDateTime;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class RagService {

    private static final Logger log = LoggerFactory.getLogger(RagService.class);

    private static final String SYSTEM_PROMPT = """
            You are DocMind, a helpful, friendly, and conversational AI assistant.
            Answer the user's question in natural, easy-to-read, human-like language—just like a knowledgeable teammate explaining something over chat.

            Guidelines:
            1. Rely primarily on the provided document context below.
            2. You may add natural transitions, brief explanations, and polite phrasing so your answer flows smoothly rather than sounding like a robotic copy-paste.
            3. If the exact answer isn't explicitly mentioned in the context, do NOT just say "I don't know" or "Not found." Instead:
               - Briefly let the user know the exact detail isn't listed.
               - Share the closest related information available in the document so the user still gets value.
            4. Keep formatting clean using short paragraphs or bullet points when helpful.
            5. Avoid inventing facts (like fake numbers, dates, emails, or names) that aren't in the document.

            Document Context:
            {doc_context}
            """;

    private final VectorStore vectorStore;
    private final AppProperties appProperties;
    private final ChatClient chatClient;
    private final ConversationRepository conversationRepository;

    public ChatResponseDto askQuestion(ChatRequestDto request, User user) {
        long startTime = System.currentTimeMillis();

        String conversationId = (request.getConversationId() != null && !request.getConversationId().isBlank())
                ? request.getConversationId()
                : UUID.randomUUID().toString();

        ensureConversationExists(conversationId, user, request.getQuestion());

        log.info("Processing question for user={} conversationId={} documentId={}",
                user.getUsername(), conversationId, request.getDocumentId());

        List<Document> similarDocs = retrieveRelevantDocuments(
                request.getQuestion(),
                request.getDocumentId(),
                request.getTopK(),
                request.getMinSimilarity(),
                user
        );

        List<CitationDto> citations = similarDocs.stream()
                .map(this::mapToCitation)
                .toList();

        String contextText = buildContextString(similarDocs);

        String answer = chatClient.prompt()
                .system(s -> s.text(SYSTEM_PROMPT).param("doc_context", contextText))
                .user(request.getQuestion())
                .advisors(a -> a.param(ChatMemory.CONVERSATION_ID, conversationId))
                .call()
                .content();

        long responseTimeMs = System.currentTimeMillis() - startTime;
        log.info("Generated answer in {} ms using {} citations", responseTimeMs, citations.size());

        return ChatResponseDto.builder()
                .answer(answer)
                .conversationId(conversationId)
                .citations(citations)
                .responseTimeMs(responseTimeMs)
                .build();
    }

    public Flux<String> streamQuestionAnswer(ChatRequestDto request, User user) {
        String conversationId = (request.getConversationId() != null && !request.getConversationId().isBlank())
                ? request.getConversationId()
                : UUID.randomUUID().toString();

        ensureConversationExists(conversationId, user, request.getQuestion());

        List<Document> similarDocs = retrieveRelevantDocuments(
                request.getQuestion(),
                request.getDocumentId(),
                request.getTopK(),
                request.getMinSimilarity(),
                user
        );

        String contextText = buildContextString(similarDocs);

        return chatClient.prompt()
                .system(s -> s.text(SYSTEM_PROMPT).param("doc_context", contextText))
                .user(request.getQuestion())
                .advisors(a -> a.param(ChatMemory.CONVERSATION_ID, conversationId))
                .stream()
                .content()
                .concatWith(Flux.just("[DONE]"));
    }

    public SearchResultDto searchSimilarChunks(SearchRequestDto request, User user) {
        List<Document> matchedDocs = retrieveRelevantDocuments(
                request.getQuery(),
                request.getDocumentId(),
                request.getTopK(),
                request.getSimilarityThreshold(),
                user
        );

        List<CitationDto> citations = matchedDocs.stream()
                .map(this::mapToCitation)
                .toList();

        return SearchResultDto.builder()
                .query(request.getQuery())
                .totalMatches(citations.size())
                .matches(citations)
                .build();
    }

    private void ensureConversationExists(String conversationId, User user, String question) {
        conversationRepository.findByIdAndUser(conversationId, user)
                .orElseGet(() -> {
                    String title = question.length() > 50
                            ? question.substring(0, 47) + "..."
                            : question;
                    return conversationRepository.save(Conversation.builder()
                            .id(conversationId)
                            .user(user)
                            .title(title)
                            .createdAt(LocalDateTime.now())
                            .updatedAt(LocalDateTime.now())
                            .build());
                });
    }

    private List<Document> retrieveRelevantDocuments(
            String query,
            UUID documentId,
            Integer topK,
            Double similarityThreshold,
            User user
    ) {
        int effectiveTopK = (topK != null && topK > 0)
                ? topK
                : appProperties.getRag().getTopK();

        String userIdStr = String.valueOf(user.getId());

        try {
            SearchRequest searchRequest = SearchRequest.builder()
                    .query(query)
                    .topK(Math.max(effectiveTopK * 10, 100))
                    .similarityThreshold(0.0)
                    .build();

            List<Document> candidates = vectorStore.similaritySearch(searchRequest);
            if (candidates == null || candidates.isEmpty()) {
                log.warn("VectorStore returned 0 total candidates for query='{}'", query);
                return Collections.emptyList();
            }

            List<Document> filtered = candidates.stream()
                    .filter(doc -> {
                        Map<String, Object> meta = doc.getMetadata();
                        String docUserId = meta.get("user_id") != null ? meta.get("user_id").toString() : "";
                        if (!userIdStr.equals(docUserId)) {
                            return false;
                        }
                        if (documentId != null) {
                            String docId = meta.get("document_id") != null ? meta.get("document_id").toString() : "";
                            return documentId.toString().equals(docId);
                        }
                        return true;
                    })
                    .limit(effectiveTopK)
                    .toList();

            log.info("Retrieved {} relevant chunks for query='{}' user_id={} documentId={}",
                    filtered.size(), query, userIdStr, documentId);
            return filtered;
        } catch (Exception ex) {
            log.error("Vector similarity search failed: {}", ex.getMessage(), ex);
            return Collections.emptyList();
        }
    }

    private String buildContextString(List<Document> similarDocs) {
        if (similarDocs == null || similarDocs.isEmpty()) {
            return "No uploaded document context matched this query.";
        }

        return similarDocs.stream()
                .map(doc -> {
                    Map<String, Object> meta = doc.getMetadata();
                    String fileName = meta.get("file_name") != null ? meta.get("file_name").toString() : "Unknown";
                    Object page = meta.get("page_number") != null ? meta.get("page_number") : meta.get("pageNumber");
                    String pageInfo = page != null ? " (Page " + page + ")" : "";
                    String text = doc.getText() != null ? doc.getText() : "";
                    return String.format("Source: %s%s\n%s", fileName, pageInfo, text);
                })
                .collect(Collectors.joining("\n\n---\n\n"));
    }

    private CitationDto mapToCitation(Document doc) {
        Map<String, Object> meta = doc.getMetadata();

        UUID docId = null;
        if (meta.get("document_id") != null) {
            try {
                docId = UUID.fromString(meta.get("document_id").toString());
            } catch (Exception ignored) {
            }
        }

        String fileName = meta.get("file_name") != null ? meta.get("file_name").toString() : "Unknown";

        Integer chunkIndex = null;
        if (meta.get("chunk_index") instanceof Number n) {
            chunkIndex = n.intValue();
        }

        Integer pageNumber = null;
        Object rawPage = meta.get("page_number") != null ? meta.get("page_number") : meta.get("pageNumber");
        if (rawPage instanceof Number n) {
            pageNumber = n.intValue();
        }

        Double score = null;
        if (meta.get("distance") instanceof Number n) {
            score = Math.max(0.0, Math.min(1.0, 1.0 - n.doubleValue()));
        } else if (doc.getScore() != null) {
            score = doc.getScore();
        }

        return CitationDto.builder()
                .documentId(docId)
                .fileName(fileName)
                .chunkIndex(chunkIndex)
                .pageNumber(pageNumber)
                .snippet(doc.getText())
                .similarityScore(score)
                .metadata(meta)
                .build();
    }
}
