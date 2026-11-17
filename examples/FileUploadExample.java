package examples;

import com.billionverify.sdk.BillionVerifyClient;
import com.billionverify.sdk.model.FileJobResponse;
import com.billionverify.sdk.model.FileUploadOptions;
import com.billionverify.sdk.model.FileUploadResponse;
import com.billionverify.sdk.model.ResultFilters;

import java.io.File;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.Duration;

/** Verify a whole file: upload, wait, download the good addresses. */
public class FileUploadExample {
    public static void main(String[] args) throws Exception {
        try (var client = BillionVerifyClient.builder(System.getenv("BILLIONVERIFY_API_KEY")).build()) {
            FileUploadResponse upload = client.uploadFile(new File("emails.csv"),
                FileUploadOptions.builder().emailColumn("email").preserveOriginal(true).build());
            System.out.println("Job " + upload.taskId() + " (" + upload.status() + ")");

            FileJobResponse job = client.waitForFileJobCompletion(upload.taskId(), Duration.ofMinutes(30));
            System.out.printf("%s: %d valid, %d invalid, %d credits%n",
                job.status(), job.validEmails(), job.invalidEmails(), job.creditsUsed());

            byte[] csv = client.downloadFileResults(upload.taskId(),
                ResultFilters.builder().valid(true).catchall(true).build());
            Files.write(Path.of("valid-emails.csv"), csv);
        }
    }
}
