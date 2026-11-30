package com.mayureshpatel.pfdataservice.service;

import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@NoArgsConstructor(access = lombok.AccessLevel.PRIVATE)
public final class DescriptionGroupKeys {

    private static final int MIN_WORDS_WITH_STATE = 2;

    private static final int STATE_CODE_LENGTH = 2;

    public static String key(String raw) {
        return displayName(raw).toLowerCase(Locale.ROOT);
    }

    public static String displayName(String raw) {
        String collapsed = DescriptionKeys.collapse(raw);
        if (collapsed.isEmpty()) {
            return "";
        }
        List<String> words = keptWords(collapsed.split(" "));
        return words.isEmpty() ? collapsed : String.join(" ", words);
    }

    private static List<String> keptWords(String[] tokens) {
        List<String> words = new ArrayList<>();
        for (String token : tokens) {
            if (endsName(token, words)) {
                return words;
            }
        }
        dropTrailingState(words);
        return words;
    }

    private static boolean endsName(String token, List<String> words) {
        if (!hasLetter(token)) {
            return !words.isEmpty();
        }
        int firstDigit = firstDigitIndex(token);
        if (firstDigit < 0) {
            words.add(token);
            return false;
        }
        String prefix = stripTrailingPunctuation(token.substring(0, firstDigit));
        if (hasLetter(prefix)) {
            words.add(prefix);
            return true;
        }
        if (words.isEmpty()) {
            words.add(token);
            return false;
        }
        return true;
    }

    private static void dropTrailingState(List<String> words) {
        if (words.size() < MIN_WORDS_WITH_STATE) {
            return;
        }
        String last = words.get(words.size() - 1);
        if (last.length() == STATE_CODE_LENGTH && MerchantNameNormalizer.US_STATE_CODES.contains(last.toUpperCase(Locale.ROOT))) {
            words.remove(words.size() - 1);
            int lastIndex = words.size() - 1;
            words.set(lastIndex, stripTrailingPunctuation(words.get(lastIndex)));
        }
    }

    private static boolean hasLetter(String token) {
        return token.chars().anyMatch(Character::isLetter);
    }

    private static int firstDigitIndex(String token) {
        for (int i = 0; i < token.length(); i++) {
            if (Character.isDigit(token.charAt(i))) {
                return i;
            }
        }
        return -1;
    }

    private static String stripTrailingPunctuation(String value) {
        int end = value.length();
        while (end > 0 && !Character.isLetterOrDigit(value.charAt(end - 1))) {
            end--;
        }
        return value.substring(0, end);
    }
}
