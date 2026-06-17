package com.securevault.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.UUID;

@Data
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class PresignedUrlResponse {

    private UUID fileId;
    private String filename;
    private String presignedUrl;
    private LocalDateTime expiresAt;
    private long expirationSeconds;
    private String contentType;
    private long fileSizeBytes;
}
