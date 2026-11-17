package com.billionverify.sdk;

import com.billionverify.sdk.exception.*;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.*;

class ExceptionTest {
    @Test
    void everyExceptionCarriesItsCodeAndStatus() {
        assertEquals(401, new AuthenticationException().getStatusCode());
        assertEquals("INVALID_API_KEY", new AuthenticationException().getErrorCode());
        assertEquals(400, new ValidationException("bad", "why").getStatusCode());
        assertEquals("why", new ValidationException("bad", "why").getDetails());
        assertEquals(402, new InsufficientCreditsException().getStatusCode());
        assertEquals(404, new NotFoundException().getStatusCode());
        assertEquals(504, new TimeoutException().getStatusCode());
        RateLimitException limit = new RateLimitException("slow", 9);
        assertEquals(429, limit.getStatusCode());
        assertEquals(9, limit.getRetryAfter());
        assertEquals("RATE_LIMIT_EXCEEDED: slow", limit.toString());
    }

    @Test
    void theyAreAllBillionVerifyExceptions() {
        assertInstanceOf(BillionVerifyException.class, new AuthenticationException());
        assertInstanceOf(BillionVerifyException.class, new RateLimitException());
        assertInstanceOf(BillionVerifyException.class, new TimeoutException());
    }
}
