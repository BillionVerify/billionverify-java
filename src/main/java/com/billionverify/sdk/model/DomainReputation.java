package com.billionverify.sdk.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

/**
 * MX IP reputation (blacklist) information attached to a verification result. Display only: it
 * never changes the status, the score or the billing.
 */
public record DomainReputation(
    @JsonProperty("mx_ip") String mxIp,
    @JsonProperty("is_listed") boolean isListed,
    @JsonProperty("blacklists") List<String> blacklists,
    @JsonProperty("advisory") List<String> advisory,
    @JsonProperty("checked") boolean checked,
    @JsonProperty("drop_listed") boolean dropListed,
    @JsonProperty("drop_cidr") String dropCidr,
    @JsonProperty("drop_sblid") String dropSblid,
    @JsonProperty("drop_attribution") String dropAttribution
) {}
