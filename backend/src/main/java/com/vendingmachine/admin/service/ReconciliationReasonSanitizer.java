package com.vendingmachine.admin.service;

import org.springframework.stereotype.Component;

import java.util.regex.Pattern;

@Component
public class ReconciliationReasonSanitizer {

    private static final int MAX_REASON_LENGTH = 1000;
    private static final Pattern CONTROL_CHARS = Pattern.compile("[\\p{Cntrl}&&[^\\r\\n\\t]]");
    private static final Pattern MULTI_WHITESPACE = Pattern.compile("\\s+");

    public String sanitize(String rawReason) {
        if (rawReason == null) {
            return "";
        }
        String withoutControl = CONTROL_CHARS.matcher(rawReason).replaceAll("");
        String collapsed = MULTI_WHITESPACE.matcher(withoutControl).replaceAll(" ").trim();
        if (collapsed.length() > MAX_REASON_LENGTH) {
            return collapsed.substring(0, MAX_REASON_LENGTH).trim();
        }
        return collapsed;
    }

    public String sanitizeOptionalReference(String rawReference) {
        if (rawReference == null) {
            return null;
        }
        String sanitized = sanitize(rawReference);
        return sanitized.isEmpty() ? null : sanitized;
    }
}
