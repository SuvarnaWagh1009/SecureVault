package com.securevault.model;

import jakarta.persistence.*;
import lombok.*;

import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Stores metadata for every file uploaded to SecureVault.
 *
 * <p>The actual file bytes live in AWS S3 (encrypted with AES-256-GCM).
 * This entity tracks:
 * <ul>
 *   <li>The S3 object key (path within the bucket)</li>
 *   <li>The per-file AES initialization vector (IV / nonce) in Base64</li>
 *   <li>Original file name, MIME type, size</li>
 *   <li>Owner reference and upload timestamp</li>
 *   <li>Download count for audit purposes</li>
 * </ul>
 */
@Entity
@Table(name = "file_metadata", indexes = {
        @Index(name = "idx_file_owner", columnList = "owner_id"),
        @Index(name = "idx_file_s3_key", columnList = "s3_key", unique = true)
})
@Getter
@Setter
@NoArgsConstructor
@AllArgsConstructor
@Builder
public class FileMetadata {

    @Id
    @GeneratedValue(strategy = GenerationType.UUID)
    @Column(name = "id", updatable = false, nullable = false)
    private UUID id;

    @Column(name = "original_filename", nullable = false, length = 255)
    private String originalFilename;

    @Column(name = "s3_key", nullable = false, unique = true, length = 512)
    private String s3Key;

    @Column(name = "content_type", nullable = false, length = 100)
    private String contentType;

    @Column(name = "file_size_bytes", nullable = false)
    private long fileSizeBytes;

    /**
     * Base64-encoded 12-byte nonce used for AES-256-GCM encryption.
     * Stored alongside the file so decryption can reproduce the exact ciphertext.
     */
    @Column(name = "encryption_iv", nullable = false, length = 64)
    private String encryptionIv;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false)
    @Builder.Default
    private FileStatus status = FileStatus.ACTIVE;

    @Column(name = "download_count", nullable = false)
    @Builder.Default
    private long downloadCount = 0L;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "owner_id", nullable = false)
    private User owner;

    @Column(name = "uploaded_at", nullable = false, updatable = false)
    private LocalDateTime uploadedAt;

    @Column(name = "last_accessed_at")
    private LocalDateTime lastAccessedAt;

    @PrePersist
    protected void onCreate() {
        uploadedAt = LocalDateTime.now();
    }

    public enum FileStatus {
        ACTIVE, DELETED, QUARANTINED
    }
}
