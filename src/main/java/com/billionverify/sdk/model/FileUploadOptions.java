package com.billionverify.sdk.model;

/**
 * Optional fields of a file upload. A {@code null} field is not sent.
 *
 * @param checkSmtp         force SMTP checking on or off for this file
 * @param emailColumn       the column holding the addresses (detected when {@code null})
 * @param preserveOriginal  keep the original columns in the result file
 */
public record FileUploadOptions(Boolean checkSmtp, String emailColumn, Boolean preserveOriginal) {
    public static Builder builder() {
        return new Builder();
    }

    public static class Builder {
        private Boolean checkSmtp;
        private String emailColumn;
        private Boolean preserveOriginal;

        public Builder checkSmtp(boolean value) {
            this.checkSmtp = value;
            return this;
        }

        public Builder emailColumn(String value) {
            this.emailColumn = value;
            return this;
        }

        public Builder preserveOriginal(boolean value) {
            this.preserveOriginal = value;
            return this;
        }

        public FileUploadOptions build() {
            return new FileUploadOptions(checkSmtp, emailColumn, preserveOriginal);
        }
    }
}
