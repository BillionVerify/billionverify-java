package com.billionverify.sdk;

import com.billionverify.sdk.exception.*;
import com.billionverify.sdk.model.*;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import okhttp3.mockwebserver.MockResponse;
import okhttp3.mockwebserver.MockWebServer;
import okhttp3.mockwebserver.RecordedRequest;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;

import java.io.ByteArrayInputStream;
import java.io.File;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.*;

class BillionVerifyClientTest {
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private MockWebServer server;
    private BillionVerifyClient client;
    private final List<Long> sleeps = new ArrayList<>();

    @BeforeEach
    void setUp() throws IOException {
        server = new MockWebServer();
        server.start();
        client = clientWithRetries(3);
    }

    @AfterEach
    void tearDown() throws IOException {
        client.close();
        server.shutdown();
    }

    private BillionVerifyClient clientWithRetries(int retries) {
        return BillionVerifyClient.builder("test-key")
            .baseUrl(server.url("/").toString())
            .timeout(Duration.ofSeconds(10))
            .retries(retries)
            .sleeper(sleeps::add)
            .build();
    }

    private static MockResponse ok(String dataJson) {
        return new MockResponse().setHeader("Content-Type", "application/json")
            .setBody("{\"success\":true,\"code\":\"0\",\"message\":\"Success\",\"data\":" + dataJson + "}");
    }

    private static MockResponse fail(int status, String code, String message) {
        return new MockResponse().setResponseCode(status).setHeader("Content-Type", "application/json")
            .setBody("{\"success\":false,\"code\":\"" + status + "\",\"message\":\"" + message
                + "\",\"error\":{\"code\":\"" + code + "\",\"message\":\"" + message + "\"}}");
    }

    private JsonNode bodyOf(RecordedRequest request) throws IOException {
        return MAPPER.readTree(request.getBody().readUtf8());
    }

    // ---------------------------------------------------------------- builder

    @Test
    void builderRequiresApiKey() {
        assertThrows(IllegalArgumentException.class, () -> BillionVerifyClient.builder("").build());
        assertThrows(IllegalArgumentException.class, () -> BillionVerifyClient.builder(" ").build());
        assertThrows(IllegalArgumentException.class, () -> BillionVerifyClient.builder(null).build());
    }

    @Test
    void baseUrlWithTrailingV1IsAccepted() throws Exception {
        server.enqueue(ok("{\"credits_balance\":5}"));
        String base = server.url("/v1/").toString();
        try (var c = BillionVerifyClient.builder("k").baseUrl(base).build()) {
            assertEquals(5, c.getCredits().creditsBalance());
        }
        assertEquals("/v1/credits", server.takeRequest().getPath());
    }

    // ----------------------------------------------------------- verification

    @Test
    void verifySendsHeadersAndOnlyTheEmail() throws Exception {
        server.enqueue(ok("""
            {"email":"user@example.com","status":"valid","score":0.95,"is_deliverable":true,
             "check_smtp":true,"verification_mode":"smtp","retryable":false,"risk_reasons":["x"],
             "domain_reputation":{"is_listed":false,"checked":true,"advisory":["a"]},"unknown_new_field":1}
            """));

        VerificationResult result = client.verify("user@example.com");

        RecordedRequest request = server.takeRequest();
        assertEquals("POST", request.getMethod());
        assertEquals("/v1/verify/single", request.getPath());
        assertEquals("test-key", request.getHeader("BV-API-KEY"));
        assertNull(request.getHeader("EV-API-KEY"));
        assertTrue(request.getHeader("User-Agent").startsWith("billionverify-java/"));
        assertTrue(request.getHeader("Content-Type").startsWith("application/json"));
        JsonNode body = MAPPER.readTree(request.getBody().readUtf8());
        assertEquals("user@example.com", body.get("email").asText());
        assertEquals(1, body.size());

        assertEquals(Status.VALID, result.status());
        assertEquals(0.95, result.score());
        assertTrue(result.isDeliverable());
        assertTrue(result.checkSmtp());
        assertEquals("smtp", result.verificationMode());
        assertEquals(List.of("x"), result.riskReasons());
        assertFalse(result.domainReputation().isListed());
        assertEquals(List.of("a"), result.domainReputation().advisory());
    }

