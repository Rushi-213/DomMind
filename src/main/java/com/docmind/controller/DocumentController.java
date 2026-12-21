package com.docmind.controller;

import com.docmind.dto.ApiResponse;
import com.docmind.dto.DocumentMetadataDto;
import com.docmind.dto.DocumentResponseDto;
import com.docmind.entity.User;
import com.docmind.service.DocumentMetadataService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.time.LocalDateTime;
import java.util.List;
import java.util.UUID;

@RestController
@RequestMapping("/api/v1/documents")
@RequiredArgsConstructor
@Tag(
        name = "Document Management",
        description = "Endpoints for uploading, listing, and managing documents and their vector embeddings"
)
public class DocumentController {

    private static final Logger log = LoggerFactory.getLogger(DocumentController.class);

    private final DocumentMetadataService documentMetadataService;

    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(
            summary = "Upload and index a single document (PDF, DOCX, TXT, MD, CSV)",
            description = "Parses the document, splits it into token chunks, generates OpenAI embeddings, and stores them scoped to the authenticated user."
    )
    public ResponseEntity<ApiResponse<DocumentResponseDto>> uploadDocument(
            @RequestParam("file") MultipartFile file,
            Authentication authentication
    ) {
        User user = (User) authentication.getPrincipal();
        log.info("Uploading single document for user={}", user.getUsername());
        DocumentResponseDto responseDto = documentMetadataService.uploadAndProcess(file, user);

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.<DocumentResponseDto>builder()
                        .success(true)
                        .message("File uploaded and indexed successfully")
                        .data(responseDto)
                        .timestamp(LocalDateTime.now())
                        .build());
    }

    @PostMapping(value = "/upload-multiple", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(
            summary = "Upload and index multiple documents simultaneously",
            description = "Processes and indexes multiple files for the authenticated user."
    )
    public ResponseEntity<ApiResponse<List<DocumentResponseDto>>> uploadMultiple(
            @RequestParam("files") List<MultipartFile> files,
            Authentication authentication
    ) {
        User user = (User) authentication.getPrincipal();
        List<DocumentResponseDto> responseDtos = documentMetadataService.uploadMultipleDocuments(files, user);

        return ResponseEntity.status(HttpStatus.CREATED)
                .body(ApiResponse.<List<DocumentResponseDto>>builder()
                        .success(true)
                        .message("Documents uploaded and indexed successfully")
                        .data(responseDtos)
                        .timestamp(LocalDateTime.now())
                        .build());
    }

    @GetMapping("/user")
    @Operation(summary = "List all uploaded documents for the logged-in user")
    public ResponseEntity<ApiResponse<List<DocumentMetadataDto>>> getLoggedInUserDocuments(
            Authentication authentication
    ) {
        User user = (User) authentication.getPrincipal();
        List<DocumentMetadataDto> documents = documentMetadataService.getAllDocumentsByUser(user);

        return ResponseEntity.ok(ApiResponse.<List<DocumentMetadataDto>>builder()
                .success(true)
                .message("User documents retrieved successfully")
                .data(documents)
                .timestamp(LocalDateTime.now())
                .build());
    }

    @GetMapping
    @PreAuthorize("hasRole('ADMIN')")
    @Operation(summary = "[ADMIN] List all uploaded documents across all users")
    public ResponseEntity<ApiResponse<List<DocumentMetadataDto>>> getAllDocuments() {
        List<DocumentMetadataDto> documents = documentMetadataService.getAllDocuments();

        return ResponseEntity.ok(ApiResponse.<List<DocumentMetadataDto>>builder()
                .success(true)
                .message("All documents retrieved successfully")
                .data(documents)
                .timestamp(LocalDateTime.now())
                .build());
    }

    @GetMapping("/{id}")
    @Operation(summary = "Get a single document's metadata by ID (scoped to authenticated user)")
    public ResponseEntity<ApiResponse<DocumentMetadataDto>> getDocumentById(
            @PathVariable UUID id,
            Authentication authentication
    ) {
        User user = (User) authentication.getPrincipal();
        DocumentMetadataDto document = documentMetadataService.getDocumentById(id, user);

        return ResponseEntity.ok(ApiResponse.<DocumentMetadataDto>builder()
                .success(true)
                .message("Document retrieved successfully")
                .data(document)
                .timestamp(LocalDateTime.now())
                .build());
    }

    @DeleteMapping("/{id}")
    @Operation(summary = "Delete a document and all of its vector chunks")
    public ResponseEntity<ApiResponse<Void>> deleteDocument(
            @PathVariable UUID id,
            Authentication authentication
    ) {
        User user = (User) authentication.getPrincipal();
        documentMetadataService.deleteDocument(id, user);

        return ResponseEntity.ok(ApiResponse.<Void>builder()
                .success(true)
                .message("Document deleted successfully")
                .data(null)
                .timestamp(LocalDateTime.now())
                .build());
    }
}
