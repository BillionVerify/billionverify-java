package com.billionverify.sdk.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

/**
 * One page of file jobs from {@code GET /v1/verify/file}, newest first. Pass {@code nextCursor} as the
 * cursor of the next call while {@code hasMore} is true.
 */
public record FileJobPage(
    @JsonProperty("items") List<Item> items,
    @JsonProperty("has_more") boolean hasMore,
    @JsonProperty("next_cursor") String nextCursor
) {
    /** One job: a subset of {@link FileJobResponse} with the same names and meanings. */
    public record Item(
        @JsonProperty("task_id") String taskId,
        @JsonProperty("status") String status,
        @JsonProperty("file_name") String fileName,
        @JsonProperty("progress") int progress,
        @JsonProperty("total_emails") int totalEmails,
        @JsonProperty("processed_emails") int processedEmails,
        @JsonProperty("valid_emails") int validEmails,
        @JsonProperty("invalid_emails") int invalidEmails,
        @JsonProperty("role_emails") int roleEmails,
        @JsonProperty("catchall_emails") int catchallEmails,
        @JsonProperty("unknown_emails") int unknownEmails,
        @JsonProperty("risky_emails") int riskyEmails,
        @JsonProperty("disposable_emails") int disposableEmails,
        @JsonProperty("started_at") String startedAt,
        @JsonProperty("completed_at") String completedAt,
        @JsonProperty("error_message") String errorMessage,
        @JsonProperty("result_download_available") boolean resultDownloadAvailable,
        @JsonProperty("download_url") String downloadUrl
    ) {}
}