    @Test
    void verifySendsEveryOptionGiven() throws Exception {
        server.enqueue(ok("{\"email\":\"a@b.co\",\"status\":\"unknown\"}"));
        client.verify("a@b.co", VerifyOptions.builder().checkSmtp(false).forceRefresh(true).includeDomainReputation(true).build());
        JsonNode body = bodyOf(server.takeRequest());
        assertFalse(body.get("check_smtp").asBoolean());
        assertTrue(body.get("force_refresh").asBoolean());
        assertTrue(body.get("include_domain_reputation").asBoolean());
    }

    @Test
    void verifyBatchParsesBucketsAndRetryLists() throws Exception {
        server.enqueue(ok("""
            {"results":[{"email":"a@b.co","status":"valid"},{"email":"c@d.co","status":"invalid"}],
             "total_emails":2,"valid_emails":1,"invalid_emails":1,"credits_used":2,"process_time":1500,
             "retryable_emails":["c@d.co"],"deliverability_buckets":{"strict_deliverable":1,"not_deliverable":1}}
            """));
        BatchVerifyResponse batch = client.verifyBatch(List.of("a@b.co", "c@d.co"));
        assertEquals("/v1/verify/bulk", server.takeRequest().getPath());
        assertEquals(2, batch.totalEmails());
        assertEquals(Status.INVALID, batch.results().get(1).status());
        assertEquals(List.of("c@d.co"), batch.retryableEmails());
        assertEquals(1, batch.deliverabilityBuckets().strictDeliverable());
    }

    @Test
    void verifyBatchRefusesMoreThanFiftyWithoutARequest() {
        List<String> emails = new ArrayList<>();
        for (int i = 0; i < 51; i++) {
            emails.add("u" + i + "@x.co");
        }
        ValidationException e = assertThrows(ValidationException.class, () -> client.verifyBatch(emails));
        assertTrue(e.getMessage().contains("50"));
        assertEquals(0, server.getRequestCount());
    }

    @Test
    void checkDisposablePostAndQuery() throws Exception {
        server.enqueue(ok("{\"email\":\"x@mailinator.com\",\"domain\":\"mailinator.com\",\"is_disposable\":true}"));
        server.enqueue(ok("{\"email\":\"x+t@mailinator.com\",\"is_disposable\":true}"));
        assertTrue(client.checkDisposable("x@mailinator.com").isDisposable());
        RecordedRequest post = server.takeRequest();
        assertEquals("POST", post.getMethod());
        assertEquals("/v1/verify/disposable", post.getPath());
        assertTrue(client.checkDisposableViaQuery("x+t@mailinator.com").isDisposable());
        RecordedRequest get = server.takeRequest();
        assertEquals("GET", get.getMethod());
        assertEquals("/v1/verify/disposable?email=x%2Bt%40mailinator.com", get.getPath());
    }

    // ----------------------------------------------------------------- files

