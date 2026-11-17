package com.billionverify.sdk.model;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Credit balance and usage of the account behind the API key.
 */
public record CreditsResponse(
    @JsonProperty("account_id") String accountId,
    @JsonProperty("api_key_id") String apiKeyId,
    @JsonProperty("api_key_name") String apiKeyName,
    @JsonProperty("credits_balance") long creditsBalance,
    @JsonProperty("credits_consumed") long creditsConsumed,
    @JsonProperty("credits_added") long creditsAdded,
    @JsonProperty("last_updated") String lastUpdated
) {}
