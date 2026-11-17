package com.billionverify.sdk.model;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Result of the free disposable-domain lookup.
 */
public record DisposableCheck(
    @JsonProperty("email") String email,
    @JsonProperty("domain") String domain,
    @JsonProperty("is_disposable") boolean isDisposable,
    @JsonProperty("checked_at") String checkedAt
) {}