    @Test
    void uploadFileSendsMultipartFields(@TempDir Path dir) throws Exception {
        File file = dir.resolve("emails.csv").toFile();
        Files.writeString(file.toPath(), "email\na@b.co\n");
        server.enqueue(ok("{\"task_id\":\"job-1\",\"status\":\"pending\",\"file_size\":13,\"unique_emails\":1,\"email_column_candidates\":[\"email\"]}"));

        FileUploadResponse response = client.uploadFile(file,
            FileUploadOptions.builder().checkSmtp(false).emailColumn("email").preserveOriginal(true).build());

        RecordedRequest request = server.takeRequest();
        assertEquals("/v1/verify/file", request.getPath());
        assertEquals("test-key", request.getHeader("BV-API-KEY"));
        assertTrue(request.getHeader("Content-Type").startsWith("multipart/form-data"));
        String body = request.getBody().readUtf8();
        assertTrue(body.contains("name=\"file\"; filename=\"emails.csv\""));
        assertTrue(body.contains("Content-Type: text/csv"));
        assertTrue(body.contains("email\na@b.co\n"));
        assertTrue(body.contains("name=\"check_smtp\"\r\nContent-Length: 5\r\n\r\nfalse"));
        assertTrue(body.contains("name=\"email_column\""));
        assertTrue(body.contains("name=\"preserve_original\""));
        assertEquals("job-1", response.taskId());
        assertEquals(List.of("email"), response.emailColumnCandidates());
    }

    @Test
    void uploadFileFromStreamAndMissingFile() throws Exception {
        server.enqueue(ok("{\"task_id\":\"j\"}"));
        assertEquals("j", client.uploadFile(new ByteArrayInputStream("a@b.co\n".getBytes(StandardCharsets.UTF_8)), "list.txt", null).taskId());
        assertTrue(server.takeRequest().getBody().readUtf8().contains("filename=\"list.txt\""));
        assertThrows(ValidationException.class, () -> client.uploadFile(new File("/nonexistent/x.csv")));
    }

    @Test
    void fileJobStatusAndLongPolling() throws Exception {
        server.enqueue(ok("{\"task_id\":\"job-1\",\"status\":\"running\",\"progress\":40,\"credits_used\":7,\"deliverability_buckets\":{\"unknown\":2},\"runtime_hints\":{\"inflight_batches\":4}}"));
        server.enqueue(ok("{\"task_id\":\"job-1\",\"status\":\"completed\"}"));

        FileJobResponse running = client.getFileJobStatus("job-1");
        assertEquals("/v1/verify/file/job-1", server.takeRequest().getPath());
        assertEquals(40, running.progress());
        assertEquals(2, running.deliverabilityBuckets().unknown());
        assertEquals(4, running.runtimeHints().inflightBatches());
        assertFalse(running.isSettled());

        assertTrue(client.getFileJobStatus("job-1", 60).isSettled());
        assertEquals("/v1/verify/file/job-1?timeout=60", server.takeRequest().getPath());

        server.enqueue(ok("{\"task_id\":\"job-1\",\"status\":\"completed\",\"file_name\":\"emails.csv\"}"));
        assertEquals("emails.csv", client.getFileJobStatus("job-1", 90).fileName());
        assertEquals("/v1/verify/file/job-1?timeout=90", server.takeRequest().getPath());

        assertThrows(ValidationException.class, () -> client.getFileJobStatus("job-1", 91));
        assertThrows(ValidationException.class, () -> client.getFileJobStatus("job-1", -1));
    }

    @Test
    void pathIdsAreEscaped() throws Exception {
        server.enqueue(ok("{\"status\":\"running\"}"));
        client.getFileJobStatus("a/b c");
        assertEquals("/v1/verify/file/a%2Fb%20c", server.takeRequest().getPath());
    }

    @Test
    void waitForFileJobCompletionPollsUntilSettled() throws Exception {
        server.enqueue(ok("{\"status\":\"running\"}"));
        server.enqueue(ok("{\"status\":\"merging\"}"));
        server.enqueue(ok("{\"status\":\"completed_with_warning\"}"));
        FileJobResponse done = client.waitForFileJobCompletion("job-1");
        assertEquals("completed_with_warning", done.status());
        assertEquals(3, server.getRequestCount());
        assertEquals(List.of(1000L, 1000L), sleeps);
    }

