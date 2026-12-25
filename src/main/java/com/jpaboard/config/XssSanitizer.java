package com.jpaboard.config;

import java.util.regex.Pattern;

/**
 * Sanitizes untrusted user input against XSS / JavaScript injection attacks.
 */
public final class XssSanitizer {

    private static final Pattern SCRIPT_TAG = Pattern.compile("<\\s*script[^>]*>.*?<\\s*/\\s*script\\s*>", Pattern.CASE_INSENSITIVE | Pattern.DOTALL);
    private static final Pattern DANGEROUS_TAGS = Pattern.compile("<\\s*/?\\s*(script|iframe|object|embed|applet|meta|link|style|form|base|svg)[^>]*>", Pattern.CASE_INSENSITIVE);
    private static final Pattern EVENT_HANDLER = Pattern.compile("\\bon[a-z]+\\s*=\\s*(['\"].*?['\"]|[^\\s>]+)", Pattern.CASE_INSENSITIVE);
    private static final Pattern JS_PROTOCOL = Pattern.compile("(javascript|vbscript|data\\s*:\\s*text/html)\\s*:", Pattern.CASE_INSENSITIVE);

    private XssSanitizer() {
    }

    public static String clean(String input) {
        if (input == null || input.isEmpty()) {
            return input;
        }
        String value = input.replace("\0", "");
        value = SCRIPT_TAG.matcher(value).replaceAll("");
        value = DANGEROUS_TAGS.matcher(value).replaceAll("");
        value = EVENT_HANDLER.matcher(value).replaceAll("");
        value = JS_PROTOCOL.matcher(value).replaceAll("");
        return value;
    }
}
