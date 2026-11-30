package com.mayureshpatel.pfdataservice.service;

import com.mayureshpatel.pfdataservice.dto.transaction.DescriptionGroupDto;
import com.mayureshpatel.pfdataservice.dto.transaction.TransactionDescriptionDto;
import lombok.NoArgsConstructor;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.TreeSet;

@NoArgsConstructor(access = lombok.AccessLevel.PRIVATE)
public final class DescriptionGrouper {

    private static final Comparator<DescriptionGroupDto> BY_USAGE_THEN_KEY =
            Comparator.comparingLong(DescriptionGroupDto::transactionCount).reversed()
                    .thenComparing(DescriptionGroupDto::key);

    public static List<DescriptionGroupDto> group(List<TransactionDescriptionDto> descriptions, String search) {
        Map<String, List<TransactionDescriptionDto>> byKey = new LinkedHashMap<>();
        for (TransactionDescriptionDto description : descriptions) {
            byKey.computeIfAbsent(DescriptionGroupKeys.key(description.description()), k -> new ArrayList<>())
                    .add(description);
        }
        Map<String, Set<String>> similar = similarKeys(byKey.keySet());
        Search parsed = Search.parse(search);

        List<DescriptionGroupDto> groups = new ArrayList<>();
        for (Map.Entry<String, List<TransactionDescriptionDto>> entry : byKey.entrySet()) {
            List<TransactionDescriptionDto> kept = entry.getValue().stream().filter(parsed::matches).toList();
            if (kept.isEmpty()) {
                continue;
            }
            long total = kept.stream().mapToLong(TransactionDescriptionDto::transactionCount).sum();
            groups.add(new DescriptionGroupDto(
                    entry.getKey(),
                    DescriptionGroupKeys.displayName(kept.get(0).description()),
                    kept.size(),
                    total,
                    kept,
                    List.copyOf(similar.getOrDefault(entry.getKey(), Set.of()))));
        }
        return orderByFamily(groups);
    }

    private static Map<String, Set<String>> similarKeys(Set<String> keys) {
        Map<String, Set<String>> similar = new HashMap<>();
        for (String key : keys) {
            int space = key.indexOf(' ');
            while (space > 0) {
                String prefix = key.substring(0, space);
                if (keys.contains(prefix)) {
                    similar.computeIfAbsent(key, k -> new TreeSet<>()).add(prefix);
                    similar.computeIfAbsent(prefix, k -> new TreeSet<>()).add(key);
                }
                space = key.indexOf(' ', space + 1);
            }
        }
        return similar;
    }

    private static List<DescriptionGroupDto> orderByFamily(List<DescriptionGroupDto> groups) {
        Map<String, Long> familyUsage = new HashMap<>();
        for (DescriptionGroupDto group : groups) {
            familyUsage.merge(family(group.key()), group.transactionCount(), Long::sum);
        }
        List<DescriptionGroupDto> ordered = new ArrayList<>(groups);
        ordered.sort(Comparator
                .comparing((DescriptionGroupDto g) -> familyUsage.get(family(g.key())), Comparator.reverseOrder())
                .thenComparing(g -> family(g.key()))
                .thenComparing(BY_USAGE_THEN_KEY));
        return ordered;
    }

    private static String family(String key) {
        int space = key.indexOf(' ');
        return space < 0 ? key : key.substring(0, space);
    }

    private record Search(List<String> includes, List<String> excludes) {

        static Search parse(String search) {
            if (search == null || search.isBlank()) {
                return new Search(List.of(), List.of());
            }
            List<String> words = new ArrayList<>();
            List<String> excludes = new ArrayList<>();
            for (String word : DescriptionKeys.fold(search).split(" ")) {
                if (word.length() > 1 && word.startsWith("-")) {
                    excludes.add(word.substring(1));
                } else {
                    words.add(word);
                }
            }
            return new Search(words, excludes);
        }

        boolean matches(TransactionDescriptionDto description) {
            String folded = DescriptionKeys.fold(description.description());
            String wordStarts = " " + folded;
            return includes.stream().allMatch(folded::contains)
                    && excludes.stream().noneMatch(term -> wordStarts.contains(" " + term));
        }
    }
}
