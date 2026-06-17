package com.securevault.model;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * A time-limited, token-based share link for a specific file.
 *
 * <p>Anyone with the token can download the file via
 * {@code GET /api/share/download/{token}} — no JWT required.
 *
 * <p>Access is automatically blocked when:
 * <ul>
 *   <li>The link has expired ({@code expiresAt < now})</li>
 *   <li>The download limit has been reached</li>
 *   <li>The owner has revoked the link ({@code status = REVOKED})</li>
 * </ul>
 */
@Entity
@Table(name = "share_links", indexes = {
        @Index(name = "idx_share_token", columnList = "token", unique = true),
        @Index(name = "idx_share_file", columnList = "file_id"),
        @Index(name = "idx_share_expires", columnList = "expires_at")
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class ShareLink {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false)
    private UUID id;

    /**
     * Cryptographically random 32-byte URL-safe token (Base64).
     */
    @Column(name = "token", nullable = false, unique = true, length = 64)
    private String token;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "file_id", nullable = false)
    private FileMetadata file;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "created_by_id", nullable = false)
    private User createdBy;

    @Column(name = "expires_at", nullable = false)
    private LocalDateTime expiresAt;

    @Column(name = "max_downloads")
    private Integer maxDownloads;

    @Column(name = "download_count", nullable = false)
    @Builder.Default
    private int downloadCount = 0;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    @Builder.Default
    private ShareLinkStatus status = ShareLinkStatus.ACTIVE;

    @Column(name = "note", length = 255)
    private String note;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt;

    @PrePersist
    protected void onCreate() {
        createdAt = LocalDateTime.now();
    }

    public boolean isExpired() {
        return LocalDateTime.now().isAfter(expiresAt);
    }

    public boolean isDownloadLimitReached() {
        return maxDownloads != null && downloadCount >= maxDownloads;
    }

    public boolean isAccessible() {
        return status == ShareLinkStatus.ACTIVE
                && !isExpired()
                && !isDownloadLimitReached();
    }

    public enum ShareLinkStatus {
        ACTIVE, REVOKED, EXPIRED
    }
}
