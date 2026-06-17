package com.securevault;

import org.springframework.boot.SpringApplication;
import org.springframework.boot.autoconfigure.SpringBootApplication;
import org.springframework.scheduling.annotation.EnableScheduling;

/**
 * ╔══════════════════════════════════════════════════════════════════╗
 * ║                     S E C U R E V A U L T                       ║
 * ║           Encrypted File Transfer System — Spring Boot           ║
 * ║                                                                  ║
 * ║  Features:                                                       ║
 * ║  • AES-256-GCM client-side encryption before S3 upload          ║
 * ║  • JWT-based authentication & role-based access control          ║
 * ║  • Presigned URL generation for time-limited direct access       ║
 * ║  • Shareable download links with expiry & download limits        ║
 * ║  • Audit trail for all file operations                           ║
 * ╚══════════════════════════════════════════════════════════════════╝
 *
 * @author  SecureVault Team
 * @version 1.0.0
 */
@SpringBootApplication
@EnableScheduling
public class SecureVaultApplication {

    public static void main(String[] args) {
        SpringApplication.run(SecureVaultApplication.class, args);
    }
}
