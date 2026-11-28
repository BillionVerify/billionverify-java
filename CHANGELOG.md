# Changelog

## Unreleased

- New `listFileJobs(limit, status, cursor)` for `GET /v1/verify/file`: one page of file jobs, newest first, as `FileJobPage` with `FileJobPage.Item` entries, `hasMore` and `nextCursor`.
- `getFileJobStatus` accepts a timeout of 0-90 seconds (was 0-300). The server returns as soon as the job is completed, completed_with_warning, failed, cancelled or paused, with the same full status.
- `FileJobResponse` gains `fileName` (second component, after `taskId`).
- New `WebhookEvent.DOMAIN_SEARCH_COMPLETED` and `WebhookEvent.DOMAIN_SEARCH_BATCH_COMPLETED`.

## 1.0.0

First release on Maven Central as `com.billionverify:billionverify-java`.

- Covers every operation of the BillionVerify API: single and batch verification, the free disposable check (POST and GET), file verification (upload, status with long polling, result download, resume), credits, webhooks, domain search and batch domain search, and the health check.
- Requests authenticate with the `BV-API-KEY` header.
- Result models follow the current API: `VerificationResult` (one type for single and batch results), file job status (`taskId`, `progress`, `deliverabilityBuckets`, ...), webhook delivery fields.
- `listWebhooks()` reads the `webhooks` list of the response.
- Retries for 429, 500, 502 and 503 responses, honouring `Retry-After`.
- `WebhookSignature.verify` checks the HMAC over `timestamp.body` and the age of the delivery.
- Result files are downloaded without sending the API key to the storage host.
