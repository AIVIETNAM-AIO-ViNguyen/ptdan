package com.example.vinguyen.service;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

public final class TextNormalizer {

    // Supports multi-level Vietnamese educational domains: sv.edu.vn, st.haui.edu.vn, sis.hust.edu.vn, vnu.edu.vn...
    private static final Pattern EDU_VN_EMAIL_PATTERN =
            Pattern.compile("^[a-zA-Z0-9._%+-]+@([a-zA-Z0-9-]+\\.)+edu\\.vn$", Pattern.CASE_INSENSITIVE);

    private static final Pattern HTML_TAG_PATTERN = Pattern.compile("<[^>]*>");
    private static final Pattern SCRIPT_PATTERN = Pattern.compile("(?i)(javascript:|vbscript:|on\\w+\\s*=)");
    private static final Pattern DIACRITICS_PATTERN = Pattern.compile("\\p{InCombiningDiacriticalMarks}+");
    private static final Pattern WHITESPACE_PATTERN = Pattern.compile("\\s+");
    private static final Pattern VN_PHONE_PATTERN = Pattern.compile("^0(3|5|7|8|9)[0-9]{8}$");

    private TextNormalizer() {}

    public static boolean isValidEduVnEmail(String email) {
        return email != null && EDU_VN_EMAIL_PATTERN.matcher(email.trim()).matches();
    }

    /**
     * Normalizes Vietnamese phone numbers to standard 10-digit 0xxxxxxxxx format (Table 3.19 Risk #3).
     */
    public static String normalizePhone(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        String digits = raw.replaceAll("[^0-9+]", "");
        if (digits.startsWith("+84")) {
            digits = "0" + digits.substring(3);
        } else if (digits.startsWith("84") && digits.length() == 11) {
            digits = "0" + digits.substring(2);
        }
        return digits;
    }

    public static boolean isValidVnPhone(String phone) {
        if (phone == null || phone.isBlank()) return false;
        String normalized = normalizePhone(phone);
        return normalized != null && VN_PHONE_PATTERN.matcher(normalized).matches();
    }

    /**
     * Sanitizes user input to prevent stored XSS (Table 3.30 Risk #4).
     */
    public static String sanitizePlainText(String input) {
        if (input == null) return "";
        String cleaned = HTML_TAG_PATTERN.matcher(input).replaceAll("");
        cleaned = SCRIPT_PATTERN.matcher(cleaned).replaceAll("");
        cleaned = cleaned.replace("<", "").replace(">", "");
        return cleaned.trim();
    }

    /**
     * Accent-folds Vietnamese text (including đ/Đ) to lowercase for fast Vietnamese search (Table 3.18 Risk #2).
     */
    public static String toSearchKey(String input) {
        if (input == null || input.isBlank()) return "";
        String replaced = input.replace('đ', 'd').replace('Đ', 'D');
        String normalized = Normalizer.normalize(replaced, Normalizer.Form.NFD);
        String noAccents = DIACRITICS_PATTERN.matcher(normalized).replaceAll("");
        return WHITESPACE_PATTERN.matcher(noAccents.toLowerCase(Locale.ROOT)).replaceAll(" ").trim();
    }

    public static String buildProductSearchText(String title, String description, String categoryName, String uniCode, String uniName) {
        String raw = String.join(" ",
                title != null ? title : "",
                description != null ? description : "",
                categoryName != null ? categoryName : "",
                uniCode != null ? uniCode : "",
                uniName != null ? uniName : "");
        return (raw.toLowerCase(Locale.ROOT) + " " + toSearchKey(raw)).trim();
    }
}
