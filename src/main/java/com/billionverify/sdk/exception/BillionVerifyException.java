package com.billionverify.sdk.exception;

public class BillionVerifyException extends Exception {
    private final String errorCode;
    private final int statusCode;
    private final String details;

    public BillionVerifyException(String message, String errorCode, int statusCode) {
        this(message, errorCode, statusCode, null);
    }

    public BillionVerifyException(String message, String errorCode, int statusCode, String details) {
        super(message);
        this.errorCode = errorCode;
        this.statusCode = statusCode;
        this.details = details;
    }

    public String getErrorCode() {
        return errorCode;
    }

    public int getStatusCode() {
        return statusCode;
    }

    public String getDetails() {
        return details;
    }

    @Override
    public String toString() {
        return errorCode + ": " + getMessage();
    }
}
