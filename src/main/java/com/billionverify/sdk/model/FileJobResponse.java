package com.billionverify.sdk.model;

import com.fasterxml.jackson.annotation.JsonProperty;

/**
 * Status of a file verification job. {@code status} is one of {@code preparing}, {@code pending},
 * {@code running}, {@code processing}, {@code merging}, {@code paused}, {@code completed},
 * {@code completed_with_warning}, {@code failed} and {@code cancelled}.
 */
public record FileJobResponse(
    @JsonProperty("task_id") String taskId,
    @JsonProperty("file_name") String fileName,
    @JsonProperty("status") String status,
    @JsonProperty("stage") String stage,
    @JsonProperty("pending_retry_emails") Integer pendingRetryEmails,
    @JsonProperty("progress") int progress,
    @JsonProperty("email_progress") Integer emailProgress,
    @JsonProperty("chunk_progress") Integer chunkProgress,
    @JsonProperty("progress_source") String progressSource,
    @JsonProperty("total_emails") int totalEmails,
    @JsonProperty("processed_emails") int processedEmails,
    @JsonProperty("valid_emails") int validEmails,
    @JsonProperty("invalid_emails") int invalidEmails,
    @JsonProperty("role_emails") int roleEmails,
    @JsonProperty("catchall_emails") int catchallEmails,
    @JsonProperty("unknown_emails") int unknownEmails,
    @JsonProperty("risky_emails") int riskyEmails,
    @JsonProperty("disposable_emails") int disposableEmails,
    @JsonProperty("disposable_charged_emails") int disposableChargedEmails,
    @JsonProperty("credits_used") long creditsUsed,
    @JsonProperty("cache_hit_not_charged") Integer cacheHitNotCharged,
    @JsonProperty("started_at") String startedAt,
    @JsonProperty("completed_at") String completedAt,
    @JsonProperty("error_message") String errorMessage,
    @JsonProperty("pause_reason") String pauseReason,
    @JsonProperty("can_pause") Boolean canPause,
    @JsonProperty("can_resume") Boolean canResume,
    @JsonProperty("can_restart") Boolean canRestart,
    @JsonProperty("restart_attempts") Integer restartAttempts,
    @JsonProperty("current_attempt") Integer currentAttempt,
    @JsonProperty("download_url") String downloadUrl,
    @JsonProperty("direct_download_url") String directDownloadUrl,
    @JsonProperty("direct_download_expires_at") String directDownloadExpiresAt,
    @JsonProperty("result_download_available") boolean resultDownloadAvailable,
    @JsonProperty("result_download_expires_at") String resultDownloadExpiresAt,
    @JsonProperty("result_download_unavailable_reason") String resultDownloadUnavailableReason,
    @JsonProperty("total_chunks") Integer totalChunks,
    @JsonProperty("completed_chunks") Integer completedChunks,
    @JsonProperty("failed_chunks") Integer failedChunks,
    @JsonProperty("runtime_hints") RuntimeHints runtimeHints,
    @JsonProperty("capacity_wait") CapacityWait capacityWait,
    @JsonProperty("deliverability_buckets") DeliverabilityBuckets deliverabilityBuckets,
    @JsonProperty("unique_emails") Integer uniqueEmails,
    @JsonProperty("total_rows") Integer totalRows
) {
    /** True when the job will not move on by itself (it has ended or is paused). */
    public boolean isSettled() {
        return switch (status == null ? "" : status) {
            case "completed", "completed_with_warning", "failed", "cancelled", "paused" -> true;
            default -> false;
        };
    }

    /** Per-job runtime telemetry. */
    public record RuntimeHints(
        @JsonProperty("has_live_execution") Boolean hasLiveExecution,
        @JsonProperty("inflight_batches") Integer inflightBatches,
        @JsonProperty("last_execution_fact_at") String lastExecutionFactAt
    ) {}

    /** Set while the remaining addresses wait for capacity. {@code nextEligibleAt} is not a completion estimate. */
    public record CapacityWait(
        @JsonProperty("waiting_emails") Integer waitingEmails,
        @JsonProperty("next_eligible_at") String nextEligibleAt,
        @JsonProperty("waiting_since") String waitingSince
    ) {}
}
