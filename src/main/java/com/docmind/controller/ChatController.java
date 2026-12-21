package com.docmind.controller;

import com.docmind.dto.*;
import com.docmind.entity.User;
import com.docmind.service.RagService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import reactor.core.publisher.Flux;

import java.time.LocalDateTime;

@RestController
@RequestMapping("/api/v1/chat")
@RequiredArgsConstructor
@Tag(name = "Chat & RAG Search", description = "All RAG Q&A, real-time streaming chat, and vector similarity search APIs")
public class ChatController {

    private final RagService ragService;

    @PostMapping("/query")
    @Operation(summary = "Ask a question against all user documents or a specific document (with citations)")
    public ResponseEntity<ApiResponse<ChatResponseDto>> askQuestion(
            @Valid @RequestBody ChatRequestDto requestDto,
            Authentication authentication
    ) {
        User user = (User) authentication.getPrincipal();
        ChatResponseDto response = ragService.askQuestion(requestDto, user);

        return ResponseEntity.ok(ApiResponse.<ChatResponseDto>builder()
                .success(true)
                .message("Answer generated successfully")
                .data(response)
                .timestamp(LocalDateTime.now())
                .build());
    }

    @PostMapping(value = "/stream", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
    @Operation(summary = "Stream AI response in real time via Server-Sent Events (SSE)")
    public Flux<String> streamQuestion(
            @Valid @RequestBody ChatRequestDto requestDto,
            Authentication authentication
    ) {
        User user = (User) authentication.getPrincipal();
        return ragService.streamQuestionAnswer(requestDto, user);
    }

    @PostMapping("/search/similarity")
    @Operation(summary = "Perform semantic similarity search across stored user document chunks")
    public ResponseEntity<ApiResponse<SearchResultDto>> searchSimilarity(
            @Valid @RequestBody SearchRequestDto requestDto,
            Authentication authentication
    ) {
        User user = (User) authentication.getPrincipal();
        SearchResultDto result = ragService.searchSimilarChunks(requestDto, user);

        return ResponseEntity.ok(ApiResponse.<SearchResultDto>builder()
                .success(true)
                .message("Similarity search completed")
                .data(result)
                .timestamp(LocalDateTime.now())
                .build());
    }
}
