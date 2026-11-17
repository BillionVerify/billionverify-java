package com.billionverify.sdk.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

/**
 * Webhook configuration. {@code secret} is returned only when the webhook is created.
 */
public record Webhook(
    @JsonProperty("id") String id,
    @JsonProperty("url") String url,
    @JsonProperty("events") List<String> events,
    @JsonProperty("secret") String secret,
    @JsonProperty("is_active") boolean isActive,
    @JsonProperty("last_delivery_status") String lastDeliveryStatus,
    @JsonProperty("last_delivery_at") String lastDeliveryAt,
    @JsonProperty("last_error") String lastError,
    @JsonProperty("created_at") String createdAt,
    @JsonProperty("updated_at") String updatedAt
) {}
