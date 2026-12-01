package com.mayureshpatel.pfdataservice.service;

import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

@NoArgsConstructor(access = lombok.AccessLevel.PRIVATE)
public final class MerchantNameSimilarity {

    private static final double EXACT = 1.0;
    private static final double PREFIX = 0.9;
    private static final double ABBREVIATION = 0.75;
    private static final int MIN_PARTIAL_LENGTH = 3;

    public static double score(String groupName, String merchantName) {
        List<String> group = words(groupName);
        List<String> merchant = words(merchantName);
        if (group.isEmpty() || merchant.isEmpty()) {
            return 0;
        }
        boolean[] used = new boolean[merchant.size()];
        double total = 0;
        int paired = 0;
        for (String word : group) {
            int best = -1;
            double bestWeight = 0;
            for (int i = 0; i < merchant.size(); i++) {
                double weight = used[i] ? 0 : weight(word, merchant.get(i));
                if (weight > bestWeight) {
                    bestWeight = weight;
                    best = i;
                }
            }
            if (best >= 0) {
                used[best] = true;
                total += bestWeight;
                paired++;
            }
        }
        return total / (group.size() + merchant.size() - paired);
    }

    static List<String> words(String name) {
        List<String> words = new ArrayList<>();
        if (name == null) {
            return words;
        }
        for (String word : name.toLowerCase(Locale.ROOT).split("[^\\p{L}\\p{N}]+")) {
            if (!word.isEmpty()) {
                words.add(word);
            }
        }
        return words;
    }

    static boolean fits(String first, String second) {
        return weight(first, second) > 0 || weight(second, first) > 0;
    }

    private static double weight(String group, String merchant) {
        if (group.equals(merchant)) {
            return EXACT;
        }
        if (Math.min(group.length(), merchant.length()) < MIN_PARTIAL_LENGTH) {
            return 0;
        }
        if (group.startsWith(merchant) || merchant.startsWith(group)) {
            return PREFIX;
        }
        return isAbbreviation(group, merchant) ? ABBREVIATION : 0;
    }

    static boolean isAbbreviation(String shorter, String longer) {
        if (shorter.length() >= longer.length() || shorter.charAt(0) != longer.charAt(0)) {
            return false;
        }
        int next = 1;
        for (int i = 1; i < longer.length() && next < shorter.length(); i++) {
            if (longer.charAt(i) == shorter.charAt(next)) {
                next++;
            }
        }
        return next == shorter.length();
    }
}
