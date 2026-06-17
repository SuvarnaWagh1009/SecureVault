package com.securevault;

import com.securevault.service.EncryptionService;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.test.util.ReflectionTestUtils;

import java.nio.charset.StandardCharsets;
import java.util.Base64;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Unit tests for AES-256-GCM encryption/decryption.
 */
@ExtendWith(MockitoExtension.class)
@DisplayName("EncryptionService — AES-256-GCM")
class EncryptionServiceTest {

    // A valid 32-byte (256-bit) AES key, Base64-encoded
    private static final String TEST_KEY =
            Base64.getEncoder().encodeToString("12345678901234567890123456789012".getBytes(StandardCharsets.UTF_8));

    private final EncryptionService encryptionService = new EncryptionService(TEST_KEY);

    @Test
    @DisplayName("Encrypted bytes differ from plaintext")
    void encrypt_ShouldProduceDifferentBytes() {
        byte[] plaintext = "Hello SecureVault!".getBytes(StandardCharsets.UTF_8);

        EncryptionService.EncryptionResult result = encryptionService.encrypt(plaintext);

        assertThat(result.ciphertext()).isNotEqualTo(plaintext);
        assertThat(result.ivBase64()).isNotBlank();
    }

    @Test
    @DisplayName("Decrypt(Encrypt(x)) == x (round-trip)")
    void encryptDecrypt_RoundTrip_ShouldReturnOriginalBytes() {
        byte[] original = "Confidential BTech Project File".getBytes(StandardCharsets.UTF_8);

        EncryptionService.EncryptionResult encrypted = encryptionService.encrypt(original);
        byte[] decrypted = encryptionService.decrypt(encrypted.ciphertext(), encrypted.ivBase64());

        assertThat(decrypted).isEqualTo(original);
    }

    @Test
    @DisplayName("Two encryptions of the same plaintext produce different ciphertext (random IV)")
    void encrypt_ShouldProduceUniqueIvEachTime() {
        byte[] plaintext = "Same content".getBytes(StandardCharsets.UTF_8);

        EncryptionService.EncryptionResult r1 = encryptionService.encrypt(plaintext);
        EncryptionService.EncryptionResult r2 = encryptionService.encrypt(plaintext);

        assertThat(r1.ivBase64()).isNotEqualTo(r2.ivBase64());
    }

    @Test
    @DisplayName("Decrypt with wrong IV throws FileEncryptionException (GCM auth tag fail)")
    void decrypt_WithWrongIv_ShouldThrow() {
        byte[] plaintext = "Sensitive data".getBytes(StandardCharsets.UTF_8);
        EncryptionService.EncryptionResult encrypted = encryptionService.encrypt(plaintext);

        // Generate a different IV
        byte[] wrongIvBytes = new byte[12];
        new java.security.SecureRandom().nextBytes(wrongIvBytes);
        String wrongIv = Base64.getEncoder().encodeToString(wrongIvBytes);

        assertThatThrownBy(() -> encryptionService.decrypt(encrypted.ciphertext(), wrongIv))
                .isInstanceOf(com.securevault.exception.FileEncryptionException.class);
    }

    @Test
    @DisplayName("Decrypt tampered ciphertext throws FileEncryptionException (GCM integrity check)")
    void decrypt_TamperedCiphertext_ShouldThrow() {
        byte[] plaintext = "Important file".getBytes(StandardCharsets.UTF_8);
        EncryptionService.EncryptionResult encrypted = encryptionService.encrypt(plaintext);

        // Flip a byte in the ciphertext to simulate tampering
        byte[] tampered = encrypted.ciphertext().clone();
        tampered[0] ^= 0xFF;

        assertThatThrownBy(() -> encryptionService.decrypt(tampered, encrypted.ivBase64()))
                .isInstanceOf(com.securevault.exception.FileEncryptionException.class);
    }

    @Test
    @DisplayName("Constructor rejects key shorter than 256 bits")
    void constructor_ShortKey_ShouldThrow() {
        String shortKey = Base64.getEncoder().encodeToString("tooshort".getBytes());
        assertThatThrownBy(() -> new EncryptionService(shortKey))
                .isInstanceOf(IllegalStateException.class)
                .hasMessageContaining("256 bits");
    }
}
