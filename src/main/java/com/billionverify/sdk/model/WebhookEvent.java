package com.billionverify.sdk.model;

/**
 * Available webhook events.
 */
public final class WebhookEvent {
    public static final String FILE_COMPLETED = "file.completed";
    public static final String FILE_FAILED = "file.failed";
    /** A domain search ended: completed, completed_with_warning or failed ({@code data.status}). */
    public static final String DOMAIN_SEARCH_COMPLETED = "domain_search.completed";
    /** A batch domain search ended: completed, completed_with_warning or failed ({@code data.status}). */
    public static final String DOMAIN_SEARCH_BATCH_COMPLETED = "domain_search.batch_completed";

    private WebhookEvent() {
        // Prevent instantiation
    }
}
