package examples;

import com.billionverify.sdk.BillionVerifyClient;
import com.billionverify.sdk.exception.BillionVerifyException;
import com.billionverify.sdk.exception.InsufficientCreditsException;
import com.billionverify.sdk.exception.RateLimitException;
import com.billionverify.sdk.model.BatchVerifyResponse;
import com.billionverify.sdk.model.VerificationResult;
import com.billionverify.sdk.model.VerifyOptions;

import java.util.List;

/** Single and batch verification, with the errors worth handling. */
public class BasicExample {
    public static void main(String[] args) {
        String apiKey = System.getenv("BILLIONVERIFY_API_KEY");
        if (apiKey == null || apiKey.isEmpty()) {
            System.err.println("Set the BILLIONVERIFY_API_KEY environment variable");
            System.exit(1);
        }

        try (var client = BillionVerifyClient.builder(apiKey).build()) {
            VerificationResult one = client.verify("user@example.com",
                VerifyOptions.builder().includeDomainReputation(true).build());
            System.out.printf("%s: %s (score %.2f, deliverable: %b)%n",
                one.email(), one.status(), one.score(), one.isDeliverable());

            BatchVerifyResponse batch = client.verifyBatch(List.of("a@example.com", "b@example.com"));
            for (VerificationResult row : batch.results()) {
                System.out.printf("%s: %s%n", row.email(), row.status());
            }
            System.out.println("Not deliverable: " + batch.deliverabilityBuckets().notDeliverable());

            System.out.println("Disposable: " + client.checkDisposable("someone@mailinator.com").isDisposable());
            System.out.println("Credits: " + client.getCredits().creditsBalance());
        } catch (RateLimitException e) {
            System.err.println("Rate limited, retry in " + e.getRetryAfter() + "s");
        } catch (InsufficientCreditsException e) {
            System.err.println("Out of credits");
        } catch (BillionVerifyException e) {
            System.err.println(e.getStatusCode() + " " + e.getErrorCode() + ": " + e.getMessage());
        }
    }
}
