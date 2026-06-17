package com.securevault.dto.response;

import com.fasterxml.jackson.annotation.JsonInclude;
import lombok.Builder;
import lombok.Data;

import java.time.LocalDateTime;
import java.util.UUID;

@Data
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class ShareLinkResponse {

    private UUID id;
    private String token;

    /** Full URL that can be shared with others */
    private String shareUrl;

    private String filename;
    private LocalDateTime expiresAt;
    private Integer maxDownloads;
    private int downloadCount;
    private String status;
    private String note;
    private LocalDateTime createdAt;

    /** Remaining downloads (null if unlimited) */
    private Integer remainingDownloads;
}
