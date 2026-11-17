package examples;

import com.billionverify.sdk.BillionVerifyClient;
import com.billionverify.sdk.WebhookSignature;
import com.billionverify.sdk.model.Webhook;
import com.billionverify.sdk.model.WebhookEvent;

import java.util.List;

/** Create a webhook and verify its deliveries. */
public class WebhookExample {
    public static void main(String[] args) throws Exception {
        try (var client = BillionVerifyClient.builder(System.getenv("BILLIONVERIFY_API_KEY")).build()) {
            Webhook webhook = client.createWebhook("https://your-app.com/webhooks/billionverify",
                List.of(WebhookEvent.FILE_COMPLETED, WebhookEvent.FILE_FAILED));
            System.out.println("Store this secret: " + webhook.secret());

            for (Webhook w : client.listWebhooks()) {
                System.out.println(w.id() + " " + w.url() + " last delivery: " + w.lastDeliveryStatus());
            }
        }
    }

    /** Call this with the raw request body and the two headers of a delivery. */
    static boolean isGenuine(String rawBody, String signatureHeader, String timestampHeader, String secret) {
        return WebhookSignature.verify(rawBody, signatureHeader, timestampHeader, secret);
    }
}
