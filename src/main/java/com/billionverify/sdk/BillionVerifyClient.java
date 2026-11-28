package com.billionverify.sdk;

import com.billionverify.sdk.exception.*;
import com.billionverify.sdk.model.*;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import okhttp3.*;

import java.io.File;
import java.io.IOException;
import java.io.InputStream;
import java.net.SocketTimeoutException;
import java.net.URI;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Supplier;

/**
 * Client for the BillionVerify API. Create one with {@link #builder(String)} and reuse it; it is
 * thread safe. Close it when done.
 *
 * <pre>{@code
 * try (var client = BillionVerifyClient.builder(System.getenv("BILLIONVERIFY_API_KEY")).build()) {
 *     VerificationResult result = client.verify("user@example.com");
 *     System.out.println(result.status());
 * }
 * }</pre>
 */
public class BillionVerifyClient implements AutoCloseable {
    private static final String DEFAULT_BASE_URL = "https://api.billionverify.com";
    private static final Duration DEFAULT_TIMEOUT = Duration.ofSeconds(30);
    private static final int DEFAULT_RETRIES = 3;
    private static final String USER_AGENT = "billionverify-java/" + Version.VALUE;
    private static final MediaType JSON = MediaType.get("application/json; charset=utf-8");
    private static final int MAX_BATCH_EMAILS = 50;
    private static final Set<Integer> RETRYABLE = Set.of(429, 500, 502, 503);
    private static final Set<Integer> REDIRECTS = Set.of(301, 302, 303, 307, 308);
    private static final int MAX_REDIRECTS = 5;

    private final String apiKey;
    private final String baseUrl;
    private final int retries;
    private final OkHttpClient httpClient;
    private final ObjectMapper objectMapper;
    private final Sleeper sleeper;
    private final java.util.function.LongSupplier clockNanos;

