package com.securevault.service;

import com.securevault.dto.request.CreateShareLinkRequest;
import com.securevault.dto.response.ShareLinkResponse;
import com.securevault.exception.ResourceNotFoundException;
import com.securevault.exception.UnauthorizedAccessException;
import com.securevault.model.FileMetadata;
import com.securevault.model.ShareLink;
import com.securevault.model.ShareLink.ShareLinkStatus;
import com.securevault.model.User;
import com.securevault.repository.ShareLinkRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.security.SecureRandom;
import java.time.LocalDateTime;
import java.util.Base64;
import java.util.UUID;

/**
 * Manages share links — time-limited, token-secured download URLs.
 *
 * <p>Tokens are generated using {@link SecureRandom} (CSPRNG),
 * Base64URL-encoded to produce a URL-safe 44-character string.
 *
 * <p>A scheduled task runs every hour to mark expired links automatically.
 */
@Service
@RequiredArgsConstructor
@Slf4j
@Transactional
public class ShareLinkService {

    private final ShareLinkRepository shareLinkRepository;
    private final FileService fileService;

    @Value("${app.share.base-url:http://localhost:8080}")
    private String baseUrl;

    private final SecureRandom secureRandom = new SecureRandom();

    // ── Create ────────────────────────────────────────────────────────

    /**
     * Creates a new share link for a file owned by the requesting user.
     *
     * @param fileId  the target file UUID
     * @param request link configuration (expiry, max downloads, optional note)
     * @param creator the authenticated user creating the link
     * @return share link response with the public-facing URL
     */
    public ShareLinkResponse createShareLink(UUID fileId, CreateShareLinkRequest request, User creator) {
        // Verify ownership
        FileMetadata file = fileService.getActiveFileForOwner(fileId, creator.getId());

        String token = generateSecureToken();

        ShareLink shareLink = ShareLink.builder()
                .token(token)
                .file(file)
                .createdBy(creator)
                .expiresAt(request.getExpiresAt())
                .maxDownloads(request.getMaxDownloads())
                .note(request.getNote())
                .build();

        ShareLink saved = shareLinkRepository.save(shareLink);

        log.info("Share link created: id={}, fileId={}, creator={}, expiry={}",
                saved.getId(), fileId, creator.getUsername(), request.getExpiresAt());

        return toShareLinkResponse(saved);
    }

    // ── Access via Token ──────────────────────────────────────────────

    /**
     * Validates a share token and returns the associated file for download.
     * Increments download counters on both the share link and the file.
     *
     * @param token the share link token from the URL
     * @return the {@link FileMetadata} of the linked file
     * @throws ResourceNotFoundException  if the token does not exist
     * @throws UnauthorizedAccessException if the link is expired, revoked, or limit reached
     */
    public FileMetadata validateAndGetFile(String token) {
        ShareLink shareLink = shareLinkRepository.findByToken(token)
                .orElseThrow(() -> new ResourceNotFoundException("Share link not found or invalid."));

        if (!shareLink.isAccessible()) {
            String reason = shareLink.isExpired()             ? "expired"
                          : shareLink.isDownloadLimitReached() ? "download limit reached"
                          : "revoked";
            throw new UnauthorizedAccessException("This share link is no longer accessible: " + reason + ".");
        }

        // Increment download counters
        shareLinkRepository.incrementDownloadCount(token);
        fileService.getActiveFileForOwner(shareLink.getFile().getId(),
                shareLink.getFile().getOwner().getId());  // still validates file is active

        return shareLink.getFile();
    }

    // ── Revoke ────────────────────────────────────────────────────────

    public void revokeShareLink(UUID linkId, User requester) {
        int updated = shareLinkRepository.revokeLink(linkId, requester.getId());
        if (updated == 0) {
            throw new ResourceNotFoundException(
                    "Share link not found, already revoked, or you don't own it.");
        }
        log.info("Share link revoked: id={}, by={}", linkId, requester.getUsername());
    }

    // ── List ──────────────────────────────────────────────────────────

    @Transactional(readOnly = true)
    public Page<ShareLinkResponse> listActiveLinks(User user, Pageable pageable) {
        return shareLinkRepository
                .findByCreatedByIdAndStatus(user.getId(), ShareLinkStatus.ACTIVE, pageable)
                .map(this::toShareLinkResponse);
    }

    // ── Scheduled Cleanup ─────────────────────────────────────────────

    /**
     * Runs every hour to mark expired share links as EXPIRED in the DB.
     */
    @Scheduled(fixedRateString = "PT1H")
    public void expireStaleLinks() {
        int count = shareLinkRepository.markExpiredLinks(LocalDateTime.now());
        if (count > 0) {
            log.info("Expired {} stale share links.", count);
        }
    }

    // ── Mappers ───────────────────────────────────────────────────────

    public ShareLinkResponse toShareLinkResponse(ShareLink link) {
        Integer remaining = link.getMaxDownloads() == null
                ? null
                : Math.max(0, link.getMaxDownloads() - link.getDownloadCount());

        return ShareLinkResponse.builder()
                .id(link.getId())
                .token(link.getToken())
                .shareUrl(baseUrl + "/api/share/download/" + link.getToken())
                .filename(link.getFile().getOriginalFilename())
                .expiresAt(link.getExpiresAt())
                .maxDownloads(link.getMaxDownloads())
                .downloadCount(link.getDownloadCount())
                .status(link.getStatus().name())
                .note(link.getNote())
                .createdAt(link.getCreatedAt())
                .remainingDownloads(remaining)
                .build();
    }

    // ── Token Generation ──────────────────────────────────────────────

    /**
     * Generates a cryptographically random, URL-safe Base64 token.
     * 32 random bytes → 44 Base64 characters, ~256 bits of entropy.
     */
    private String generateSecureToken() {
        byte[] randomBytes = new byte[32];
        secureRandom.nextBytes(randomBytes);
        return Base64.getUrlEncoder().withoutPadding().encodeToString(randomBytes);
    }
}
