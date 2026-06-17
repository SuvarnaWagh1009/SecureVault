package com.securevault.controller;

import com.securevault.dto.request.CreateShareLinkRequest;
import com.securevault.dto.response.ApiResponse;
import com.securevault.dto.response.ShareLinkResponse;
import com.securevault.model.FileMetadata;
import com.securevault.model.User;
import com.securevault.service.FileService;
import com.securevault.service.ShareLinkService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.*;

import java.util.UUID;

/**
 * Share link management and public download endpoint.
 *
 * <ul>
 *   <li>{@code POST   /api/share/files/{fileId}/links}  — create a share link (JWT required)</li>
 *   <li>{@code GET    /api/share/links}                 — list your active links (JWT required)</li>
 *   <li>{@code DELETE /api/share/links/{linkId}}        — revoke a link (JWT required)</li>
 *   <li>{@code GET    /api/share/download/{token}}      — download via share token (PUBLIC)</li>
 * </ul>
 */
@RestController
@RequestMapping("/api/share")
@RequiredArgsConstructor
@Tag(name = "File Sharing", description = "Create and manage shareable download links")
public class ShareController {

    private final ShareLinkService shareLinkService;
    private final FileService fileService;

    // ── Create Share Link ─────────────────────────────────────────────

    @PostMapping("/files/{fileId}/links")
    @SecurityRequirement(name = "BearerAuth")
    @Operation(
        summary = "Create a share link",
        description = "Generates a cryptographically random token and returns a public download URL. " +
                      "Configure expiry date, optional download limit, and an optional note."
    )
    public ResponseEntity<ApiResponse<ShareLinkResponse>> createShareLink(
            @PathVariable UUID fileId,
            @Valid @RequestBody CreateShareLinkRequest request,
            @AuthenticationPrincipal User currentUser) {

        ShareLinkResponse response = shareLinkService.createShareLink(fileId, request, currentUser);
        return ResponseEntity
                .status(HttpStatus.CREATED)
                .body(ApiResponse.ok("Share link created successfully.", response));
    }

    // ── List Share Links ──────────────────────────────────────────────

    @GetMapping("/links")
    @SecurityRequirement(name = "BearerAuth")
    @Operation(summary = "List your active share links")
    public ResponseEntity<ApiResponse<Page<ShareLinkResponse>>> listLinks(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size,
            @AuthenticationPrincipal User currentUser) {

        PageRequest pageable = PageRequest.of(page, size, Sort.by("createdAt").descending());
        Page<ShareLinkResponse> links = shareLinkService.listActiveLinks(currentUser, pageable);
        return ResponseEntity.ok(ApiResponse.ok(links));
    }

    // ── Revoke Share Link ─────────────────────────────────────────────

    @DeleteMapping("/links/{linkId}")
    @SecurityRequirement(name = "BearerAuth")
    @Operation(summary = "Revoke a share link", description = "Immediately invalidates the token.")
    public ResponseEntity<ApiResponse<Void>> revokeLink(
            @PathVariable UUID linkId,
            @AuthenticationPrincipal User currentUser) {

        shareLinkService.revokeShareLink(linkId, currentUser);
        return ResponseEntity.ok(ApiResponse.ok("Share link revoked.", null));
    }

    // ── Public Download via Token ─────────────────────────────────────

    @GetMapping("/download/{token}")
    @Operation(
        summary = "Download file via share token (PUBLIC)",
        description = "No authentication required. The token encodes access rights. " +
                      "Access is automatically blocked when the link expires or the download limit is reached."
    )
    public ResponseEntity<byte[]> downloadByToken(
            @Parameter(description = "The share token from the share URL")
            @PathVariable String token) {

        FileMetadata file = shareLinkService.validateAndGetFile(token);
        byte[] plaintext  = fileService.downloadFileByShareToken(file);

        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION,
                        "attachment; filename=\"" + file.getOriginalFilename() + "\"")
                .contentType(MediaType.parseMediaType(file.getContentType()))
                .contentLength(plaintext.length)
                .body(plaintext);
    }
}
