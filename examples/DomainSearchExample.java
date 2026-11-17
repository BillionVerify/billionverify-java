package examples;

import com.billionverify.sdk.BillionVerifyClient;
import com.billionverify.sdk.model.DomainSearch;
import com.billionverify.sdk.model.DomainSearchOptions;

/** Find the emails published on a company's site. 5 credits per returned email. */
public class DomainSearchExample {
    public static void main(String[] args) throws Exception {
        try (var client = BillionVerifyClient.builder(System.getenv("BILLIONVERIFY_API_KEY")).build()) {
            DomainSearch.Created search = client.createDomainSearch("example.com", 20,
                DomainSearchOptions.builder().includeRoleBased(false).build());
            DomainSearch.Status done = client.waitForDomainSearch(search.searchId());
            System.out.println(done.status() + ", charged " + done.creditsCharged());
            done.result().get("emails").forEach(e -> System.out.println(e.get("email").asText()));
        }
    }
}