    @Test
    void waitForFileJobCompletionTimesOut() {
        long[] now = {0};
        BillionVerifyClient c = BillionVerifyClient.builder("k").baseUrl(server.url("/").toString())
            .sleeper(ms -> now[0] += ms * 1_000_000L).clockNanos(() -> now[0]).build();
        for (int i = 0; i < 20; i++) {
            server.enqueue(ok("{\"status\":\"running\"}"));
        }
        assertThrows(TimeoutException.class, () -> c.waitForFileJobCompletion("job-1", Duration.ofSeconds(5)));
        c.close();
    }

    @Test
    void downloadFileResultsWithFilters() throws Exception {
        server.enqueue(new MockResponse().setBody("email,status\na@b.co,valid\n"));
        byte[] csv = client.downloadFileResults("job-1",
            ResultFilters.builder().valid(true).risky(true).invalid(false).build());
        RecordedRequest request = server.takeRequest();
        assertEquals("/v1/verify/file/job-1/results?valid=true&risky=true", request.getPath());
        assertEquals("test-key", request.getHeader("BV-API-KEY"));
        assertEquals("email,status\na@b.co,valid\n", new String(csv, StandardCharsets.UTF_8));
    }

    @Test
    void downloadDoesNotSendTheApiKeyToAnotherHost() throws Exception {
        try (MockWebServer storage = new MockWebServer()) {
            storage.start();
            storage.enqueue(new MockResponse().setBody("csv-data"));
            server.enqueue(new MockResponse().setResponseCode(307)
                .setHeader("Location", storage.url("/r/job-1.csv?sig=abc").toString().replace("localhost", "127.0.0.1")));

            byte[] csv = client.downloadFileResults("job-1");

            assertEquals("csv-data", new String(csv, StandardCharsets.UTF_8));
            RecordedRequest second = storage.takeRequest();
            assertEquals("/r/job-1.csv?sig=abc", second.getPath());
            assertNull(second.getHeader("BV-API-KEY"));
        }
    }

    @Test
    void downloadKeepsTheApiKeyOnASameHostRedirect() throws Exception {
        server.enqueue(new MockResponse().setResponseCode(307).setHeader("Location", "/v1/files/x"));
        server.enqueue(new MockResponse().setBody("ok"));
        assertEquals("ok", new String(client.downloadFileResults("job-1"), StandardCharsets.UTF_8));
        server.takeRequest();
        RecordedRequest second = server.takeRequest();
        assertEquals("/v1/files/x", second.getPath());
        assertEquals("test-key", second.getHeader("BV-API-KEY"));
    }

    @Test
    void downloadGivesUpAfterTooManyRedirects() {
        for (int i = 0; i < 10; i++) {
            server.enqueue(new MockResponse().setResponseCode(307).setHeader("Location", "/v1/verify/file/job-1/results"));
        }
        BillionVerifyException e = assertThrows(BillionVerifyException.class, () -> client.downloadFileResults("job-1"));
        assertEquals("TOO_MANY_REDIRECTS", e.getErrorCode());
    }

    @Test
    void getFileResultsUrlCarriesTheFilters() throws Exception {
        String url = client.getFileResultsUrl("job-1", ResultFilters.builder().role(true).build());
        assertTrue(url.endsWith("/v1/verify/file/job-1/results?role=true"));
    }

    @Test
    void resumeJob() throws Exception {
        server.enqueue(ok("{\"task_id\":\"job-1\",\"status\":\"processing\"}"));
        assertEquals("processing", client.resumeJob("job-1").status());
        RecordedRequest request = server.takeRequest();
        assertEquals("POST", request.getMethod());
        assertEquals("/v1/jobs/job-1/resume", request.getPath());
    }

    // ---------------------------------------------------------------- account

    @Test
    void credits() throws Exception {
        server.enqueue(ok("{\"account_id\":\"abc\",\"credits_balance\":9500,\"credits_consumed\":500,\"credits_added\":10000}"));
        CreditsResponse credits = client.getCredits();
        assertEquals(9500, credits.creditsBalance());
        assertEquals("abc", credits.accountId());
    }

