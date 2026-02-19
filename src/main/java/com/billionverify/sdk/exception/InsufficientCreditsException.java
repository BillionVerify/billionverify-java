package com.billionverify.sdk.exception;

public class InsufficientCreditsException extends BillionVerifyException {
    public InsufficientCreditsException() {
        this("Insufficient credits");
    }

    public InsufficientCreditsException(String message) {
        super(message, "INSUFFICIENT_CREDITS", 402);
    }
}
