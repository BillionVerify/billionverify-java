package com.billionverify.sdk.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.List;

/**
 * Types of the domain search (email finder) endpoints.
 */
public final class DomainSearch {
    private DomainSearch() {
    }

    /** A search that was accepted. Poll it with {@code searchId}. */
    public record Created(
        @JsonProperty("search_id") String searchId,
        @JsonProperty("status") String status,
        @JsonProperty("domain") String domain,
        @JsonProperty("credits_reserved") int creditsReserved,
        @JsonProperty("status_url") String statusUrl
    ) {}

    /**
     * A search's state. {@code status} ends as {@code completed}, {@code completed_with_warning} or
     * {@code failed}; {@code result} (emails, crawl_report, warnings) is set once it has finished.
     */
    public record Status(
        @JsonProperty("search_id") String searchId,
        @JsonProperty("status") String status,
        @JsonProperty("domain") String domain,
        @JsonProperty("credits_charged") int creditsCharged,
        @JsonProperty("result") JsonNode result
    ) {
        public boolean isFinished() {
            return "completed".equals(status) || "completed_with_warning".equals(status) || "failed".equals(status);
        }
    }

    /** A batch that was accepted. */
    public record BatchCreated(
        @JsonProperty("batch_id") String batchId,
        @JsonProperty("status") String status,
        @JsonProperty("total_rows") int totalRows,
        @JsonProperty("unique_domains") int uniqueDomains,
        @JsonProperty("max_emails") int maxEmails,
        @JsonProperty("include_role_based") boolean includeRoleBased,
        @JsonProperty("max_pages") Integer maxPages,
        @JsonProperty("status_url") String statusUrl,
        @JsonProperty("results_url") String resultsUrl
    ) {}

    /** Progress of a batch. */
    public record Progress(
        @JsonProperty("total_rows") int totalRows,
        @JsonProperty("processed") int processed,
        @JsonProperty("found") int found,
        @JsonProperty("emails_returned") int emailsReturned,
        @JsonProperty("unique_domains") int uniqueDomains
    ) {}

    /** A batch's state; {@code creditsCharged} grows as rows settle. */
    public record BatchStatus(
        @JsonProperty("batch_id") String batchId,
        @JsonProperty("status") String status,
        @JsonProperty("max_emails") Integer maxEmails,
        @JsonProperty("max_pages") Integer maxPages,
        @JsonProperty("progress") Progress progress,
        @JsonProperty("credits_charged") int creditsCharged
    ) {}

    /** One page of batches. Pass {@code nextCursor} as the cursor of the next call while {@code hasMore}. */
    public record BatchPage(
        @JsonProperty("items") List<JsonNode> items,
        @JsonProperty("has_more") boolean hasMore,
        @JsonProperty("next_cursor") String nextCursor
    ) {}
}