    @Test
    void webhooks() throws Exception {
        server.enqueue(ok("{\"id\":\"w1\",\"url\":\"https://x.test/h\",\"events\":[\"file.completed\"],\"secret\":\"s3cret\",\"is_active\":true}"));
        server.enqueue(ok("{\"webhooks\":[{\"id\":\"w1\",\"url\":\"https://x.test/h\",\"last_delivery_status\":\"success\",\"last_error\":null}],\"total\":1}"));
        server.enqueue(ok("{\"message\":\"Webhook deleted successfully\",\"webhook_id\":\"w1\"}"));

        Webhook created = client.createWebhook("https://x.test/h", List.of(WebhookEvent.FILE_COMPLETED));
        JsonNode body = bodyOf(server.takeRequest());
        assertEquals("https://x.test/h", body.get("url").asText());
        assertEquals("file.completed", body.get("events").get(0).asText());
        assertEquals("s3cret", created.secret());

        List<Webhook> list = client.listWebhooks();
        assertEquals(1, list.size());
        assertEquals("success", list.get(0).lastDeliveryStatus());
        assertNull(list.get(0).lastError());

        client.deleteWebhook("w1");
        server.takeRequest();
        RecordedRequest delete = server.takeRequest();
        assertEquals("DELETE", delete.getMethod());
        assertEquals("/v1/webhooks/w1", delete.getPath());
    }

    // ----------------------------------------------------------- domain search

    @Test
    void createDomainSearch() throws Exception {
        server.enqueue(ok("{\"search_id\":\"s1\",\"status\":\"queued\",\"credits_reserved\":50}").setResponseCode(202));
        DomainSearch.Created created = client.createDomainSearch("example.com", 10,
            DomainSearchOptions.builder().includeRoleBased(false).maxPages(50).build());
        JsonNode body = bodyOf(server.takeRequest());
        assertEquals("example.com", body.get("domain").asText());
        assertEquals(10, body.get("max_emails").asInt());
        assertFalse(body.get("include_role_based").asBoolean());
        assertEquals(50, body.get("max_pages").asInt());
        assertEquals("s1", created.searchId());
        assertEquals(50, created.creditsReserved());

        assertThrows(ValidationException.class, () -> client.createDomainSearch("example.com", 0));
        assertThrows(ValidationException.class, () -> client.createDomainSearch("example.com", 201));
    }

    @Test
    void waitForDomainSearch() throws Exception {
        server.enqueue(ok("{\"search_id\":\"s1\",\"status\":\"queued\"}"));
        server.enqueue(ok("{\"search_id\":\"s1\",\"status\":\"completed\",\"credits_charged\":5,\"result\":{\"emails\":[{\"email\":\"a@example.com\"}]}}"));
        DomainSearch.Status done = client.waitForDomainSearch("s1");
        assertEquals("/v1/domain/search/s1", server.takeRequest().getPath());
        assertEquals("a@example.com", done.result().get("emails").get(0).get("email").asText());
        assertEquals(5, done.creditsCharged());
        assertEquals(List.of(5000L), sleeps);
    }

