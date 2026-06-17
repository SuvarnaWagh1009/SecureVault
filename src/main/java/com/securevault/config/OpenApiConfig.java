package com.securevault.config;

import io.swagger.v3.oas.models.Components;
import io.swagger.v3.oas.models.OpenAPI;
import io.swagger.v3.oas.models.info.Contact;
import io.swagger.v3.oas.models.info.Info;
import io.swagger.v3.oas.models.info.License;
import io.swagger.v3.oas.models.security.SecurityRequirement;
import io.swagger.v3.oas.models.security.SecurityScheme;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

/**
 * Swagger / OpenAPI 3.0 configuration.
 *
 * <p>Accessible at: <a href="http://localhost:8080/swagger-ui.html">
 * http://localhost:8080/swagger-ui.html</a>
 *
 * <p>To test authenticated endpoints, click "Authorize" and enter:
 * {@code Bearer <your-jwt-token>}
 */
@Configuration
public class OpenApiConfig {

    private static final String SECURITY_SCHEME_NAME = "BearerAuth";

    @Bean
    public OpenAPI openAPI() {
        return new OpenAPI()
                .info(apiInfo())
                .addSecurityItem(new SecurityRequirement().addList(SECURITY_SCHEME_NAME))
                .components(new Components()
                        .addSecuritySchemes(SECURITY_SCHEME_NAME, jwtSecurityScheme()));
    }

    private Info apiInfo() {
        return new Info()
                .title("SecureVault API")
                .description("""
                        ## 🔐 SecureVault — Encrypted File Transfer System
                        
                        A production-grade file transfer system built with:
                        - **AES-256-GCM** encryption before AWS S3 upload
                        - **JWT** authentication & role-based access control
                        - **Presigned URLs** for time-limited, direct S3 access
                        - **Shareable links** with expiry & download count limits
                        - **Audit trail** for all file operations
                        
                        ### Quick Start
                        1. Register a new account via `POST /api/auth/register`
                        2. Login via `POST /api/auth/login` to receive a JWT token
                        3. Click **Authorize** and enter `Bearer <token>`
                        4. Upload files, generate share links, and more!
                        """)
                .version("v1.0.0")
                .contact(new Contact()
                        .name("SecureVault Team")
                        .email("securevault@btech.edu"))
                .license(new License()
                        .name("MIT License")
                        .url("https://opensource.org/licenses/MIT"));
    }

    private SecurityScheme jwtSecurityScheme() {
        return new SecurityScheme()
                .type(SecurityScheme.Type.HTTP)
                .scheme("bearer")
                .bearerFormat("JWT")
                .name(SECURITY_SCHEME_NAME)
                .description("Enter your JWT token. Example: `Bearer eyJhbGci...`");
    }
}
