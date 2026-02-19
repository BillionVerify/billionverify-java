package com.billionverify.sdk.exception;

public class TimeoutException extends BillionVerifyException {
    public TimeoutException() {
        this("Request timed out");
    }

    public TimeoutException(String message) {
        super(message, "TIMEOUT", 504);
    }
}