    @Test
    void domainSearchBatchLifecycle(@TempDir Path dir) throws Exception {
        File file = dir.resolve("domains.csv").toFile();
        Files.writeString(file.toPath(), "domain\nexample.com\n");
        server.enqueue(ok("{\"batch_id\":\"b1\",\"status\":\"queued\",\"total_rows\":1}").setResponseCode(202));
        DomainSearch.BatchCreated created = client.createDomainSearchBatch(file,
            DomainSearchOptions.builder().maxEmails(5).includeRoleBased(false).maxPages(20)
                .columnMap(Map.of("domain", "Company Website")).build());
        String body = server.takeRequest().getBody().readUtf8();
        assertEquals("b1", created.batchId());
        assertTrue(body.contains("name=\"max_emails\""));
        assertTrue(body.contains("name=\"column_map\""));
        assertTrue(body.contains("{\"domain\":\"Company Website\"}"));
        assertTrue(body.contains("domain\nexample.com\n"));

        server.enqueue(ok("{\"items\":[{\"task_id\":\"job-1\",\"status\":\"completed\",\"file_name\":\"emails.csv\",\"valid_emails\":8}],\"has_more\":true,\"next_cursor\":\"j2\"}"));
        FileJobPage jobs = client.listFileJobs(5, "completed", "j1");
        assertEquals("/v1/verify/file?limit=5&status=completed&cursor=j1", server.takeRequest().getPath());
        assertEquals("emails.csv", jobs.items().get(0).fileName());
        assertEquals(8, jobs.items().get(0).validEmails());
        assertTrue(jobs.hasMore());
        assertEquals("j2", jobs.nextCursor());

        server.enqueue(ok("{\"items\":[{\"batch_id\":\"b1\"}],\"has_more\":true,\"next_cursor\":\"c2\"}"));
        DomainSearch.BatchPage page = client.listDomainSearchBatches(5, "completed", "c1");
        assertEquals("/v1/domain/search/batch?limit=5&status=completed&cursor=c1", server.takeRequest().getPath());
        assertTrue(page.hasMore());
        assertEquals("c2", page.nextCursor());

        server.enqueue(ok("{\"batch_id\":\"b1\",\"status\":\"running\",\"progress\":{\"total_rows\":4,\"processed\":3},\"credits_charged\":15}"));
        DomainSearch.BatchStatus status = client.getDomainSearchBatch("b1");
        assertEquals(3, status.progress().processed());
        assertEquals(15, status.creditsCharged());

        server.enqueue(new MockResponse().setBody("row_no,domain\n1,example.com\n"));
        assertEquals("row_no,domain\n1,example.com\n",
            new String(client.downloadDomainSearchBatchResults("b1"), StandardCharsets.UTF_8));
    }

    @Test
    void batchResultsNotReadyIsA409() {
        server.enqueue(fail(409, "NOT_READY", "Results are not ready yet"));
        BillionVerifyException e = assertThrows(BillionVerifyException.class, () -> client.downloadDomainSearchBatchResults("b1"));
        assertEquals(409, e.getStatusCode());
        assertEquals("NOT_READY", e.getErrorCode());
    }

    // ------------------------------------------------------------------ health

    @Test
    void healthCheckHasNoEnvelopeAndNoKey() throws Exception {
        server.enqueue(new MockResponse().setHeader("Content-Type", "application/json").setBody("{\"status\":\"ok\",\"time\":1705319400}"));
        HealthResponse health = client.healthCheck();
        RecordedRequest request = server.takeRequest();
        assertEquals("/health", request.getPath());
        assertNull(request.getHeader("BV-API-KEY"));
        assertEquals("ok", health.status());
        assertEquals(1705319400L, health.time());
    }

    // ------------------------------------------------------------------ errors

    @Test
    void errorStatusesMapToExceptions() {
        Object[][] cases = {
            {400, ValidationException.class, "INVALID_REQUEST"},
            {401, AuthenticationException.class, "INVALID_API_KEY"},
            {402, InsufficientCreditsException.class, "INSUFFICIENT_CREDITS"},
            {404, NotFoundException.class, "NOT_FOUND"},
        };
        for (Object[] c : cases) {
            server.enqueue(fail((Integer) c[0], "SERVER_CODE", "boom " + c[0]));
            BillionVerifyException e = (BillionVerifyException) assertThrows((Class<? extends Throwable>) c[1], () -> client.getCredits());
            assertEquals(c[0], e.getStatusCode());
            assertEquals("boom " + c[0], e.getMessage());
            assertEquals(c[2], e.getErrorCode());
        }
    }

