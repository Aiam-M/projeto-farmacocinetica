package com.pkdose.pk;

import org.springframework.http.HttpStatus;

public class PkServiceException extends RuntimeException {
    private final HttpStatus status;

    public PkServiceException(HttpStatus status, String message, Throwable cause) {
        super(message, cause);
        this.status = status;
    }

    public HttpStatus getStatus() { return status; }
}
