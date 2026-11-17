package com.billionverify.sdk.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

/**
 * The result of verifying one email address. Returned by single verification and as each row of a
 * batch. Fields the API leaves out read as {@code null} (objects) or {@code false} / {@code 0}.
 */
public record VerificationResult(
    @JsonProperty("email") String email,
    @JsonProperty("status") Status status,
    @JsonProperty("score") double score,
    @JsonProperty("is_deliverable") boolean isDeliverable,
    @JsonProperty("is_disposable") boolean isDisposable,
    @JsonProperty("is_catchall") boolean isCatchall,
    @JsonProperty("is_role") boolean isRole,
    @JsonProperty("is_free") boolean isFree,
    @JsonProperty("domain") String domain,
    @JsonProperty("domain_age") Integer domainAge,
    @JsonProperty("mx_records") List<String> mxRecords,
    @JsonProperty("mx_ip") String mxIp,
    @JsonProperty("mx_asn") Integer mxAsn,
    @JsonProperty("mx_as_org") String mxAsOrg,
    @JsonProperty("domain_reputation") DomainReputation domainReputation,
    @JsonProperty("check_smtp") boolean checkSmtp,
    @JsonProperty("smtp_result") String smtpResult,
    @JsonProperty("catch_all_evidence") String catchAllEvidence,
    @JsonProperty("reason") String reason,
    @JsonProperty("suggestion") String suggestion,
    @JsonProperty("domain_suggestion") String domainSuggestion,
    @JsonProperty("alias_of") String aliasOf,
    @JsonProperty("risk_reasons") List<String> riskReasons,
    @JsonProperty("smtp_response") String smtpResponse,
    @JsonProperty("response_time") Integer responseTime,
    @JsonProperty("credits_used") int creditsUsed,
    @JsonProperty("verification_mode") String verificationMode,
    @JsonProperty("retryable") boolean retryable,
    @JsonProperty("smtputf8") boolean smtputf8,
    @JsonProperty("retry_after_seconds") Integer retryAfterSeconds
) {}
