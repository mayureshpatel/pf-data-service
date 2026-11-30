package com.mayureshpatel.pfdataservice.service;

import com.mayureshpatel.pfdataservice.domain.merchant.Merchant;
import com.mayureshpatel.pfdataservice.dto.merchant.DescriptionLinkChangeDto;
import com.mayureshpatel.pfdataservice.dto.merchant.DescriptionLinkCheckDto;
import com.mayureshpatel.pfdataservice.dto.merchant.DescriptionLinkResultDto;
import com.mayureshpatel.pfdataservice.dto.merchant.DescriptionLinkUndoResultDto;
import com.mayureshpatel.pfdataservice.exception.ResourceNotFoundException;
import com.mayureshpatel.pfdataservice.repository.merchant.MerchantDescriptionLinkRepository;
import com.mayureshpatel.pfdataservice.repository.merchant.MerchantRepository;
import com.mayureshpatel.pfdataservice.repository.transaction.TransactionDescriptionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;

@Slf4j
@Service
@RequiredArgsConstructor
public class DescriptionLinkService {

    private final MerchantDescriptionLinkRepository descriptionLinkRepository;
    private final TransactionDescriptionRepository transactionDescriptionRepository;
    private final MerchantRepository merchantRepository;

    @Transactional
    public DescriptionLinkResultDto linkDescriptions(Long userId, Long merchantId, List<String> descriptions) {
        Map<String, String> rawByKey = new LinkedHashMap<>();
        for (String description : descriptions) {
            rawByKey.putIfAbsent(DescriptionKeys.fold(description), description);
        }
        List<String> keys = new ArrayList<>(rawByKey.keySet());
        Map<String, Long> current = descriptionLinkRepository.findMerchantIdsByNormalizedDescriptions(userId, keys);

        List<DescriptionLinkChangeDto> changes = new ArrayList<>();
        for (Map.Entry<String, String> entry : rawByKey.entrySet()) {
            String key = entry.getKey();
            Long previous = current.get(key);
            descriptionLinkRepository.upsert(userId, merchantId, entry.getValue(), key);
            if (!Objects.equals(previous, merchantId)) {
                changes.add(new DescriptionLinkChangeDto(key, previous));
            }
        }
        int moved = (int) changes.stream().filter(change -> change.previousMerchantId() != null).count();

        List<Long> filled = transactionDescriptionRepository.fillMerchantByNormalizedDescriptions(userId, merchantId, keys);
        if (filled.size() > DescriptionLinkResultDto.MAX_FILLED) {
            throw new IllegalArgumentException("Linking these descriptions would fill more than "
                    + DescriptionLinkResultDto.MAX_FILLED + " transactions. Link fewer descriptions at a time.");
        }
        log.info("linked {} descriptions to merchant {} for user {}: {} moved, {} transactions filled",
                keys.size(), merchantId, userId, moved, filled.size());
        return new DescriptionLinkResultDto(merchantId, keys.size(), moved, filled.size(), changes, filled);
    }

    @Transactional
    public DescriptionLinkUndoResultDto undoLink(Long userId, DescriptionLinkResultDto result) {
        Long merchantId = result.merchantId();
        int linksRestored = 0;
        for (DescriptionLinkChangeDto change : result.linkChanges()) {
            String key = change.normalizedDescription();
            int updated = 0;
            if (change.previousMerchantId() != null) {
                updated = descriptionLinkRepository.repointIfCurrent(userId, key, merchantId, change.previousMerchantId());
            }
            if (updated == 0) {
                updated = descriptionLinkRepository.deleteIfCurrent(userId, key, merchantId);
            }
            linksRestored += updated;
        }
        int linksSkipped = result.linkChanges().size() - linksRestored;

        List<Long> ids = result.filledTransactionIds().stream().distinct().toList();
        Set<Long> cleared = new HashSet<>(transactionDescriptionRepository.clearMerchantIfCurrent(userId, merchantId, ids));
        List<Long> skipped = ids.stream().filter(id -> !cleared.contains(id)).toList();

        log.info("undid description link to merchant {} for user {}: {} links restored, {} skipped, {} transactions cleared, {} skipped",
                merchantId, userId, linksRestored, linksSkipped, cleared.size(), skipped.size());
        return new DescriptionLinkUndoResultDto(linksRestored, linksSkipped, cleared.size(), skipped);
    }

    public DescriptionLinkCheckDto checkDescriptionLinks(Long userId, Long merchantId, List<String> descriptions) {
        List<Merchant> merchants = merchantRepository.findAllByUserId(userId);
        Merchant target = merchants.stream()
                .filter(merchant -> merchant.getId().equals(merchantId))
                .findFirst()
                .orElseThrow(() -> new ResourceNotFoundException("Merchant not found."));
        return new DescriptionLinkCheckDto(merchantId, LookAlikeGuard.check(target, merchants, descriptions));
    }
}