    private BillionVerifyClient(Builder builder) {
        this.apiKey = builder.apiKey;
        this.baseUrl = normalizeBaseUrl(builder.baseUrl);
        this.retries = builder.retries > 0 ? builder.retries : DEFAULT_RETRIES;
        this.sleeper = builder.sleeper != null ? builder.sleeper : Thread::sleep;
        this.clockNanos = builder.clockNanos != null ? builder.clockNanos : System::nanoTime;

        Duration timeout = builder.timeout != null ? builder.timeout : DEFAULT_TIMEOUT;
        this.httpClient = new OkHttpClient.Builder()
            .connectTimeout(timeout)
            .readTimeout(timeout)
            .writeTimeout(timeout)
            .followRedirects(false)
            .followSslRedirects(false)
            .build();

        this.objectMapper = new ObjectMapper()
            .configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);
    }

    public static Builder builder(String apiKey) {
        return new Builder(apiKey);
    }

    /** Accepts {@code https://api.billionverify.com} and the older form ending in {@code /v1}. */
    private static String normalizeBaseUrl(String url) {
        if (url == null || url.isBlank()) {
            return DEFAULT_BASE_URL;
        }
        String trimmed = url.trim().replaceAll("/+$", "");
        return trimmed.endsWith("/v1") ? trimmed.substring(0, trimmed.length() - 3) : trimmed;
    }

    // ==================== Health ====================

    /** Health check. No authentication is sent. */
    public HealthResponse healthCheck() throws BillionVerifyException {
        return parse(send(() -> newRequest("/health", false).get().build(), null), HealthResponse.class);
    }

    // ==================== Verification ====================

    /** Verifies one address; the server defaults apply. */
    public VerificationResult verify(String email) throws BillionVerifyException {
        return verify(email, null);
    }

    /** Verifies one address with the given switches ({@code null} switches are not sent). */
    public VerificationResult verify(String email, VerifyOptions options) throws BillionVerifyException {
        ObjectNode body = objectMapper.createObjectNode().put("email", email);
        putOptions(body, options);
        return postJson("/v1/verify/single", body, VerificationResult.class);
    }

    /** Verifies up to 50 addresses synchronously; use {@link #uploadFile(File)} for more. */
    public BatchVerifyResponse verifyBatch(List<String> emails) throws BillionVerifyException {
        return verifyBatch(emails, null);
    }

    /** Verifies up to 50 addresses synchronously with the given switches. */
    public BatchVerifyResponse verifyBatch(List<String> emails, VerifyOptions options) throws BillionVerifyException {
        if (emails == null) {
            throw new ValidationException("emails is required");
        }
        if (emails.size() > MAX_BATCH_EMAILS) {
            throw new ValidationException("Maximum " + MAX_BATCH_EMAILS
                + " emails per batch request. For larger lists, use file upload.");
        }
        ObjectNode body = objectMapper.createObjectNode();
        body.set("emails", objectMapper.valueToTree(emails));
        putOptions(body, options);
        return postJson("/v1/verify/bulk", body, BatchVerifyResponse.class);
    }

    /** Free lookup against the disposable-domain table (POST). */
    public DisposableCheck checkDisposable(String email) throws BillionVerifyException {
        return postJson("/v1/verify/disposable", objectMapper.createObjectNode().put("email", email),
            DisposableCheck.class);
    }

    /** Same as {@link #checkDisposable(String)} with the address in the query string (GET). */
    public DisposableCheck checkDisposableViaQuery(String email) throws BillionVerifyException {
        HttpUrl url = urlBuilder("/v1/verify/disposable").addQueryParameter("email", email).build();
        return parse(send(() -> authed(url).get().build(), null), DisposableCheck.class);
    }

    private void putOptions(ObjectNode body, VerifyOptions options) {
        if (options == null) {
            return;
        }
        if (options.checkSmtp() != null) {
            body.put("check_smtp", options.checkSmtp());
        }
        if (options.forceRefresh() != null) {
            body.put("force_refresh", options.forceRefresh());
        }
        if (options.includeDomainReputation() != null) {
            body.put("include_domain_reputation", options.includeDomainReputation());
        }
    }

    // ==================== File verification ====================

    /** Uploads a CSV, XLSX or TXT file of addresses for asynchronous verification. */
    public FileUploadResponse uploadFile(File file) throws BillionVerifyException {
        return uploadFile(file, null);
    }

    public FileUploadResponse uploadFile(File file, FileUploadOptions options) throws BillionVerifyException {
        if (file == null || !file.isFile()) {
            throw new ValidationException("File not found: " + file);
        }
        return uploadMultipart("/v1/verify/file", () -> RequestBody.create(file, MediaType.parse(contentType(file.getName()))),
            file.getName(), uploadFields(options), FileUploadResponse.class);
    }

    /** Uploads the contents of a stream. The stream is read fully (so the upload can be retried). */
    public FileUploadResponse uploadFile(InputStream content, String filename, FileUploadOptions options)
            throws BillionVerifyException {
        byte[] bytes = readAll(content);
        return uploadMultipart("/v1/verify/file", () -> RequestBody.create(bytes, MediaType.parse(contentType(filename))),
            filename, uploadFields(options), FileUploadResponse.class);
    }

    private Map<String, String> uploadFields(FileUploadOptions options) {
        Map<String, String> fields = new java.util.LinkedHashMap<>();
        if (options != null) {
            if (options.checkSmtp() != null) {
                fields.put("check_smtp", String.valueOf(options.checkSmtp()));
            }
            if (options.emailColumn() != null) {
                fields.put("email_column", options.emailColumn());
            }
            if (options.preserveOriginal() != null) {
                fields.put("preserve_original", String.valueOf(options.preserveOriginal()));
            }
        }
        return fields;
    }

    /** Status of a file job. */
    public FileJobResponse getFileJobStatus(String jobId) throws BillionVerifyException {
        return getFileJobStatus(jobId, null);
    }

    /**
     * Status of a file job with long polling.
     *
     * @param timeout seconds (0-90) the server may hold the request; it returns as soon as the job is completed,
     *                completed_with_warning, failed, cancelled or paused. {@code null} for none
     */
    public FileJobResponse getFileJobStatus(String jobId, Integer timeout) throws BillionVerifyException {
        HttpUrl.Builder url = urlBuilder("/v1/verify/file/" + id(jobId));
        Duration readTimeout = null;
        if (timeout != null) {
            if (timeout < 0 || timeout > 90) {
                throw new ValidationException("Timeout must be between 0 and 90 seconds");
            }
            url.addQueryParameter("timeout", String.valueOf(timeout));
            if (timeout > 0) {
                readTimeout = Duration.ofSeconds(timeout + 10L);
            }
        }
        HttpUrl built = url.build();
        return parse(send(() -> authed(built).get().build(), readTimeout), FileJobResponse.class);
    }

    /** One page of file jobs, newest first. Any argument may be {@code null}; {@code limit} is 1-100 (default 20). */
    public FileJobPage listFileJobs(Integer limit, String status, String cursor) throws BillionVerifyException {
        HttpUrl.Builder url = urlBuilder("/v1/verify/file");
        if (limit != null) {
            url.addQueryParameter("limit", String.valueOf(limit));
        }
        if (status != null) {
            url.addQueryParameter("status", status);
        }
        if (cursor != null) {
            url.addQueryParameter("cursor", cursor);
        }
        HttpUrl built = url.build();
        return parse(send(() -> authed(built).get().build(), null), FileJobPage.class);
    }

    /** Waits for a file job to end (or pause) with long polling, for at most ten minutes. */
    public FileJobResponse waitForFileJobCompletion(String jobId) throws BillionVerifyException {
        return waitForFileJobCompletion(jobId, Duration.ofMinutes(10));
    }

    /**
     * Waits for a file job to end ({@code completed}, {@code completed_with_warning}, {@code failed},
     * {@code cancelled}) or to pause, using long polling.
     *
     * @throws TimeoutException when the job is still running after {@code maxWait}
     */
    public FileJobResponse waitForFileJobCompletion(String jobId, Duration maxWait) throws BillionVerifyException {
        long deadline = clockNanos.getAsLong() + maxWait.toNanos();
        while (true) {
            long remaining = deadline - clockNanos.getAsLong();
            if (remaining <= 0) {
                throw new TimeoutException("File job " + jobId + " did not complete within " + maxWait.toSeconds() + " seconds");
            }
            long started = clockNanos.getAsLong();
            int poll = (int) Math.max(1, Math.min(60, Duration.ofNanos(remaining).toSeconds()));
            FileJobResponse status = getFileJobStatus(jobId, poll);
            if (status.isSettled()) {
                return status;
            }
            if (clockNanos.getAsLong() - started < 1_000_000_000L) {
                pause(1000);
            }
        }
    }

    /** The URL of the result file, with the filters in its query. */
    public String getFileResultsUrl(String jobId) throws BillionVerifyException {
        return getFileResultsUrl(jobId, null);
    }

    public String getFileResultsUrl(String jobId, ResultFilters filters) throws BillionVerifyException {
        return resultsUrl(jobId, filters).toString();
    }

    private HttpUrl resultsUrl(String jobId, ResultFilters filters) {
        HttpUrl.Builder url = urlBuilder("/v1/verify/file/" + id(jobId) + "/results");
        if (filters != null) {
            addFlag(url, "valid", filters.valid());
            addFlag(url, "invalid", filters.invalid());
            addFlag(url, "catchall", filters.catchall());
            addFlag(url, "role", filters.role());
            addFlag(url, "unknown", filters.unknown());
            addFlag(url, "disposable", filters.disposable());
            addFlag(url, "risky", filters.risky());
        }
        return url.build();
    }

    private static void addFlag(HttpUrl.Builder url, String name, Boolean value) {
        if (value != null && value) {
            url.addQueryParameter(name, "true");
        }
    }

    /** Downloads the result CSV of a completed job. */
    public byte[] downloadFileResults(String jobId) throws BillionVerifyException {
        return downloadFileResults(jobId, null);
    }

    /**
     * Downloads the result CSV, optionally only some statuses (the filters combine with OR). The
     * result is served from a pre-signed storage URL; the redirect is followed here and the API key
     * is not sent to another host.
     */
    public byte[] downloadFileResults(String jobId, ResultFilters filters) throws BillionVerifyException {
        return download(resultsUrl(jobId, filters));
    }

    /** Resumes a paused file job and returns its status. */
    public FileJobResponse resumeJob(String jobId) throws BillionVerifyException {
        HttpUrl url = urlBuilder("/v1/jobs/" + id(jobId) + "/resume").build();
        return parse(send(() -> authed(url).post(RequestBody.create("", JSON)).build(), null), FileJobResponse.class);
    }

    // ==================== Credits ====================

    /** Credit balance and usage. */
    public CreditsResponse getCredits() throws BillionVerifyException {
        HttpUrl url = urlBuilder("/v1/credits").build();
        return parse(send(() -> authed(url).get().build(), null), CreditsResponse.class);
    }

    // ==================== Webhooks ====================

    /**
     * Creates a webhook. The returned object carries the signing secret once; store it.
     *
     * @param url    an https URL
     * @param events {@link WebhookEvent} constants
     */
    public Webhook createWebhook(String url, List<String> events) throws BillionVerifyException {
        ObjectNode body = objectMapper.createObjectNode().put("url", url);
        body.set("events", objectMapper.valueToTree(events));
        return postJson("/v1/webhooks", body, Webhook.class);
    }

    /** Lists the webhooks (without their secrets). */
    public List<Webhook> listWebhooks() throws BillionVerifyException {
        HttpUrl url = urlBuilder("/v1/webhooks").build();
        JsonNode data = parseTree(send(() -> authed(url).get().build(), null));
        JsonNode list = data == null ? null : data.get("webhooks");
        if (list == null || list.isNull()) {
            return List.of();
        }
        try {
            return objectMapper.readerForListOf(Webhook.class).readValue(list);
        } catch (IOException e) {
            throw invalidResponse(e);
        }
    }

    /** Deletes a webhook. */
    public void deleteWebhook(String webhookId) throws BillionVerifyException {
        HttpUrl url = urlBuilder("/v1/webhooks/" + id(webhookId)).build();
        parseTree(send(() -> authed(url).delete().build(), null));
    }

    /** See {@link WebhookSignature#verify(String, String, String, String)}. */
    public static boolean verifyWebhookSignature(String payload, String signature, String timestamp, String secret) {
        return WebhookSignature.verify(payload, signature, timestamp, secret);
    }

    // ==================== Domain search ====================

    /**
     * Starts a domain search: the emails published on the site of a domain, each verified. It
     * costs 5 credits per returned email; {@code maxEmails} (1-200) caps the bill.
     */
    public DomainSearch.Created createDomainSearch(String domain, int maxEmails) throws BillionVerifyException {
        return createDomainSearch(domain, maxEmails, null);
    }

    public DomainSearch.Created createDomainSearch(String domain, int maxEmails, DomainSearchOptions options)
            throws BillionVerifyException {
        checkMaxEmails(maxEmails);
        ObjectNode body = objectMapper.createObjectNode().put("domain", domain).put("max_emails", maxEmails);
        if (options != null) {
            if (options.includeRoleBased() != null) {
                body.put("include_role_based", options.includeRoleBased());
            }
            if (options.maxPages() != null) {
                body.put("max_pages", options.maxPages());
            }
        }
        return postJson("/v1/domain/search", body, DomainSearch.Created.class);
    }

    public DomainSearch.Status getDomainSearch(String searchId) throws BillionVerifyException {
        HttpUrl url = urlBuilder("/v1/domain/search/" + id(searchId)).build();
        return parse(send(() -> authed(url).get().build(), null), DomainSearch.Status.class);
    }

    /** Polls every five seconds, for at most ten minutes. */
    public DomainSearch.Status waitForDomainSearch(String searchId) throws BillionVerifyException {
        return waitForDomainSearch(searchId, Duration.ofSeconds(5), Duration.ofMinutes(10));
    }

    /** Polls until the search is completed, completed_with_warning or failed. */
    public DomainSearch.Status waitForDomainSearch(String searchId, Duration pollInterval, Duration maxWait)
            throws BillionVerifyException {
        long deadline = clockNanos.getAsLong() + maxWait.toNanos();
        while (true) {
            DomainSearch.Status status = getDomainSearch(searchId);
            if (status.isFinished()) {
                return status;
            }
            if (clockNanos.getAsLong() >= deadline) {
                throw new TimeoutException("Domain search " + searchId + " did not finish within " + maxWait.toSeconds() + " seconds");
            }
            pause(pollInterval.toMillis());
        }
    }

    /** Uploads a CSV of domains; the results CSV has one row per returned email. */
    public DomainSearch.BatchCreated createDomainSearchBatch(File file) throws BillionVerifyException {
        return createDomainSearchBatch(file, null);
    }

    public DomainSearch.BatchCreated createDomainSearchBatch(File file, DomainSearchOptions options)
            throws BillionVerifyException {
        if (file == null || !file.isFile()) {
            throw new ValidationException("File not found: " + file);
        }
        return uploadMultipart("/v1/domain/search/batch",
            () -> RequestBody.create(file, MediaType.parse(contentType(file.getName()))),
            file.getName(), batchFields(options), DomainSearch.BatchCreated.class);
    }

    public DomainSearch.BatchCreated createDomainSearchBatch(InputStream content, String filename,
                                                             DomainSearchOptions options) throws BillionVerifyException {
        byte[] bytes = readAll(content);
        return uploadMultipart("/v1/domain/search/batch",
            () -> RequestBody.create(bytes, MediaType.parse(contentType(filename))),
            filename, batchFields(options), DomainSearch.BatchCreated.class);
    }

    private Map<String, String> batchFields(DomainSearchOptions options) throws BillionVerifyException {
        Map<String, String> fields = new java.util.LinkedHashMap<>();
        if (options == null) {
            return fields;
        }
        if (options.maxEmails() != null) {
            checkMaxEmails(options.maxEmails());
            fields.put("max_emails", String.valueOf(options.maxEmails()));
        }
        if (options.includeRoleBased() != null) {
            fields.put("include_role_based", String.valueOf(options.includeRoleBased()));
        }
        if (options.maxPages() != null) {
            fields.put("max_pages", String.valueOf(options.maxPages()));
        }
        if (options.columnMap() != null) {
            try {
                fields.put("column_map", objectMapper.writeValueAsString(options.columnMap()));
            } catch (JsonProcessingException e) {
                throw new ValidationException("Invalid column map: " + e.getMessage());
            }
        }
        return fields;
    }

    /** One page of batches. Any argument may be {@code null}. */
    public DomainSearch.BatchPage listDomainSearchBatches(Integer limit, String status, String cursor)
            throws BillionVerifyException {
        HttpUrl.Builder url = urlBuilder("/v1/domain/search/batch");
        if (limit != null) {
            url.addQueryParameter("limit", String.valueOf(limit));
        }
        if (status != null) {
            url.addQueryParameter("status", status);
        }
        if (cursor != null) {
            url.addQueryParameter("cursor", cursor);
        }
        HttpUrl built = url.build();
        return parse(send(() -> authed(built).get().build(), null), DomainSearch.BatchPage.class);
    }

    public DomainSearch.BatchStatus getDomainSearchBatch(String batchId) throws BillionVerifyException {
        HttpUrl url = urlBuilder("/v1/domain/search/batch/" + id(batchId)).build();
        return parse(send(() -> authed(url).get().build(), null), DomainSearch.BatchStatus.class);
    }

    /** The results CSV of a finished batch. Before the batch ends the API answers 409. */
    public byte[] downloadDomainSearchBatchResults(String batchId) throws BillionVerifyException {
        return download(urlBuilder("/v1/domain/search/batch/" + id(batchId) + "/results").build());
    }

    private static void checkMaxEmails(int maxEmails) throws ValidationException {
        if (maxEmails < 1 || maxEmails > 200) {
            throw new ValidationException("maxEmails must be between 1 and 200");
        }
    }

    // ==================== HTTP plumbing ====================

    /** What one HTTP exchange produced. */
    private record Raw(int status, Headers headers, byte[] body) {
        String text() {
            return new String(body, StandardCharsets.UTF_8);
        }
    }

    private HttpUrl.Builder urlBuilder(String path) {
        HttpUrl parsed = HttpUrl.parse(baseUrl + path);
        if (parsed == null) {
            throw new IllegalArgumentException("Invalid base URL: " + baseUrl);
        }
        return parsed.newBuilder();
    }

    private Request.Builder newRequest(String path, boolean auth) {
        Request.Builder builder = new Request.Builder().url(urlBuilder(path).build());
        return decorate(builder, auth);
    }

    private Request.Builder authed(HttpUrl url) {
        return decorate(new Request.Builder().url(url), true);
    }

    private Request.Builder decorate(Request.Builder builder, boolean auth) {
        builder.header("User-Agent", USER_AGENT).header("Accept", "application/json");
        if (auth) {
            builder.header("BV-API-KEY", apiKey);
        }
        return builder;
    }

    private <T> T postJson(String path, ObjectNode body, Class<T> type) throws BillionVerifyException {
        HttpUrl url = urlBuilder(path).build();
        String json = body.toString();
        return parse(send(() -> authed(url).post(RequestBody.create(json, JSON)).build(), null), type);
    }

    private <T> T uploadMultipart(String path, Supplier<RequestBody> file, String filename, Map<String, String> fields,
                                  Class<T> type) throws BillionVerifyException {
        HttpUrl url = urlBuilder(path).build();
        Supplier<Request> factory = () -> {
            MultipartBody.Builder multipart = new MultipartBody.Builder().setType(MultipartBody.FORM)
                .addFormDataPart("file", filename, file.get());
            fields.forEach(multipart::addFormDataPart);
            return authed(url).post(multipart.build()).build();
        };
        return parse(send(factory, null), type);
    }

    /** Sends a request, retrying 429, 500, 502 and 503 up to {@code retries} attempts in total. */
    private Raw send(Supplier<Request> factory, Duration readTimeout) throws BillionVerifyException {
        OkHttpClient client = readTimeout == null ? httpClient : httpClient.newBuilder().readTimeout(readTimeout).build();
        for (int attempt = 1; ; attempt++) {
            Raw raw = exchange(client, factory.get());
            if (RETRYABLE.contains(raw.status()) && attempt < retries) {
                int retryAfter = retryAfter(raw.headers());
                long seconds = raw.status() == 429 && retryAfter > 0 ? retryAfter : (1L << attempt);
                pause(seconds * 1000);
                continue;
            }
            return raw;
        }
    }

    private Raw exchange(OkHttpClient client, Request request) throws BillionVerifyException {
        try (Response response = client.newCall(request).execute()) {
            ResponseBody body = response.body();
            return new Raw(response.code(), response.headers(), body == null ? new byte[0] : body.bytes());
        } catch (SocketTimeoutException e) {
            throw new TimeoutException("Request timed out: " + e.getMessage());
        } catch (IOException e) {
            throw new BillionVerifyException("Network error: " + e.getMessage(), "NETWORK_ERROR", 0);
        }
    }

    /** GET that returns the body, following redirects without sending the API key to another host. */
    private byte[] download(HttpUrl first) throws BillionVerifyException {
        HttpUrl url = first;
        boolean auth = true;
        for (int hop = 0; hop <= MAX_REDIRECTS; hop++) {
            HttpUrl target = url;
            boolean withKey = auth;
            Raw raw = send(() -> decorate(new Request.Builder().url(target), withKey).get().build(), null);
            if (raw.status() >= 200 && raw.status() < 300) {
                return raw.body();
            }
            String location = raw.headers().get("Location");
            if (REDIRECTS.contains(raw.status()) && location != null) {
                HttpUrl next = url.resolve(location);
                if (next == null) {
                    throw new BillionVerifyException("Invalid redirect location", "INVALID_RESPONSE", raw.status());
                }
                auth = auth && sameOrigin(next, first);
                url = next;
                continue;
            }
            throw error(raw);
        }
        throw new BillionVerifyException("Too many redirects", "TOO_MANY_REDIRECTS", 0);
    }

    private static boolean sameOrigin(HttpUrl a, HttpUrl b) {
        return a.scheme().equals(b.scheme()) && a.host().equals(b.host()) && a.port() == b.port();
    }

    private <T> T parse(Raw raw, Class<T> type) throws BillionVerifyException {
        JsonNode data = parseTree(raw);
        if (data == null || data.isNull()) {
            return null;
        }
        try {
            return objectMapper.treeToValue(data, type);
        } catch (JsonProcessingException e) {
            throw invalidResponse(e);
        }
    }

    /** Raises for an error status; otherwise returns the envelope's {@code data} (or the body without an envelope). */
    private JsonNode parseTree(Raw raw) throws BillionVerifyException {
        if (raw.status() < 200 || raw.status() >= 300) {
            throw error(raw);
        }
        if (raw.status() == 204 || raw.body().length == 0) {
            return null;
        }
        try {
            JsonNode root = objectMapper.readTree(raw.body());
            if (root != null && root.isObject() && root.has("success") && root.has("data")) {
                return root.get("data");
            }
            return root;
        } catch (IOException e) {
            throw invalidResponse(e);
        }
    }

    private BillionVerifyException invalidResponse(Exception e) {
        return new BillionVerifyException("Invalid response: " + e.getMessage(), "INVALID_RESPONSE", 0);
    }

    private BillionVerifyException error(Raw raw) {
        String message = "HTTP " + raw.status();
        String code = "UNKNOWN_ERROR";
        String details = null;
        try {
            JsonNode root = objectMapper.readTree(raw.body());
            if (root != null && root.isObject()) {
                JsonNode error = root.get("error");
                if (error != null && error.isObject()) {
                    message = text(error, "message", text(root, "message", message));
                    code = text(error, "code", code);
                    details = text(error, "details", text(error, "description", null));
                } else {
                    message = text(root, "message", message);
                }
            }
        } catch (IOException | RuntimeException ignored) {
            // the body is not JSON; keep the status text
        }
        return switch (raw.status()) {
            case 400 -> new ValidationException(message, details);
            case 401 -> new AuthenticationException(message);
            case 402 -> new InsufficientCreditsException(message);
            case 404 -> new NotFoundException(message);
            case 429 -> new RateLimitException(message, retryAfter(raw.headers()));
            default -> new BillionVerifyException(message, code, raw.status(), details);
        };
    }

    private static String text(JsonNode node, String field, String fallback) {
        JsonNode value = node.get(field);
        return value != null && value.isTextual() ? value.asText() : fallback;
    }

    private static int retryAfter(Headers headers) {
        String value = headers.get("Retry-After");
        if (value == null) {
            return 0;
        }
        try {
            return Math.max(0, Integer.parseInt(value.trim()));
        } catch (NumberFormatException e) {
            return 0;
        }
    }

    private void pause(long millis) throws BillionVerifyException {
        try {
            sleeper.sleep(millis);
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new BillionVerifyException("Interrupted while waiting", "INTERRUPTED", 0);
        }
    }

    private static String id(String value) throws IllegalArgumentException {
        if (value == null || value.isEmpty()) {
            throw new IllegalArgumentException("id is required");
        }
        return java.net.URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private static byte[] readAll(InputStream in) throws ValidationException {
        if (in == null) {
            throw new ValidationException("content is required");
        }
        try (in) {
            return in.readAllBytes();
        } catch (IOException e) {
            throw new ValidationException("Could not read the file: " + e.getMessage());
        }
    }

    private static String contentType(String filename) {
        String name = filename == null ? "" : filename.toLowerCase(java.util.Locale.ROOT);
        if (name.endsWith(".csv")) {
            return "text/csv";
        }
        if (name.endsWith(".txt")) {
            return "text/plain";
        }
        if (name.endsWith(".xlsx")) {
            return "application/vnd.openxmlformats-officedocument.spreadsheetml.sheet";
        }
        return "application/octet-stream";
    }

    @Override
    public void close() {
        httpClient.dispatcher().executorService().shutdown();
        httpClient.connectionPool().evictAll();
    }

    /** Waits; replaced in tests so retries and polling take no real time. */
    @FunctionalInterface
    interface Sleeper {
        void sleep(long millis) throws InterruptedException;
    }

    public static class Builder {
        private final String apiKey;
        private String baseUrl;
        private Duration timeout;
        private int retries;
        private Sleeper sleeper;
        private java.util.function.LongSupplier clockNanos;

        private Builder(String apiKey) {
            if (apiKey == null || apiKey.isBlank()) {
                throw new IllegalArgumentException("API key is required");
            }
            this.apiKey = apiKey;
        }

        /** Defaults to {@code https://api.billionverify.com}; a trailing {@code /v1} is accepted. */
        public Builder baseUrl(String baseUrl) {
            this.baseUrl = baseUrl;
            return this;
        }

        /** Connect, read and write timeout; default 30 seconds. */
        public Builder timeout(Duration timeout) {
            this.timeout = timeout;
            return this;
        }

        /** Total attempts for 429, 500, 502 and 503 responses; default 3. */
        public Builder retries(int retries) {
            this.retries = retries;
            return this;
        }

        Builder sleeper(Sleeper sleeper) {
            this.sleeper = sleeper;
            return this;
        }

        Builder clockNanos(java.util.function.LongSupplier clockNanos) {
            this.clockNanos = clockNanos;
            return this;
        }

        public BillionVerifyClient build() {
            return new BillionVerifyClient(this);
        }
    }
}
