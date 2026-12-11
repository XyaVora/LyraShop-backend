package com.lyrashop.support;

import java.text.Normalizer;
import java.util.Locale;
import java.util.regex.Pattern;

/** Route obvious private/order requests locally. This is not a general-purpose PII detector. */
public final class SupportChatPrivacy {
    private static final Pattern PRIVATE = Pattern.compile(
            "(?i)[\\w.+-]+@[\\w.-]+\\.[a-z]{2,}|(?:\\+84|0)[ .-]?(?:[0-9][ .-]?){8,10}"
            + "|[0-9a-f]{8}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{4}-[0-9a-f]{12}");
    private SupportChatPrivacy() {}

    public static boolean localOnly(String text) {
        String normalized = Normalizer.normalize(text, Normalizer.Form.NFD).replaceAll("\\p{M}", "")
                .replace('đ', 'd').replace('Đ', 'D').toLowerCase(Locale.ROOT);
        return PRIVATE.matcher(text).find() || normalized.matches(
                "(?s).*(don hang|don cua|tra cuu don|kiem tra don|huy don|ma don|dia chi|so dien thoai|mat khau|ma otp).*" );
    }
}
