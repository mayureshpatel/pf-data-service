package com.mayureshpatel.pfdataservice.service;

import com.mayureshpatel.pfdataservice.domain.merchant.Merchant;
import com.mayureshpatel.pfdataservice.domain.merchant.MerchantListFilter;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantCreateRequest;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantDescriptionLinkDto;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantDto;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantSuggestionDto;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantUpdateRequest;
import com.mayureshpatel.pfdataservice.exception.ResourceNotFoundException;
import com.mayureshpatel.pfdataservice.mapper.MerchantDescriptionLinkDtoMapper;
import com.mayureshpatel.pfdataservice.mapper.MerchantDtoMapper;
import com.mayureshpatel.pfdataservice.repository.merchant.MerchantDescriptionLinkRepository;
import com.mayureshpatel.pfdataservice.repository.merchant.MerchantRepository;
import com.mayureshpatel.pfdataservice.repository.recurring_history.RecurringTransactionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.Collection;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
public class MerchantService {

    private static final String MERCHANT_NOT_FOUND = "Merchant not found.";
    private static final double MIN_SUGGESTION_SCORE = 0.25;

    private final MerchantRepository merchantRepository;
    private final MerchantDescriptionLinkRepository descriptionLinkRepository;
    private final RecurringTransactionRepository recurringRepository;

    private static String lightNormalize(String raw) {
        return DescriptionKeys.fold(raw);
    }

    public Page<MerchantDto> getAllMerchants(Long userId, String search, MerchantListFilter filter, Pageable pageable) {
        return merchantRepository.findAllByUserId(userId, search, filter, pageable)
                .map(MerchantDtoMapper::toDto);
    }

    public List<MerchantSuggestionDto> suggestMerchants(Long userId, List<String> names, int limit) {
        if (names.isEmpty()) {
            return List.of();
        }
        List<Merchant> merchants = merchantRepository.findAllByUserId(userId);
        return names.stream()
                .map(name -> new MerchantSuggestionDto(name, rank(name, merchants, limit)))
                .toList();
    }

    private static List<MerchantDto> rank(String name, List<Merchant> merchants, int limit) {
        record Scored(Merchant merchant, double score) {
        }
        return merchants.stream()
                .map(merchant -> new Scored(merchant, MerchantNameSimilarity.score(name, merchant.getName())))
                .filter(scored -> scored.score() >= MIN_SUGGESTION_SCORE)
                .sorted(Comparator.comparingDouble(Scored::score).reversed()
                        .thenComparing(scored -> scored.merchant().getName(), String.CASE_INSENSITIVE_ORDER))
                .limit(limit)
                .map(scored -> MerchantDtoMapper.toDto(scored.merchant()))
                .toList();
    }

    @Transactional
    public Long createMerchant(Long userId, MerchantCreateRequest request) {
        return merchantRepository.insert(request.toBuilder().userId(userId).build());
    }

    @Transactional
    public Long findOrCreateByName(Long userId, String name) {
        String wanted = name.trim();
        return merchantRepository.findAllByUserId(userId).stream()
                .filter(merchant -> merchant.getName() != null && merchant.getName().trim().equalsIgnoreCase(wanted))
                .map(Merchant::getId)
                .findFirst()
                .orElseGet(() -> createMerchant(userId, MerchantCreateRequest.builder().name(wanted).build()));
    }

    @Transactional
    public int updateMerchant(Long userId, MerchantUpdateRequest request) {
        merchantRepository.findByIdAndUserId(request.getId(), userId)
                .orElseThrow(() -> new ResourceNotFoundException(MERCHANT_NOT_FOUND));
        return merchantRepository.update(request, userId);
    }

