package com.mayureshpatel.pfdataservice.service;

import com.mayureshpatel.pfdataservice.domain.merchant.Merchant;
import com.mayureshpatel.pfdataservice.dto.merchant.LookAlikeWarningDto;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantDto;
import com.mayureshpatel.pfdataservice.mapper.MerchantDtoMapper;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

@NoArgsConstructor(access = lombok.AccessLevel.PRIVATE)
public final class LookAlikeGuard {

    private static final int MIN_WORD_LENGTH = 3;
    private static final int MIN_CLAIM_LENGTH = 4;
    private static final int COMMON_WORD_MERCHANTS = 3;
    private static final Set<String> FILLER_WORDS = Set.of("and", "the", "for", "inc", "llc");
    private static final String VOWELS = "aeiou";

    public static List<LookAlikeWarningDto> check(Merchant target, List<Merchant> merchants, List<String> descriptions) {
        Map<String, List<String>> byKey = groupByKey(descriptions);
        Set<String> ignored = ignoredWords(merchants);
        List<String> targetWords = MerchantNameSimilarity.words(target.getName());
        List<Named> others = merchants.stream()
                .filter(merchant -> !Objects.equals(merchant.getId(), target.getId()))
                .map(merchant -> new Named(merchant, MerchantNameSimilarity.words(merchant.getName())))
                .toList();

        List<LookAlikeWarningDto> warnings = new ArrayList<>();
        for (String key : byKey.keySet()) {
            LookAlikeWarningDto warning = warningFor(key, byKey, new Context(targetWords, target, others, ignored));
            if (warning != null) {
                warnings.add(warning);
            }
        }
        warnings.sort(Comparator
                .comparingInt((LookAlikeWarningDto w) -> w.descriptions().size()).reversed()
                .thenComparing(LookAlikeWarningDto::groupName, String.CASE_INSENSITIVE_ORDER));
        return warnings;
    }

    private static Map<String, List<String>> groupByKey(List<String> descriptions) {
        Map<String, List<String>> byKey = new LinkedHashMap<>();
        for (String description : descriptions) {
            String key = DescriptionGroupKeys.key(description);
            if (!key.isEmpty()) {
                byKey.computeIfAbsent(key, k -> new ArrayList<>()).add(description);
            }
        }
        return byKey;
    }

    private static Set<String> ignoredWords(List<Merchant> merchants) {
        Map<String, Integer> counts = new HashMap<>();
        for (Merchant merchant : merchants) {
            List<String> words = MerchantNameSimilarity.words(merchant.getName());
            new HashSet<>(words.subList(Math.min(1, words.size()), words.size()))
                    .forEach(word -> counts.merge(word, 1, Integer::sum));
        }
        Set<String> ignored = new HashSet<>(FILLER_WORDS);
        counts.forEach((word, count) -> {
            if (count >= COMMON_WORD_MERCHANTS) {
                ignored.add(word);
            }
        });
        return ignored;
    }

    private static LookAlikeWarningDto warningFor(String key, Map<String, List<String>> byKey, Context context) {
        List<String> keyWords = MerchantNameSimilarity.words(key);
        List<String> extras = unmatched(keyWords, context.targetWords(), context.ignored());
        List<String> lacking = unmatched(context.targetWords(), keyWords, context.ignored());
        if (extras.isEmpty() && lacking.isEmpty()) {
            return null;
        }

        List<String> telling = keyWords.stream().filter(word -> !context.ignored().contains(word)).toList();
        List<Named> better = closerThanTarget(key, telling, context.target(), context.others());
        Set<String> flagged = flaggedExtras(key, extras, better, byKey.keySet());
        List<Named> lackingRivals = better.stream()
                .filter(named -> lacking.stream().anyMatch(word -> !named.hasFittingWord(word)))
                .toList();
        List<String> missing = lackingRivals.isEmpty() ? List.of() : lacking;
        if (flagged.isEmpty() && missing.isEmpty()) {
            return null;
        }

        List<String> groupDescriptions = byKey.get(key);
        String nextTo = flagged.isEmpty() ? null : shorterLookAlike(key, byKey.keySet());
        List<MerchantDto> rivalDtos = better.stream()
                .filter(rival -> flagged.stream().anyMatch(rival::claims) || lackingRivals.contains(rival))
                .map(rival -> MerchantDtoMapper.toDto(rival.merchant()))
                .toList();
        return new LookAlikeWarningDto(
                DescriptionGroupKeys.displayName(groupDescriptions.get(0)),
                upper(keyWords.stream().filter(flagged::contains).distinct().toList()),
                upper(missing),
                List.copyOf(groupDescriptions),
                rivalDtos,
                nextTo == null ? null : DescriptionGroupKeys.displayName(byKey.get(nextTo).get(0)));
    }

    private static List<String> unmatched(List<String> words, List<String> against, Set<String> ignored) {
        return words.stream()
                .filter(word -> word.length() >= MIN_WORD_LENGTH && !ignored.contains(word))
                .filter(word -> against.stream().noneMatch(other -> MerchantNameSimilarity.fits(word, other)))
                .toList();
    }

    private static List<String> upper(List<String> words) {
        return words.stream().map(word -> word.toUpperCase(Locale.ROOT)).toList();
    }

    private static Set<String> flaggedExtras(String key, List<String> extras, List<Named> better, Set<String> keys) {
        Set<String> flagged = new LinkedHashSet<>();
        extras.stream()
                .filter(extra -> better.stream().anyMatch(rival -> rival.claims(extra)))
                .forEach(flagged::add);
        String nextTo = extras.isEmpty() ? null : shorterLookAlike(key, keys);
        if (nextTo != null) {
            List<String> added = MerchantNameSimilarity.words(key.substring(nextTo.length()));
            extras.stream().filter(added::contains).forEach(flagged::add);
        }
        return flagged;
    }

    private static List<Named> closerThanTarget(String key, List<String> keyWords, Merchant target, List<Named> others) {
        double targetScore = MerchantNameSimilarity.score(key, target.getName());
        record Scored(Named named, double score) {
        }
        return others.stream()
                .filter(named -> keyWords.stream().anyMatch(named::claims))
                .map(named -> new Scored(named, MerchantNameSimilarity.score(key, named.merchant().getName())))
                .filter(scored -> scored.score() > targetScore)
                .sorted(Comparator.comparingDouble(Scored::score).reversed()
                        .thenComparing(scored -> scored.named().merchant().getName(), String.CASE_INSENSITIVE_ORDER))
                .map(Scored::named)
                .toList();
    }

    private record Context(List<String> targetWords, Merchant target, List<Named> others, Set<String> ignored) {
    }

    private record Named(Merchant merchant, List<String> words) {

        boolean hasFittingWord(String word) {
            return words.stream().anyMatch(own -> MerchantNameSimilarity.fits(word, own));
        }

        boolean claims(String word) {
            return words.stream().anyMatch(own -> claimedBy(word, own));
        }
    }

    private static boolean claimedBy(String word, String own) {
        if (word.equals(own)) {
            return true;
        }
        if (word.length() < MIN_CLAIM_LENGTH) {
            return false;
        }
        return own.startsWith(word) || isVowelFree(word.substring(1)) && MerchantNameSimilarity.isAbbreviation(word, own);
    }

    private static boolean isVowelFree(String letters) {
        return letters.chars().noneMatch(letter -> VOWELS.indexOf(letter) >= 0);
    }

    private static String shorterLookAlike(String key, Set<String> keys) {
        String best = null;
        for (String other : keys) {
            if (key.startsWith(other + " ") && (best == null || other.length() > best.length())) {
                best = other;
            }
        }
        return best;
    }
}
