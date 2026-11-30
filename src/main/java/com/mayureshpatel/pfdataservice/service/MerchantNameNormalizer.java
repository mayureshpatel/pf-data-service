package com.mayureshpatel.pfdataservice.service;

import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

@Component
public class MerchantNameNormalizer {

    static final Set<String> US_STATE_CODES = Set.of(
            "AL", "AK", "AZ", "AR", "CA", "CO", "CT", "DE", "FL", "GA", "HI", "ID", "IL", "IN", "IA",
            "KS", "KY", "LA", "ME", "MD", "MA", "MI", "MN", "MS", "MO", "MT", "NE", "NV", "NH", "NJ",
            "NM", "NY", "NC", "ND", "OH", "OK", "OR", "PA", "RI", "SC", "SD", "TN", "TX", "UT", "VT",
            "VA", "WA", "WV", "WI", "WY", "DC"
    );

    private static final Pattern NUMERIC_TOKEN = Pattern.compile("^[#*]?\\d[\\d\\-]*$");

    private static final Pattern TOKEN_SEPARATOR = Pattern.compile("[\\s,]+");

    public String normalize(String originalName) {
        if (originalName == null) {
            return "";
        }

        String trimmed = originalName.trim();
        if (trimmed.isEmpty()) {
            return "";
        }

        List<String> tokens = tokenize(trimmed);
        boolean stateStripped = stripTrailingStateCode(tokens);

        if (stateStripped) {
            stripNumericTokenPastTrailingCity(tokens);
        } else {
            stripTrailingNumericTokens(tokens);
        }

        String result = String.join(" ", tokens);
        return toTitleCase(result.isEmpty() ? trimmed : result);
    }

    private List<String> tokenize(String input) {
        List<String> tokens = new ArrayList<>(List.of(TOKEN_SEPARATOR.split(input)));
        tokens.removeIf(String::isEmpty);
        return tokens;
    }

    private boolean stripTrailingStateCode(List<String> tokens) {
        if (tokens.isEmpty()) {
            return false;
        }
        String last = tokens.get(tokens.size() - 1);
        if (last.length() == 2 && US_STATE_CODES.contains(last.toUpperCase(Locale.ROOT))) {
            tokens.remove(tokens.size() - 1);
            return true;
        }
        return false;
    }

    private void stripTrailingNumericTokens(List<String> tokens) {
        while (!tokens.isEmpty() && NUMERIC_TOKEN.matcher(tokens.get(tokens.size() - 1)).matches()) {
            tokens.remove(tokens.size() - 1);
        }
    }

    private void stripNumericTokenPastTrailingCity(List<String> tokens) {
        int i = tokens.size() - 1;
        while (i >= 0 && !NUMERIC_TOKEN.matcher(tokens.get(i)).matches()) {
            i--;
        }
        if (i < 0) {
            return;
        }
        int lastNumericIndex = i;
        while (i > 0 && NUMERIC_TOKEN.matcher(tokens.get(i - 1)).matches()) {
            i--;
        }
        tokens.subList(i, lastNumericIndex + 1).clear();
    }

    private String toTitleCase(String input) {
        String[] words = input.toLowerCase(Locale.ROOT).split(" ");
        StringBuilder result = new StringBuilder(input.length());
        for (int i = 0; i < words.length; i++) {
            String word = words[i];
            if (!word.isEmpty()) {
                result.append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
            }
            if (i < words.length - 1) {
                result.append(' ');
            }
        }
        return result.toString();
    }
}
