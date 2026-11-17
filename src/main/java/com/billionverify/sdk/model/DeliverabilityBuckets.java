package com.billionverify.sdk.model;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Pre-aggregated business buckets of a batch or a file job, so a client does not have to
 * classify every row itself.
 */
public record DeliverabilityBuckets(
    @JsonProperty("strict_deliverable") int strictDeliverable,
    @JsonProperty("usable_with_catchall") int usableWithCatchall,
    @JsonProperty("not_deliverable") int notDeliverable,
    @JsonProperty("unknown") int unknown,
    @JsonProperty("anti_verified") int antiVerified,
    @JsonProperty("transient_failure") int transientFailure
) {}
