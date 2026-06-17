package com.securevault.repository;

import com.securevault.model.User;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Modifying;
import org.springframework.data.jpa.repository.Query;
import org.springframework.stereotype.Repository;

import java.time.LocalDateTime;
import java.util.Optional;
import java.util.UUID;

@Repository
public interface UserRepository extends JpaRepository<User, UUID> {

    Optional<User> findByUsername(String username);

    Optional<User> findByEmail(String email);

    boolean existsByUsername(String username);

    boolean existsByEmail(String email);

    @Modifying
    @Query("UPDATE User u SET u.lastLoginAt = :lastLoginAt WHERE u.id = :id")
    void updateLastLoginAt(UUID id, LocalDateTime lastLoginAt);

    @Modifying
    @Query("UPDATE User u SET u.storageUsedBytes = u.storageUsedBytes + :delta WHERE u.id = :id")
    void incrementStorageUsed(UUID id, long delta);

    @Modifying
    @Query("UPDATE User u SET u.storageUsedBytes = u.storageUsedBytes - :delta WHERE u.id = :id")
    void decrementStorageUsed(UUID id, long delta);
}
