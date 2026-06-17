package com.securevault.service;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import software.amazon.awssdk.core.ResponseBytes;
import software.amazon.awssdk.core.sync.RequestBody;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.*;
import software.amazon.awssdk.services.s3.presigner.S3Presigner;
import software.amazon.awssdk.services.s3.presigner.model.GetObjectPresignRequest;
import software.amazon.awssdk.services.s3.presigner.model.PresignedGetObjectRequest;

import java.net.URL;
import java.time.Duration;

/**
 * Low-level AWS S3 adapter.
 *
 * <p>Handles all direct communication with S3:
 * <ul>
 *   <li>Upload encrypted byte arrays as S3 objects</li>
 *   <li>Download objects back as byte arrays</li>
 *   <li>Delete objects on file removal</li>
 *   <li>Generate presigned GET URLs for direct, time-limited access</li>
 * </ul>
 *
 * <p>This class has no knowledge of encryption — it works purely with raw bytes.
 * Encryption/decryption is handled by {@link EncryptionService} one layer up.
 */
@Service
@RequiredArgsConstructor
@Slf4j
public class S3Service {

    private final S3Client s3Client;
    private final S3Presigner s3Presigner;

    @Value("${aws.s3.bucket-name}")
    private String bucketName;

    /**
     * Uploads bytes to S3 under the given key.
     *
     * @param s3Key       destination key (path) within the bucket
     * @param data        raw bytes to upload (already encrypted)
     * @param contentType original MIME type, stored as S3 object metadata
     */
    public void uploadObject(String s3Key, byte[] data, String contentType) {
        PutObjectRequest request = PutObjectRequest.builder()
                .bucket(bucketName)
                .key(s3Key)
                .contentType(contentType)
                .serverSideEncryption(ServerSideEncryption.AES256)  // S3-SSE as extra layer
                .build();

        s3Client.putObject(request, RequestBody.fromBytes(data));
        log.info("Uploaded object to S3: bucket={}, key={}, size={} bytes", bucketName, s3Key, data.length);
    }

    /**
     * Downloads the raw bytes of an S3 object.
     *
     * @param s3Key the object key to fetch
     * @return raw bytes (still encrypted at application level)
     */
    public byte[] downloadObject(String s3Key) {
        GetObjectRequest request = GetObjectRequest.builder()
                .bucket(bucketName)
                .key(s3Key)
                .build();

        ResponseBytes<GetObjectResponse> responseBytes = s3Client.getObjectAsBytes(request);
        log.info("Downloaded object from S3: bucket={}, key={}, size={} bytes",
                bucketName, s3Key, responseBytes.asByteArray().length);
        return responseBytes.asByteArray();
    }

    /**
     * Permanently deletes an object from S3.
     *
     * @param s3Key the key of the object to delete
     */
    public void deleteObject(String s3Key) {
        DeleteObjectRequest request = DeleteObjectRequest.builder()
                .bucket(bucketName)
                .key(s3Key)
                .build();

        s3Client.deleteObject(request);
        log.info("Deleted object from S3: bucket={}, key={}", bucketName, s3Key);
    }

    /**
     * Generates a pre-signed URL that grants temporary GET access to an S3 object.
     *
     * <p>The URL is time-limited and requires no AWS credentials to use. It expires
     * after the specified duration and cannot be renewed without a new signing request.
     *
     * @param s3Key             the object key in S3
     * @param expirationSeconds how long (in seconds) the URL remains valid
     * @return a {@link URL} that anyone can use for direct download
     */
    public URL generatePresignedUrl(String s3Key, long expirationSeconds) {
        GetObjectRequest getObjectRequest = GetObjectRequest.builder()
                .bucket(bucketName)
                .key(s3Key)
                .build();

        GetObjectPresignRequest presignRequest = GetObjectPresignRequest.builder()
                .signatureDuration(Duration.ofSeconds(expirationSeconds))
                .getObjectRequest(getObjectRequest)
                .build();

        PresignedGetObjectRequest presignedRequest = s3Presigner.presignGetObject(presignRequest);

        URL url = presignedRequest.url();
        log.info("Generated presigned URL: key={}, expiry={}s", s3Key, expirationSeconds);
        return url;
    }

    /**
     * Checks if an object exists in S3.
     *
     * @param s3Key the key to check
     * @return true if the object exists, false otherwise
     */
    public boolean objectExists(String s3Key) {
        try {
            s3Client.headObject(HeadObjectRequest.builder()
                    .bucket(bucketName)
                    .key(s3Key)
                    .build());
            return true;
        } catch (NoSuchKeyException e) {
            return false;
        }
    }
}
