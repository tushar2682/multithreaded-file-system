package com.filetransfer.core.exception;

/** Thrown when request rate limit is exceeded for a server identity. */
public class RateLimitExceededException extends RuntimeException {
    public RateLimitExceededException(String serverId) {
        super("Rate limit exceeded for server: " + serverId);
    }
}
