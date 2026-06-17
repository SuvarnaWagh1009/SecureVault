package com.securevault.repository;

import com.securevault.model.ShareLink;
import com.securevault.model.ShareLink.ShareLinkStatus;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface ShareLinkRepository extends JpaRepository<ShareLink, UUID> {

    Optional<ShareLink> findByToken(String token);

    Page<ShareLink> findByCreatedByIdAndStatus(UUID userId, ShareLinkStatus status, Pageable pageable);

    List<ShareLink> findByFileIdAndStatus(UUID fileId, ShareLinkStatus status);

    @Modifying
    @Query("UPDATE ShareLink s SET s.status = 'REVOKED' WHERE s.id = :id AND s.createdBy.id = :userId")
    int revokeLink(UUID id, UUID userId);

    @Modifying
    @Query("UPDATE ShareLink s SET s.downloadCount = s.downloadCount + 1 WHERE s.token = :token")
    void incrementDownloadCount(String token);

    @Modifying
    @Query("UPDATE ShareLink s SET s.status = 'EXPIRED' WHERE s.expiresAt < :now AND s.status = 'ACTIVE'")
    int markExpiredLinks(LocalDateTime now);
}
