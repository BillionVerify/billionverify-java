package com.billionverify.sdk.exception;

public class NotFoundException extends BillionVerifyException {
    public NotFoundException() {
        this("Resource not found");
    }

    public NotFoundException(String message) {
        super(message, "NOT_FOUND", 404);
    }
}
