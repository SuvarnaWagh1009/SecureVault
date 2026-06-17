# 🔐 SecureVault — Encrypted File Transfer System

> **Final Year B.Tech CS/IT Project**  
> Java 17 · Spring Boot 3.2 · AWS S3 · AES-256-GCM · JWT · PostgreSQL

---

## 📋 Table of Contents

- [Overview](#overview)
- [Architecture](#architecture)
- [Features](#features)
- [Tech Stack](#tech-stack)
- [Project Structure](#project-structure)
- [Security Design](#security-design)
- [API Reference](#api-reference)
- [Getting Started](#getting-started)
- [Configuration](#configuration)
- [AWS Setup](#aws-setup)
- [Running Tests](#running-tests)
- [Flow Diagrams](#flow-diagrams)

---

## Overview

**SecureVault** is a production-grade encrypted file transfer system where files are **encrypted before leaving your server** using AES-256-GCM, stored in AWS S3, and can be shared via time-limited tokenized links — all without exposing raw S3 paths or requiring AWS credentials on the client side.

### Key Highlights

| Feature | Implementation |
|---------|---------------|
| Encryption | AES-256-GCM (client-side before S3 upload) |
| Authentication | JWT Bearer tokens (HMAC-SHA-256) |
| File Storage | AWS S3 with server-side encryption (SSE-S3) as extra layer |
| Secure Sharing | Cryptographically random 256-bit tokens |
| Access Control | Owner-based + role-based (Spring Security) |
| API Docs | Swagger UI / OpenAPI 3.0 |

---

## Architecture

```
┌─────────────────────────────────────────────────────────────────┐
│                         CLIENT                                  │
│              (Browser / Postman / Mobile App)                   │
└────────────────────────────┬────────────────────────────────────┘
                             │  HTTPS
                             ▼
┌─────────────────────────────────────────────────────────────────┐
│                    SPRING BOOT API SERVER                       │
│                                                                 │
│  ┌──────────────┐    ┌──────────────┐    ┌──────────────────┐  │
│  │ AuthController│    │FileController│    │ ShareController  │  │
│  └──────┬───────┘    └──────┬───────┘    └────────┬─────────┘  │
│         │                  │                      │             │
│  ┌──────▼───────────────────▼──────────────────────▼─────────┐  │
│  │              Spring Security (JWT Filter)                  │  │
│  └──────────────────────────┬──────────────────────────────┘  │
│                             │                                   │
│  ┌──────────────┐    ┌──────▼───────┐    ┌──────────────────┐  │
│  │  AuthService │    │  FileService │    │ ShareLinkService  │  │
│  └──────────────┘    └──────┬───────┘    └──────────────────┘  │
│                             │                                   │
│                    ┌────────┴────────┐                          │
│                    │                 │                          │
│            ┌───────▼──────┐  ┌───────▼──────┐                  │
│            │EncryptionSvc │  │   S3Service  │                  │
│            │ AES-256-GCM  │  │  (AWS SDK v2)│                  │
│            └──────────────┘  └──────┬───────┘                  │
└───────────────────────────────────────────────────────────────┘
                                       │
                              ┌────────▼────────┐
                              │    AWS S3        │
                              │ (Encrypted Blob) │
                              └─────────────────┘
                              
┌─────────────────────────────────────────────────────────────────┐
│                    DATABASE (H2 / PostgreSQL)                    │
│                                                                 │
│  users │ file_metadata (+ encryption_iv) │ share_links         │
└─────────────────────────────────────────────────────────────────┘
```

---

## Features

### 🔒 Security
- **AES-256-GCM encryption** — files are encrypted *before* leaving the API server
- **Per-file random IV** — same file encrypted twice produces different ciphertext
- **GCM authentication tag** — automatically detects any tampering (integrity check)
- **JWT authentication** — stateless, expiring tokens with role claims
- **BCrypt password hashing** — cost factor 12
- **No S3 path exposure** — S3 keys are UUID-based, never the original filename

### 📁 File Management
- Upload files up to 100 MB (configurable)
- Download files (server-side decryption, transparent to user)
- List files with pagination
- Soft-delete (removes from S3, marks DB record as DELETED)
- Storage quota tracking per user

### 🔗 Secure Sharing
- Generate share links with **expiry datetime**
- Optional **download count limit** per link
- **Revoke links** at any time
- Scheduled auto-expiry (runs hourly)
- Public download URL — no JWT required, only the token

### 🔑 Presigned URLs
- Generate AWS S3 presigned URLs for direct access
- Configurable expiry (1 second to 7 days)
- URL doesn't reveal bucket name or file path

---

## Tech Stack

| Layer | Technology |
|-------|-----------|
| Language | Java 17 |
| Framework | Spring Boot 3.2.4 |
| Security | Spring Security + JWT (jjwt 0.12.5) |
| Cloud Storage | AWS S3 (SDK v2) |
| Database | H2 (dev) / PostgreSQL (prod) |
| ORM | Spring Data JPA / Hibernate |
| Encryption | Java Crypto (AES-256-GCM) |
| API Docs | SpringDoc OpenAPI 3 (Swagger UI) |
| Build | Maven |
| Testing | JUnit 5, Mockito, MockMvc |

---

## Project Structure

```
secure-vault/
├── src/
│   ├── main/
│   │   ├── java/com/securevault/
│   │   │   ├── SecureVaultApplication.java       # Entry point
│   │   │   ├── config/
│   │   │   │   ├── SecurityConfig.java            # Spring Security + CORS
│   │   │   │   ├── AwsS3Config.java               # S3Client + S3Presigner beans
│   │   │   │   └── OpenApiConfig.java             # Swagger configuration
│   │   │   ├── controller/
│   │   │   │   ├── AuthController.java            # /api/auth/**
│   │   │   │   ├── FileController.java            # /api/files/**
│   │   │   │   └── ShareController.java           # /api/share/**
│   │   │   ├── service/
│   │   │   │   ├── AuthService.java               # Register / Login
│   │   │   │   ├── FileService.java               # Upload / Download orchestration
│   │   │   │   ├── EncryptionService.java         # AES-256-GCM
│   │   │   │   ├── S3Service.java                 # AWS S3 adapter
│   │   │   │   └── ShareLinkService.java          # Share link CRUD + token
│   │   │   ├── model/
│   │   │   │   ├── User.java                      # JPA entity + UserDetails
│   │   │   │   ├── FileMetadata.java              # File info + encryption IV
│   │   │   │   └── ShareLink.java                 # Token-based share links
│   │   │   ├── repository/
│   │   │   │   ├── UserRepository.java
│   │   │   │   ├── FileMetadataRepository.java
│   │   │   │   └── ShareLinkRepository.java
│   │   │   ├── dto/
│   │   │   │   ├── request/                       # Incoming request bodies
│   │   │   │   └── response/                      # API response envelopes
│   │   │   ├── security/
│   │   │   │   ├── JwtTokenProvider.java          # Token create / validate
│   │   │   │   ├── JwtAuthenticationFilter.java   # Per-request JWT check
│   │   │   │   └── CustomUserDetailsService.java  # Load user by username/email
│   │   │   └── exception/
│   │   │       ├── GlobalExceptionHandler.java    # @RestControllerAdvice
│   │   │       ├── ResourceNotFoundException.java
│   │   │       ├── UnauthorizedAccessException.java
│   │   │       ├── FileEncryptionException.java
│   │   │       └── ConflictException.java
│   │   └── resources/
│   │       ├── application.yml                    # Dev config (H2)
│   │       └── application-prod.yml               # Prod config (PostgreSQL)
│   └── test/
│       ├── java/com/securevault/
│       │   ├── EncryptionServiceTest.java         # AES unit tests
│       │   └── AuthControllerIntegrationTest.java # API integration tests
│       └── resources/
│           └── application-test.yml
└── pom.xml
```

---

## Security Design

### Encryption Architecture

```
UPLOAD
──────
File bytes (plaintext)
    │
    ├─► Generate 12-byte random IV (SecureRandom / CSPRNG)
    │
    ▼
AES-256-GCM Encrypt
    │
    ├─► Ciphertext ──────────────────────► S3 Bucket
    └─► IV (Base64) ─────────────────────► DB (file_metadata.encryption_iv)

DOWNLOAD
────────
Ciphertext ◄── S3
IV         ◄── DB (file_metadata.encryption_iv)
    │
    ▼
AES-256-GCM Decrypt (same key + IV)
    │
    ▼
Plaintext ──────────────────────────────► HTTP Response
```

### Why AES-256-GCM?

| Property | Benefit |
|----------|---------|
| 256-bit key | Computationally infeasible to brute-force |
| GCM mode | Provides both confidentiality AND integrity (AEAD) |
| Authentication Tag | Detects any byte-level tampering during transit/storage |
| Random IV per file | Prevents pattern analysis across files |
| Hardware acceleration | AES-NI instructions on modern CPUs |

### JWT Token Structure

```json
{
  "sub": "john_doe",
  "role": "ROLE_USER",
  "iat": 1718000000,
  "exp": 1718086400
}
```

---

## API Reference

### Authentication

| Method | Endpoint | Auth | Description |
|--------|----------|------|-------------|
| POST | `/api/auth/register` | ❌ | Register new account |
| POST | `/api/auth/login` | ❌ | Login, get JWT token |

### File Management

| Method | Endpoint | Auth | Description |
|--------|----------|------|-------------|
| POST | `/api/files/upload` | ✅ JWT | Upload & encrypt a file |
| GET | `/api/files` | ✅ JWT | List your files (paginated) |
| GET | `/api/files/{id}` | ✅ JWT | Get file metadata |
| GET | `/api/files/{id}/download` | ✅ JWT | Download & decrypt file |
| GET | `/api/files/{id}/presigned-url` | ✅ JWT | Generate presigned S3 URL |
| DELETE | `/api/files/{id}` | ✅ JWT | Delete file |

### File Sharing

| Method | Endpoint | Auth | Description |
|--------|----------|------|-------------|
| POST | `/api/share/files/{fileId}/links` | ✅ JWT | Create share link |
| GET | `/api/share/links` | ✅ JWT | List your share links |
| DELETE | `/api/share/links/{linkId}` | ✅ JWT | Revoke a share link |
| GET | `/api/share/download/{token}` | ❌ (token) | Public download via token |

---

## Getting Started

### Prerequisites

- Java 17+
- Maven 3.8+
- AWS Account with S3 bucket (for production)

### 1. Clone the Repository

```bash
git clone https://github.com/yourusername/secure-vault.git
cd secure-vault
```

### 2. Generate Cryptographic Keys

```bash
# Generate AES-256 master key (32 random bytes, Base64-encoded)
openssl rand -base64 32

# Generate JWT secret (64 random bytes for extra margin)
openssl rand -base64 64
```

### 3. Configure `application.yml`

Update `src/main/resources/application.yml`:

```yaml
aws:
  s3:
    access-key: YOUR_AWS_ACCESS_KEY_ID
    secret-key: YOUR_AWS_SECRET_ACCESS_KEY
    region: ap-south-1
    bucket-name: your-bucket-name

app:
  jwt:
    secret: "YOUR_BASE64_JWT_SECRET"
  encryption:
    master-key: "YOUR_BASE64_AES_KEY"
```

### 4. Run the Application

```bash
mvn spring-boot:run
```

The API starts at `http://localhost:8080`

### 5. Open Swagger UI

```
http://localhost:8080/swagger-ui.html
```

---

## Configuration

| Property | Default | Description |
|----------|---------|-------------|
| `aws.s3.region` | `ap-south-1` | AWS region |
| `aws.s3.bucket-name` | `securevault-files` | S3 bucket name |
| `aws.s3.presign.default-expiry-seconds` | `3600` | Default presigned URL TTL |
| `app.jwt.expiration-ms` | `86400000` | JWT expiry (24h) |
| `app.file.max-size-bytes` | `104857600` | Max upload size (100MB) |
| `app.share.base-url` | `http://localhost:8080` | Base URL for share links |

---

## AWS Setup

### 1. Create S3 Bucket

```bash
aws s3api create-bucket \
  --bucket securevault-files \
  --region ap-south-1 \
  --create-bucket-configuration LocationConstraint=ap-south-1
```

### 2. Block Public Access

```bash
aws s3api put-public-access-block \
  --bucket securevault-files \
  --public-access-block-configuration \
    "BlockPublicAcls=true,IgnorePublicAcls=true,BlockPublicPolicy=true,RestrictPublicBuckets=true"
```

### 3. Create IAM User with Minimal Permissions

```json
{
  "Version": "2012-10-17",
  "Statement": [
    {
      "Effect": "Allow",
      "Action": [
        "s3:PutObject",
        "s3:GetObject",
        "s3:DeleteObject",
        "s3:HeadObject"
      ],
      "Resource": "arn:aws:s3:::securevault-files/*"
    }
  ]
}
```

---

## Running Tests

```bash
# All tests
mvn test

# Only unit tests
mvn test -Dtest=EncryptionServiceTest

# Only integration tests
mvn test -Dtest=AuthControllerIntegrationTest
```

---

## Flow Diagrams

### Secure Upload Flow

```
User ──► POST /api/files/upload (multipart, Bearer JWT)
          │
          ▼
     JwtAuthFilter validates token
          │
          ▼
     FileController.uploadFile()
          │
          ├─► EncryptionService.encrypt(bytes) → {ciphertext, iv}
          │
          ├─► S3Service.uploadObject(s3Key, ciphertext)
          │              └─── S3 bucket (encrypted at rest)
          │
          └─► FileMetadataRepository.save({s3Key, iv, filename, owner})
                         └─── Database
```

### Share Link Download Flow

```
Anyone ──► GET /api/share/download/{token}  (no JWT)
              │
              ▼
         ShareLinkService.validateAndGetFile(token)
              │
              ├─ token exists? ─── NO  ──► 404
              ├─ link expired? ─── YES ──► 403
              ├─ limit reached? ── YES ──► 403
              │
              ▼ (VALID)
         FileService.downloadFileByShareToken(fileMetadata)
              │
              ├─► S3Service.downloadObject(s3Key) ← AWS S3
              │
              └─► EncryptionService.decrypt(ciphertext, iv) → plaintext
                         │
                         ▼
              HTTP Response: plaintext bytes + Content-Disposition header
```

---

## License

MIT License — free for academic and commercial use.

---

*Built with ❤️ for Final Year B.Tech CS/IT Project*
