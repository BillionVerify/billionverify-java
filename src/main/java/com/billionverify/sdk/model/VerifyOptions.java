package com.billionverify.sdk.model;

/**
 * Optional switches of a verification request. A {@code null} switch is not sent, so the server
 * default applies.
 *
 * @param checkSmtp                 force SMTP checking on or off for this request
 * @param forceRefresh              skip every cache and verify live; a credit is always used
 * @param includeDomainReputation   also fetch the MX IP reputation when a cached result is returned
 */
public record VerifyOptions(Boolean checkSmtp, Boolean forceRefresh, Boolean includeDomainReputation) {
    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private Boolean checkSmtp;
        private Boolean forceRefresh;
        private Boolean includeDomainReputation;

        public Builder checkSmtp(boolean value) {
            this.checkSmtp = value;
            return this;
        }

        public Builder forceRefresh(boolean value) {
            this.forceRefresh = value;
            return this;
        }

        public Builder includeDomainReputation(boolean value) {
            this.includeDomainReputation = value;
            return this;
        }

        public VerifyOptions build() {
            return new VerifyOptions(checkSmtp, forceRefresh, includeDomainReputation);
        }
    }
}
