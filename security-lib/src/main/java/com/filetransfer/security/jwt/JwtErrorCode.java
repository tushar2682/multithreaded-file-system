package com.filetransfer.security.jwt;

/** Error codes for JWT validation failures — enables structured handling. */
public enum JwtErrorCode {
    EXPIRED,
    INVALID_SIGNATURE,
    MALFORMED,
    INVALID_CLAIMS,
    UNKNOWN_ISSUER,
    GENERIC
}