    @Test
    void otherStatusesKeepTheServerCode() {
        server.enqueue(fail(418, "TEAPOT", "short and stout"));
        BillionVerifyException e = assertThrows(BillionVerifyException.class, () -> client.getCredits());
        assertEquals(418, e.getStatusCode());
        assertEquals("TEAPOT", e.getErrorCode());
        assertEquals("short and stout", e.getMessage());
    }

    @Test
    void errorWithoutAJsonBody() {
        server.enqueue(new MockResponse().setResponseCode(418).setBody("teapot"));
        BillionVerifyException e = assertThrows(BillionVerifyException.class, () -> client.getCredits());
        assertEquals(418, e.getStatusCode());
        assertEquals("UNKNOWN_ERROR", e.getErrorCode());
    }

    @Test
    void retriesA429UsingRetryAfter() throws Exception {
        server.enqueue(fail(429, "RATE_LIMIT_EXCEEDED", "slow down").setHeader("Retry-After", "7"));
        server.enqueue(ok("{\"credits_balance\":1}"));
        assertEquals(1, client.getCredits().creditsBalance());
        assertEquals(List.of(7000L), sleeps);
    }

    @Test
    void retriesServerErrorsWithExponentialBackoff() throws Exception {
        server.enqueue(fail(503, "X", "down"));
        server.enqueue(fail(502, "X", "down"));
        server.enqueue(ok("{\"credits_balance\":2}"));
        assertEquals(2, client.getCredits().creditsBalance());
        assertEquals(List.of(2000L, 4000L), sleeps);
    }

    @Test
    void givesUpAfterTheConfiguredAttempts() {
        for (int i = 0; i < 3; i++) {
            server.enqueue(fail(429, "RATE_LIMIT_EXCEEDED", "slow").setHeader("Retry-After", "3"));
        }
        RateLimitException e = assertThrows(RateLimitException.class, () -> client.getCredits());
        assertEquals(3, e.getRetryAfter());
        assertEquals(429, e.getStatusCode());
        assertEquals(3, server.getRequestCount());
        assertEquals(List.of(3000L, 3000L), sleeps);
    }

    @Test
    void serverErrorAfterRetriesIsTheBaseException() throws Exception {
        try (var c = clientWithRetries(2)) {
            server.enqueue(fail(500, "INTERNAL", "oops"));
            server.enqueue(fail(500, "INTERNAL", "oops"));
            BillionVerifyException e = assertThrows(BillionVerifyException.class, c::getCredits);
            assertEquals(500, e.getStatusCode());
            assertEquals("INTERNAL", e.getErrorCode());
        }
    }

    @Test
    void clientErrorsAreNotRetried() {
        server.enqueue(fail(401, "INVALID_API_KEY", "bad key"));
        assertThrows(AuthenticationException.class, () -> client.getCredits());
        assertEquals(1, server.getRequestCount());
    }

    @Test
    void networkAndTimeoutErrors() throws Exception {
        server.shutdown();
        BillionVerifyException e = assertThrows(BillionVerifyException.class, () -> client.getCredits());
        assertEquals("NETWORK_ERROR", e.getErrorCode());
        assertEquals(0, e.getStatusCode());
        server = new MockWebServer();
        server.start();
    }

    @Test
    void aSlowServerIsATimeout() throws Exception {
        try (var c = BillionVerifyClient.builder("k").baseUrl(server.url("/").toString()).timeout(Duration.ofMillis(200)).retries(1).build()) {
            server.enqueue(ok("{}").setBodyDelay(2, java.util.concurrent.TimeUnit.SECONDS));
            assertThrows(TimeoutException.class, c::getCredits);
        }
    }

    @Test
    void anEmptyBodyIsNull() throws Exception {
        server.enqueue(new MockResponse().setResponseCode(204));
        client.deleteWebhook("w1");
        server.enqueue(new MockResponse().setBody("<html>"));
        assertEquals("INVALID_RESPONSE", assertThrows(BillionVerifyException.class, () -> client.getCredits()).getErrorCode());
    }
}
