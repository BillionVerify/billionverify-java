package com.billionverify.sdk.model;

import com.fasterxml.jackson.annotation.JsonProperty;
import java.util.List;

/**
 * Response from a file upload. Poll the job with the {@code taskId}.
 */
public record FileUploadResponse(
    @JsonProperty("task_id") String taskId,
    @JsonProperty("status") String status,
    @JsonProperty("message") String message,
    @JsonProperty("file_name") String fileName,
    @JsonProperty("file_size") long fileSize,
    @JsonProperty("estimated_count") int estimatedCount,
    @JsonProperty("unique_emails") Integer uniqueEmails,
    @JsonProperty("total_rows") Integer totalRows,
    @JsonProperty("email_column") String emailColumn,
    @JsonProperty("email_column_candidates") List<String> emailColumnCandidates,
    @JsonProperty("status_url") String statusUrl,
    @JsonProperty("created_at") String createdAt
) {}
