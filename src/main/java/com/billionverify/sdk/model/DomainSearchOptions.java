package com.billionverify.sdk.model;

import java.util.Map;

/**
 * Optional fields of a domain search or a batch domain search. A {@code null} field is not sent.
 *
 * @param includeRoleBased  keep {@code info@} / {@code sales@} style addresses (server default: true)
 * @param maxPages          crawl the sitemap up to this many pages instead of the default two passes
 * @param maxEmails         batch only: emails per domain, 1-200 (server default: 200)
 * @param columnMap         batch only: which CSV column holds the domain, e.g. {@code {"domain": "Company Website"}}
 */
public record DomainSearchOptions(Boolean includeRoleBased, Integer maxPages, Integer maxEmails,
                                  Map<String, String> columnMap) {
    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private Boolean includeRoleBased;
        private Integer maxPages;
        private Integer maxEmails;
        private Map<String, String> columnMap;

        public Builder includeRoleBased(boolean value) {
            this.includeRoleBased = value;
            return this;
        }

        public Builder maxPages(int value) {
            this.maxPages = value;
            return this;
        }

        public Builder maxEmails(int value) {
            this.maxEmails = value;
            return this;
        }

        public Builder columnMap(Map<String, String> value) {
            this.columnMap = value;
            return this;
        }

        public DomainSearchOptions build() {
            return new DomainSearchOptions(includeRoleBased, maxPages, maxEmails, columnMap);
        }
    }
}
