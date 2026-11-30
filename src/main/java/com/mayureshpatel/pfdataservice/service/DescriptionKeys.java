package com.mayureshpatel.pfdataservice.service;

import lombok.NoArgsConstructor;

import java.util.Locale;

@NoArgsConstructor(access = lombok.AccessLevel.PRIVATE)
public final class DescriptionKeys {

    private static final String GAP = "[\\s\\u00A0\\u1680\\u2000-\\u200A\\u2028\\u2029\\u202F\\u205F\\u3000]+";

    public static String fold(String raw) {
        return collapse(raw).toLowerCase(Locale.ROOT);
    }

    public static String collapse(String raw) {
        return raw == null ? "" : raw.replaceAll(GAP, " ").strip();
    }

    public static String sqlFold(String column) {
        return "lower(btrim(regexp_replace(" + column + ", '" + GAP + "', ' ', 'g')))";
    }
}
