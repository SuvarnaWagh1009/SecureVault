package com.securevault.controller;

import com.securevault.dto.response.ApiResponse;
import com.securevault.dto.response.FileResponse;
import com.securevault.dto.response.PresignedUrlResponse;
import com.securevault.model.FileMetadata;
import com.securevault.model.User;
import com.securevault.service.FileService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.UUID;

/**
 * File management endpoints — all require a valid JWT Bearer token.
 *
 * <ul>
 *   <li>{@code POST   /api/files/upload}             — upload & encrypt a file</li>
 *   <li>{@code GET    /api/files}                    — list your files (paginated)</li>
 *   <li>{@code GET    /api/files/{id}}               — get file metadata</li>
 *   <li>{@code GET    /api/files/{id}/download}      — download & decrypt a file</li>
 *   <li>{@code GET    /api/files/{id}/presigned-url} — generate a presigned S3 URL</li>
 *   <li>{@code DELETE /api/files/{id}}               — delete a file</li>
 * </ul>
 */
@RestController
@RequestMapping("/api/files")
@RequiredArgsConstructor
@SecurityRequirement(name = "BearerAuth")
@Tag(name = "File Management", description = "Upload, download, and manage encrypted files")
public class FileController {

    private final FileService fileService;

    // ── Upload ────────────────────────────────────────────────────────

    @PostMapping(value = "/upload", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    @Operation(
        summary = "Upload and encrypt a file",
        description = "Encrypts the file with AES-256-GCM and stores it in AWS S3. " +
                      "The encryption IV is stored in the database for later decryption."
    )
    public ResponseEntity<ApiResponse<FileResponse>> uploadFile(
            @RequestParam("file") MultipartFile file,
            @AuthenticationPrincipal User currentUser) {

        FileMetadata metadata = fileService.uploadFile(file, currentUser);
        return ResponseEntity.ok(
                ApiResponse.ok("File encrypted and uploaded successfully.", fileService.toFileResponse(metadata)));
    }

    // ── List ──────────────────────────────────────────────────────────

    @GetMapping
    @Operation(summary = "List your files", description = "Returns a paginated list of your uploaded files.")
    public ResponseEntity<ApiResponse<Page<FileResponse>>> listFiles(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @AuthenticationPrincipal User currentUser) {

        PageRequest pageable = PageRequest.of(page, size, Sort.by("uploadedAt").descending());
        Page<FileResponse> files = fileService.listFiles(currentUser, pageable)
                .map(fileService::toFileResponse);

        return ResponseEntity.ok(ApiResponse.ok(files));
    }

    // ── File Info ─────────────────────────────────────────────────────

    @GetMapping("/{id}")
    @Operation(summary = "Get file metadata", description = "Returns metadata for a specific file.")
    public ResponseEntity<ApiResponse<FileResponse>> getFileInfo(
            @PathVariable UUID id,
            @AuthenticationPrincipal User currentUser) {

        FileMetadata metadata = fileService.getFileInfo(id, currentUser);
        return ResponseEntity.ok(ApiResponse.ok(fileService.toFileResponse(metadata)));
    }

    // ── Download ──────────────────────────────────────────────────────

    @GetMapping("/{id}/download")
    @Operation(
        summary = "Download and decrypt a file",
        description = "Fetches the encrypted file from S3, decrypts it with AES-256-GCM, " +
                      "and streams the plaintext to the client."
    )
    public ResponseEntity<byte[]> downloadFile(
            @PathVariable UUID id,
            @AuthenticationPrincipal User currentUser) {

        FileMetadata metadata = fileService.getFileInfo(id, currentUser);
        byte[] decryptedBytes = fileService.downloadFile(id, currentUser);

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"" + metadata.getOriginalFilename() + "\"")
                .contentType(MediaType.parseMediaType(metadata.getContentType()))
                .contentLength(decryptedBytes.length)
                .body(decryptedBytes);
    }

    // ── Presigned URL ─────────────────────────────────────────────────

    @GetMapping("/{id}/presigned-url")
    @Operation(
        summary = "Generate a presigned S3 URL",
        description = "Generates a time-limited presigned URL that grants direct read access " +
                      "to the encrypted S3 object without exposing the bucket path or requiring AWS credentials."
    )
    public ResponseEntity<ApiResponse<PresignedUrlResponse>> generatePresignedUrl(
            @PathVariable UUID id,
            @Parameter(description = "URL validity in seconds (default 3600, max 604800 = 7 days)")
            @RequestParam(defaultValue = "3600") long expirySeconds,
            @AuthenticationPrincipal User currentUser) {

        PresignedUrlResponse response = fileService.generatePresignedUrl(id, currentUser, expirySeconds);
        return ResponseEntity.ok(
                ApiResponse.ok("Presigned URL generated. It expires in " + expirySeconds + " seconds.", response));
    }

    // ── Delete ────────────────────────────────────────────────────────

    @DeleteMapping("/{id}")
    @Operation(
        summary = "Delete a file",
        description = "Soft-deletes the file record and permanently removes it from S3."
    )
    public ResponseEntity<ApiResponse<Void>> deleteFile(
            @PathVariable UUID id,
            @AuthenticationPrincipal User currentUser) {

        fileService.deleteFile(id, currentUser);
        return ResponseEntity.ok(ApiResponse.ok("File deleted successfully.", null));
    }
}