    @Transactional
    public void deleteMerchant(Long userId, Long merchantId) {
        merchantRepository.findByIdAndUserId(merchantId, userId)
                .orElseThrow(() -> new ResourceNotFoundException(MERCHANT_NOT_FOUND));
        if (recurringRepository.countActiveByMerchantId(merchantId, userId) > 0) {
            throw new IllegalStateException("This merchant is used by a recurring item. Delete that recurring item first.");
        }
        recurringRepository.purgeDeletedByMerchantId(merchantId, userId);
        merchantRepository.delete(merchantId, userId);
    }

    public Optional<Long> findMatchingMerchantId(Long userId, String description) {
        String normalized = lightNormalize(description);
        return Optional.ofNullable(
                descriptionLinkRepository.findMerchantIdsByNormalizedDescriptions(userId, List.of(normalized)).get(normalized));
    }

    public Map<String, Long> findMatchingMerchantIds(Long userId, List<String> descriptions) {
        if (descriptions == null || descriptions.isEmpty()) {
            return Map.of();
        }

        List<String> distinctDescriptions = descriptions.stream().distinct().toList();
        Map<String, String> descriptionToNormalizedKey = distinctDescriptions.stream()
                .collect(Collectors.toMap(desc -> desc, MerchantService::lightNormalize, (a, b) -> a, LinkedHashMap::new));

        Map<String, Long> normalizedKeyToMerchantId = descriptionLinkRepository.findMerchantIdsByNormalizedDescriptions(
                userId, descriptionToNormalizedKey.values().stream().distinct().toList());

        return distinctDescriptions.stream()
                .filter(desc -> normalizedKeyToMerchantId.containsKey(descriptionToNormalizedKey.get(desc)))
                .collect(Collectors.toMap(desc -> desc, desc -> normalizedKeyToMerchantId.get(descriptionToNormalizedKey.get(desc))));
    }

    public Map<String, Merchant> findMatchingMerchants(Long userId, Collection<String> descriptions) {
        if (descriptions == null || descriptions.isEmpty()) {
            return Map.of();
        }
        Map<String, Long> idsByDescription = findMatchingMerchantIds(userId, List.copyOf(descriptions));
        Map<Long, Merchant> merchantsById = new HashMap<>();
        merchantRepository.findByIdsAndUserId(Set.copyOf(idsByDescription.values()), userId)
                .forEach(merchant -> merchantsById.put(merchant.getId(), merchant));

        Map<String, Merchant> result = new HashMap<>();
        idsByDescription.forEach((desc, id) -> {
            Merchant merchant = merchantsById.get(id);
            if (merchant != null) {
                result.put(desc, merchant);
            }
        });
        return result;
    }

    public void requireOwnedMerchants(Long userId, Collection<Long> merchantIds) {
        if (merchantIds == null) {
            return;
        }
        merchantIds.stream().filter(Objects::nonNull).distinct().forEach(id -> requireOwnedMerchant(userId, id));
    }

    public Merchant requireOwnedMerchant(Long userId, Long merchantId) {
        return merchantRepository.findByIdAndUserId(merchantId, userId)
                .orElseThrow(() -> new ResourceNotFoundException(MERCHANT_NOT_FOUND));
    }

    @Transactional
    public void recordDescriptionLink(Long userId, Long merchantId, String description) {
        descriptionLinkRepository.upsert(userId, merchantId, description, lightNormalize(description));
    }

    public List<MerchantDescriptionLinkDto> getDescriptionLinks(Long userId, Long merchantId) {
        merchantRepository.findByIdAndUserId(merchantId, userId)
                .orElseThrow(() -> new ResourceNotFoundException(MERCHANT_NOT_FOUND));
        return descriptionLinkRepository.findByMerchantIdAndUserId(merchantId, userId).stream()
                .map(MerchantDescriptionLinkDtoMapper::toDto)
                .toList();
    }

    @Transactional
    public void deleteDescriptionLink(Long userId, Long linkId) {
        descriptionLinkRepository.findByIdAndUserId(linkId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Description link not found."));
        descriptionLinkRepository.deleteByIdAndUserId(linkId, userId);
    }
}
