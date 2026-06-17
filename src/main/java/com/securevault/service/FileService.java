package com.securevault.service;

import com.securevault.dto.response.FileResponse;
import com.securevault.dto.response.PresignedUrlResponse;
import com.securevault.exception.ResourceNotFoundException;
import com.securevault.exception.UnauthorizedAccessException;
import com.securevault.model.FileMetadata;
import com.securevault.model.FileMetadata.FileStatus;
import com.securevault.model.User;
import com.securevault.repository.FileMetadataRepository;
import com.securevault.repository.UserRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.web.multipart.MultipartFile;

import java.io.IOException;
import java.time.LocalDateTime;
import java.util.UUID;

/**
 * Core orchestrator for file operations in SecureVault.
 *
 * <h3>Upload Flow:</h3>
 * <pre>
 *   MultipartFile
 *       │
 *       ▼ (1) Read bytes
 *   plaintext bytes
 *       │
 *       ▼ (2) EncryptionService.encrypt()
 *   ciphertext bytes + IV
 *       │
 *       ▼ (3) S3Service.uploadObject()
 *   AWS S3 (encrypted)
 *       │
 *       ▼ (4) Save FileMetadata to DB
 *   FileMetadata (s3Key, IV, size, owner…)
 * </pre>
 *
 * <h3>Download Flow:</h3>
 * <pre>
 *   fileId + authenticated user
 *       │
 *       ▼ (1) Load FileMetadata from DB (access check)
 *       │
 *       ▼ (2) S3Service.downloadObject()
 *   ciphertext bytes
 *       │
 *       ▼ (3) EncryptionService.decrypt(ciphertext, iv)
 *   plaintext bytes → HTTP response
 * </pre>
 */
@Service
@RequiredArgsConstructor
@Slf4j
@Transactional
public class FileService {

    private final FileMetadataRepository fileMetadataRepository;
    private final UserRepository userRepository;
    private final EncryptionService encryptionService;
    private final S3Service s3Service;

    @Value("${aws.s3.presign.default-expiry-seconds:3600}")
    private long defaultPresignExpiry;

    @Value("${app.file.max-size-bytes:104857600}") // 100 MB default
    private long maxFileSizeBytes;

    // ── Upload ────────────────────────────────────────────────────────

    /**
     * Encrypts and uploads a file to S3, then stores its metadata.
     *
     * @param file  the uploaded file
     * @param owner the authenticated user performing the upload
     * @return metadata of the newly uploaded file
     */
    public FileMetadata uploadFile(MultipartFile file, User owner) {
        validateFileSize(file);

        byte[] plaintext = readFileBytes(file);

        // AES-256-GCM encryption
        EncryptionService.EncryptionResult encrypted = encryptionService.encrypt(plaintext);

        // Build a unique S3 key: {userId}/{uuid}/{filename}
        String s3Key = buildS3Key(owner.getId(), file.getOriginalFilename());

        // Upload ciphertext to S3
        s3Service.uploadObject(s3Key, encrypted.ciphertext(),
                file.getContentType() != null ? file.getContentType() : "application/octet-stream");

        // Persist metadata (IV required for later decryption)
        FileMetadata metadata = FileMetadata.builder()
                .originalFilename(sanitizeFilename(file.getOriginalFilename()))
                .s3Key(s3Key)
                .contentType(file.getContentType() != null ? file.getContentType() : "application/octet-stream")
                .fileSizeBytes(plaintext.length)
                .encryptionIv(encrypted.ivBase64())
                .owner(owner)
                .status(FileStatus.ACTIVE)
                .build();

        FileMetadata saved = fileMetadataRepository.save(metadata);

        // Update owner's storage quota
        userRepository.incrementStorageUsed(owner.getId(), plaintext.length);

        log.info("File uploaded: id={}, filename={}, owner={}, size={} bytes",
                saved.getId(), saved.getOriginalFilename(), owner.getUsername(), plaintext.length);

        return saved;
    }

    // ── Download ──────────────────────────────────────────────────────

    /**
     * Downloads and decrypts a file, enforcing ownership check.
     *
     * @param fileId the file UUID
     * @param owner  the authenticated user requesting the download
     * @return decrypted plaintext bytes
     */
    @Transactional
    public byte[] downloadFile(UUID fileId, User owner) {
        FileMetadata metadata = getActiveFileForOwner(fileId, owner.getId());

        byte[] ciphertext = s3Service.downloadObject(metadata.getS3Key());
        byte[] plaintext  = encryptionService.decrypt(ciphertext, metadata.getEncryptionIv());

        fileMetadataRepository.incrementDownloadCount(fileId);

        log.info("File downloaded: id={}, filename={}, owner={}",
                fileId, metadata.getOriginalFilename(), owner.getUsername());

        return plaintext;
    }

