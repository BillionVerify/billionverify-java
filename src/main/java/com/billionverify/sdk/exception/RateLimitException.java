package com.billionverify.sdk.exception;

public class RateLimitException extends BillionVerifyException {
    private final int retryAfter;

    public RateLimitException() {
        this("Rate limit exceeded", 0);
    }

    public RateLimitException(String message, int retryAfter) {
        super(message, "RATE_LIMIT_EXCEEDED", 429);
        this.retryAfter = retryAfter;
    }

    public int getRetryAfter() {
        return retryAfter;
    }
}
