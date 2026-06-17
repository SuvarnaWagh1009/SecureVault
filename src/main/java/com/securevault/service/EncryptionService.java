package com.securevault.service;

import com.securevault.exception.FileEncryptionException;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

import javax.crypto.Cipher;
import javax.crypto.SecretKey;
import javax.crypto.spec.GCMParameterSpec;
import javax.crypto.spec.SecretKeySpec;
import java.security.SecureRandom;
import java.util.Base64;

/**
 * AES-256-GCM symmetric encryption service.
 *
 * <h3>Why AES-256-GCM?</h3>
 * <ul>
 *   <li><b>Confidentiality:</b> 256-bit key — effectively unbreakable by brute force</li>
 *   <li><b>Integrity:</b> GCM provides built-in authentication tag — detects tampering</li>
 *   <li><b>Performance:</b> Hardware-accelerated on modern CPUs (AES-NI instructions)</li>
 *   <li><b>Standard:</b> NIST-approved, used in TLS 1.3</li>
 * </ul>
 *
 * <h3>Encryption Flow:</h3>
 * <pre>
 *   Plaintext bytes
 *        │
 *        ▼
 *   Generate random 12-byte IV (nonce)
 *        │
 *        ▼
 *   AES-256-GCM encrypt (key + IV)
 *        │
 *        ├─► Ciphertext bytes  ──► stored in S3
 *        └─► IV (Base64)       ──► stored in DB (FileMetadata.encryptionIv)
 * </pre>
 *
 * <h3>Decryption Flow:</h3>
 * <pre>
 *   Ciphertext bytes from S3  +  IV from DB
 *        │
 *        ▼
 *   AES-256-GCM decrypt (same key + IV)
 *        │
 *        ▼
 *   Plaintext bytes → streamed to client
 * </pre>
 */
@Service
@Slf4j
public class EncryptionService {

    private static final String ALGORITHM = "AES/GCM/NoPadding";
    private static final int GCM_IV_LENGTH_BYTES = 12;   // 96-bit IV — GCM standard
    private static final int GCM_TAG_LENGTH_BITS  = 128;  // 128-bit auth tag — NIST recommended

    private final SecretKey masterKey;
    private final SecureRandom secureRandom = new SecureRandom();

    public EncryptionService(@Value("${app.encryption.master-key}") String base64MasterKey) {
        byte[] keyBytes = Base64.getDecoder().decode(base64MasterKey);
        if (keyBytes.length != 32) {
            throw new IllegalStateException(
                    "AES master key must be exactly 256 bits (32 bytes). " +
                    "Current length: " + keyBytes.length * 8 + " bits.");
        }
        this.masterKey = new SecretKeySpec(keyBytes, "AES");
        log.info("EncryptionService initialized — AES-256-GCM ready.");
    }

    /**
     * Encrypts the given plaintext bytes using AES-256-GCM.
     *
     * @param plaintext raw file bytes
     * @return {@link EncryptionResult} containing ciphertext and Base64-encoded IV
     */
    public EncryptionResult encrypt(byte[] plaintext) {
        try {
            byte[] iv = generateIv();
            Cipher cipher = Cipher.getInstance(ALGORITHM);
            cipher.init(Cipher.ENCRYPT_MODE, masterKey, new GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv));

            byte[] ciphertext = cipher.doFinal(plaintext);
            String ivBase64 = Base64.getEncoder().encodeToString(iv);

            log.debug("Encrypted {} bytes → {} bytes (GCM overhead: {} bytes)",
                    plaintext.length, ciphertext.length, ciphertext.length - plaintext.length);

            return new EncryptionResult(ciphertext, ivBase64);

        } catch (Exception e) {
            throw new FileEncryptionException("Failed to encrypt file: " + e.getMessage(), e);
        }
    }

    /**
     * Decrypts ciphertext using the provided IV.
     *
     * @param ciphertext  encrypted bytes from S3
     * @param ivBase64    Base64-encoded IV from DB
     * @return original plaintext bytes
     */
    public byte[] decrypt(byte[] ciphertext, String ivBase64) {
        try {
            byte[] iv = Base64.getDecoder().decode(ivBase64);
            Cipher cipher = Cipher.getInstance(ALGORITHM);
            cipher.init(Cipher.DECRYPT_MODE, masterKey, new GCMParameterSpec(GCM_TAG_LENGTH_BITS, iv));

            byte[] plaintext = cipher.doFinal(ciphertext);
            log.debug("Decrypted {} bytes → {} bytes", ciphertext.length, plaintext.length);
            return plaintext;

        } catch (Exception e) {
            throw new FileEncryptionException("Failed to decrypt file — data may be corrupted or key mismatch: " + e.getMessage(), e);
        }
    }

    private byte[] generateIv() {
        byte[] iv = new byte[GCM_IV_LENGTH_BYTES];
        secureRandom.nextBytes(iv);
        return iv;
    }

    /**
     * Value object returned by {@link #encrypt(byte[])}.
     */
    public record EncryptionResult(byte[] ciphertext, String ivBase64) {}
}
