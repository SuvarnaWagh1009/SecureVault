package com.securevault.exception;

public class FileEncryptionException extends RuntimeException {
    public FileEncryptionException(String message, Throwable cause) {
        super(message, cause);
    }
}
