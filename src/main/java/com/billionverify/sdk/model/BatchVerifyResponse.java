package com.billionverify.sdk.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

/**
 * Response from synchronous batch verification (at most 50 addresses).
 */
public record BatchVerifyResponse(
    @JsonProperty("results") List<VerificationResult> results,
    @JsonProperty("total_emails") int totalEmails,
    @JsonProperty("valid_emails") int validEmails,
    @JsonProperty("invalid_emails") int invalidEmails,
    @JsonProperty("credits_used") int creditsUsed,
    @JsonProperty("process_time") long processTime,
    @JsonProperty("retryable_emails") List<String> retryableEmails,
    @JsonProperty("deferred_emails") List<String> deferredEmails,
    @JsonProperty("retry_after_seconds") Integer retryAfterSeconds,
    @JsonProperty("deliverability_buckets") DeliverabilityBuckets deliverabilityBuckets
) {}