    /**
     * Downloads and decrypts a file via a validated share link (no JWT required).
     */
    @Transactional
    public byte[] downloadFileByShareToken(FileMetadata fileMetadata) {
        byte[] ciphertext = s3Service.downloadObject(fileMetadata.getS3Key());
        return encryptionService.decrypt(ciphertext, fileMetadata.getEncryptionIv());
    }

    // ── Presigned URL ─────────────────────────────────────────────────

    /**
     * Generates a time-limited S3 presigned URL for an encrypted object.
     *
     * <p>Note: Presigned URLs serve the raw encrypted bytes from S3.
     * They are useful for authorized parties who have a separate channel
     * to obtain the decryption key, or for audit/inspection purposes.
     *
     * @param fileId          the file UUID
     * @param owner           the authenticated user
     * @param expirySeconds   how long the URL should remain valid (max 7 days)
     * @return presigned URL details
     */
    public PresignedUrlResponse generatePresignedUrl(UUID fileId, User owner, long expirySeconds) {
        FileMetadata metadata = getActiveFileForOwner(fileId, owner.getId());

        long expiry = Math.min(expirySeconds, 604800); // cap at 7 days (AWS limit)
        java.net.URL url = s3Service.generatePresignedUrl(metadata.getS3Key(), expiry);

        return PresignedUrlResponse.builder()
                .fileId(metadata.getId())
                .filename(metadata.getOriginalFilename())
                .presignedUrl(url.toString())
                .expiresAt(LocalDateTime.now().plusSeconds(expiry))
                .expirationSeconds(expiry)
                .contentType(metadata.getContentType())
                .fileSizeBytes(metadata.getFileSizeBytes())
                .build();
    }

    // ── Listing & Management ──────────────────────────────────────────

    @Transactional(readOnly = true)
    public Page<FileMetadata> listFiles(User owner, Pageable pageable) {
        return fileMetadataRepository.findByOwnerIdAndStatus(owner.getId(), FileStatus.ACTIVE, pageable);
    }

    @Transactional(readOnly = true)
    public FileMetadata getFileInfo(UUID fileId, User owner) {
        return getActiveFileForOwner(fileId, owner.getId());
    }

    public void deleteFile(UUID fileId, User owner) {
        FileMetadata metadata = getActiveFileForOwner(fileId, owner.getId());

        // Soft-delete from DB
        fileMetadataRepository.updateStatus(fileId, FileStatus.DELETED);

        // Remove from S3
        s3Service.deleteObject(metadata.getS3Key());

        // Update storage quota
        userRepository.decrementStorageUsed(owner.getId(), metadata.getFileSizeBytes());

        log.info("File deleted: id={}, filename={}, owner={}",
                fileId, metadata.getOriginalFilename(), owner.getUsername());
    }

    // ── Helpers ───────────────────────────────────────────────────────

    public FileMetadata getActiveFileForOwner(UUID fileId, UUID ownerId) {
        FileMetadata metadata = fileMetadataRepository.findById(fileId)
                .orElseThrow(() -> new ResourceNotFoundException("File not found with id: " + fileId));

        if (!metadata.getOwner().getId().equals(ownerId)) {
            throw new UnauthorizedAccessException("You do not have permission to access this file.");
        }
        if (metadata.getStatus() != FileStatus.ACTIVE) {
            throw new ResourceNotFoundException("File not found with id: " + fileId);
        }
        return metadata;
    }

    /** Converts FileMetadata to the API response DTO. */
    public FileResponse toFileResponse(FileMetadata metadata) {
        return FileResponse.builder()
                .id(metadata.getId())
                .originalFilename(metadata.getOriginalFilename())
                .contentType(metadata.getContentType())
                .fileSizeBytes(metadata.getFileSizeBytes())
                .fileSizeFormatted(FileResponse.formatBytes(metadata.getFileSizeBytes()))
                .status(metadata.getStatus().name())
                .downloadCount(metadata.getDownloadCount())
                .uploadedAt(metadata.getUploadedAt())
                .lastAccessedAt(metadata.getLastAccessedAt())
                .build();
    }

    private String buildS3Key(UUID ownerId, String filename) {
        return String.format("%s/%s/%s", ownerId, UUID.randomUUID(), sanitizeFilename(filename));
    }

    private String sanitizeFilename(String filename) {
        if (filename == null || filename.isBlank()) return "unnamed";
        // Remove directory traversal characters
        return filename.replaceAll("[/\\\\:*?\"<>|]", "_").trim();
    }

    private byte[] readFileBytes(MultipartFile file) {
        try {
            return file.getBytes();
        } catch (IOException e) {
            throw new RuntimeException("Failed to read uploaded file: " + e.getMessage(), e);
        }
    }

    private void validateFileSize(MultipartFile file) {
        if (file.getSize() > maxFileSizeBytes) {
            throw new IllegalArgumentException(
                    String.format("File size %s exceeds limit of %s.",
                            FileResponse.formatBytes(file.getSize()),
                            FileResponse.formatBytes(maxFileSizeBytes)));
        }
    }
}
