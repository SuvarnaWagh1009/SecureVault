package com.securevault.repository;

import com.securevault.model.FileMetadata;
import com.securevault.model.FileMetadata.FileStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

@Repository
public interface FileMetadataRepository extends JpaRepository<FileMetadata, UUID> {

    Page<FileMetadata> findByOwnerIdAndStatus(UUID ownerId, FileStatus status, Pageable pageable);

    Optional<FileMetadata> findByIdAndOwnerId(UUID id, UUID ownerId);

    boolean existsByS3Key(String s3Key);

    @Modifying
    @Query("UPDATE FileMetadata f SET f.status = :status WHERE f.id = :id")
    void updateStatus(UUID id, FileStatus status);

    @Modifying
    @Query("UPDATE FileMetadata f SET f.downloadCount = f.downloadCount + 1, " +
           "f.lastAccessedAt = CURRENT_TIMESTAMP WHERE f.id = :id")
    void incrementDownloadCount(UUID id);

    @Query("SELECT SUM(f.fileSizeBytes) FROM FileMetadata f WHERE f.owner.id = :ownerId AND f.status = 'ACTIVE'")
    Long sumFileSizeByOwnerId(UUID ownerId);
}
