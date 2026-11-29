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

/**
 * CRUD for a user's deliberately-created merchants (PF-845), plus matching/auto-capture against
 * {@code merchant_description_links}: a separate table remembering which raw transaction
 * descriptions map to which merchant. Unlike the model this replaces (PF-EPIC-047, superseded),
 * nothing here ever auto-creates a merchant from transaction text -- {@link #findMatchingMerchantId}/
 * {@link #findMatchingMerchantIds} are lookup-only, and a description with no existing link simply
 * resolves to nothing. A link itself is created two ways: automatically, as a side effect whenever
 * a human assigns a merchant to a transaction ({@code TransactionService}), or explicitly via the
 * description-links endpoints ({@code DescriptionLinkService}, which also fills
 * existing transactions that have no merchant).
 */
@Service
@RequiredArgsConstructor
public class MerchantService {

    private static final String MERCHANT_NOT_FOUND = "Merchant not found.";
    /**
     * the lowest similarity worth suggesting: below it a merchant shares no more than an
     * abbreviation-like word with a longer name (e.g. "ctr" in "city of centerville").
     */
    private static final double MIN_SUGGESTION_SCORE = 0.25;

    private final MerchantRepository merchantRepository;
    private final MerchantDescriptionLinkRepository descriptionLinkRepository;
    private final RecurringTransactionRepository recurringRepository;

    /**
     * Case-folds and collapses whitespace in a raw description -- the lookup key
     * {@link #findMatchingMerchantId}/{@link #findMatchingMerchantIds}/{@link #recordDescriptionLink}
     * use against {@code merchant_description_links.normalized_description}. Exact-match-after-
     * light-normalization only: no fuzzy matching, no number/state stripping -- a user can look at
     * a description and know whether it will match.
     *
     * @param raw the raw description; may be null
     * @return the case-folded, whitespace-collapsed form, or {@code ""} for a null input
     */
    private static String lightNormalize(String raw) {
        return DescriptionKeys.fold(raw);
    }

    /**
     * Returns a page of a user's merchants (PF-320), optionally narrowed by a case-insensitive
     * search term matched against name or city, and by one work filter (PF-986). Each merchant
     * carries its link, rule and transaction counts and similar names.
     *
     * @param userId   the user id
     * @param search   an optional case-insensitive substring to match against name/city
     * @param filter   an optional work filter, or {@code null} for every merchant
     * @param pageable the requested page, size, and sort
     * @return the requested page of the user's merchants
     */
    public Page<MerchantDto> getAllMerchants(Long userId, String search, MerchantListFilter filter, Pageable pageable) {
        return merchantRepository.findAllByUserId(userId, search, filter, pageable)
                .map(MerchantDtoMapper::toDto);
    }

    /**
     * Suggests, for each description group name, the user's merchants whose names fit it best
     * (PF-982, the Unlinked tab's merchant box). The user's merchants are read once for every
     * name, then scored in memory with {@link MerchantNameSimilarity}; only merchants scoring at
     * least {@value #MIN_SUGGESTION_SCORE} are suggested, so a merchant sharing just an
     * abbreviation-like word with a long name is left out, best score first and then by name.
     *
     * @param userId the user id
     * @param names  the group names, in the order the answer keeps
     * @param limit  the most merchants per name
     * @return one entry per name, in order, each with up to {@code limit} merchants
     */
    public List<MerchantSuggestionDto> suggestMerchants(Long userId, List<String> names, int limit) {
        if (names.isEmpty()) {
            return List.of();
        }
        List<Merchant> merchants = merchantRepository.findAllByUserId(userId);
        return names.stream()
                .map(name -> new MerchantSuggestionDto(name, rank(name, merchants, limit)))
                .toList();
    }

    /**
     * Ranks the merchants against one group name.
     *
     * @param name      the group name
     * @param merchants every merchant the user has
     * @param limit     the most merchants to return
     * @return the merchants scoring at least the minimum, best first, then by name, at most {@code limit}
     */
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

    /**
     * Creates a new merchant the user deliberately named. The only way a merchant gets created --
     * nothing in this app auto-creates one from a transaction description.
     *
     * @param userId  the authenticated user id
     * @param request the merchant to create
     * @return the new merchant's generated id
     */
    @Transactional
    public Long createMerchant(Long userId, MerchantCreateRequest request) {
        return merchantRepository.insert(request.toBuilder().userId(userId).build());
    }

    /**
     * Finds the user's merchant with this name, ignoring case and surrounding spaces, or creates
     * one (PF-933), so naming a merchant while creating a rule never makes a duplicate. Part of the
     * caller's transaction, so a failure later in that transaction removes a merchant created here.
     *
     * @param userId the authenticated user id
     * @param name   the merchant name; must not be blank
     * @return the id of the existing or newly created merchant
     */
    @Transactional
    public Long findOrCreateByName(Long userId, String name) {
        String wanted = name.trim();
        return merchantRepository.findAllByUserId(userId).stream()
                .filter(merchant -> merchant.getName() != null && merchant.getName().trim().equalsIgnoreCase(wanted))
                .map(Merchant::getId)
                .findFirst()
                .orElseGet(() -> createMerchant(userId, MerchantCreateRequest.builder().name(wanted).build()));
    }

    /**
     * Updates a merchant's name and location. Ownership is checked here in addition to the
     * Controller's {@code @PreAuthorize}, matching this project's established defense-in-depth
     * pattern for owned-resource updates (see {@code AccountService.updateAccount}).
     *
     * @param userId  the authenticated user id
     * @param request the merchant's new name and location fields, including its id
     * @return the number of rows updated (0 or 1)
     * @throws ResourceNotFoundException if the merchant doesn't exist or isn't owned by {@code userId}
     */
    @Transactional
    public int updateMerchant(Long userId, MerchantUpdateRequest request) {
        merchantRepository.findByIdAndUserId(request.getId(), userId)
                .orElseThrow(() -> new ResourceNotFoundException(MERCHANT_NOT_FOUND));
        return merchantRepository.update(request, userId);
    }

    /**
     * Deletes a merchant the user owns. No manual cleanup of dependents is needed here --
     * {@code transactions.merchant_id} is {@code ON DELETE SET NULL} and
     * {@code merchant_description_links.merchant_id} is {@code ON DELETE CASCADE}, so the database
     * itself leaves dependent transactions with a blank merchant rather than erroring, and removes
     * the now-meaningless links.
     *
     * @param userId     the authenticated user id
     * @param merchantId the merchant id to delete
     * @throws ResourceNotFoundException if the merchant doesn't exist or isn't owned by {@code userId}
     * @throws IllegalStateException     if a recurring item still uses the merchant (PF-884)
     */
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

    /**
     * Looks up the merchant an existing description link points to. Never creates one -- a
     * description with no link simply has no match.
     *
     * @param userId      the user id
     * @param description the raw transaction description to match
     * @return the linked merchant's id, or empty if no link exists for this description
     */
    public Optional<Long> findMatchingMerchantId(Long userId, String description) {
        String normalized = lightNormalize(description);
        return Optional.ofNullable(
                descriptionLinkRepository.findMerchantIdsByNormalizedDescriptions(userId, List.of(normalized)).get(normalized));
    }

    /**
     * Batch form of {@link #findMatchingMerchantId}: resolves a list of transaction descriptions
     * against existing description links in one pass. A description with no link is simply absent
     * from the returned map -- callers must treat "absent" as "leave the merchant blank," not as
     * an error.
     *
     * @param userId       the user id
     * @param descriptions the raw transaction descriptions to match
     * @return each distinct raw description that has an existing link, mapped to its merchant id
     */
    public Map<String, Long> findMatchingMerchantIds(Long userId, List<String> descriptions) {
        if (descriptions == null || descriptions.isEmpty()) {
            return Map.of();
        }

        List<String> distinctDescriptions = descriptions.stream().distinct().toList();
        // linkedhashmap (not the default Collectors.toMap hashmap) so the normalized-key list
        // below comes out in a deterministic, insertion-derived order rather than hash-bucket
        // order -- no bearing on correctness, but keeps the repository call's argument predictable.
        Map<String, String> descriptionToNormalizedKey = distinctDescriptions.stream()
                .collect(Collectors.toMap(desc -> desc, MerchantService::lightNormalize, (a, b) -> a, LinkedHashMap::new));

        Map<String, Long> normalizedKeyToMerchantId = descriptionLinkRepository.findMerchantIdsByNormalizedDescriptions(
                userId, descriptionToNormalizedKey.values().stream().distinct().toList());

        return distinctDescriptions.stream()
                .filter(desc -> normalizedKeyToMerchantId.containsKey(descriptionToNormalizedKey.get(desc)))
                .collect(Collectors.toMap(desc -> desc, desc -> normalizedKeyToMerchantId.get(descriptionToNormalizedKey.get(desc))));
    }

    /**
     * Like {@link #findMatchingMerchantIds} but resolves each linked description to the merchant
     * itself (PF-898, for the import preview). Lookup-only: never creates a merchant or a link.
     *
     * @param userId       the user id
     * @param descriptions the raw transaction descriptions to match
     * @return each distinct raw description that has an existing link, mapped to its merchant
     */
    public Map<String, Merchant> findMatchingMerchants(Long userId, Collection<String> descriptions) {
        if (descriptions == null || descriptions.isEmpty()) {
            return Map.of();
        }
        Map<String, Long> idsByDescription = findMatchingMerchantIds(userId, List.copyOf(descriptions));
        Map<Long, Merchant> merchantsById = new HashMap<>();
        // one query for every linked merchant, not one per merchant (pf-981: this runs on each live preview)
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

    /**
     * Verifies that every given merchant id belongs to the user (PF-898: a CSV import row may name
     * a merchant explicitly, and the client must not be able to attach another user's merchant).
     * Null entries are ignored and duplicates are checked once.
     *
     * @param userId      the user id
     * @param merchantIds the merchant ids to check; may be null or contain nulls
     * @throws ResourceNotFoundException if any merchant doesn't exist or isn't owned by {@code userId}
     */
    public void requireOwnedMerchants(Long userId, Collection<Long> merchantIds) {
        if (merchantIds == null) {
            return;
        }
        merchantIds.stream().filter(Objects::nonNull).distinct().forEach(id -> requireOwnedMerchant(userId, id));
    }

    /**
     * Loads one merchant and requires it to belong to the user (PF-905: the merchant rule preview
     * names the draft's target merchant).
     *
     * @param userId     the user id
     * @param merchantId the merchant id
     * @return the merchant
     * @throws ResourceNotFoundException if the merchant doesn't exist or isn't owned by {@code userId}
     */
    public Merchant requireOwnedMerchant(Long userId, Long merchantId) {
        return merchantRepository.findByIdAndUserId(merchantId, userId)
                .orElseThrow(() -> new ResourceNotFoundException(MERCHANT_NOT_FOUND));
    }

    /**
     * Creates or overwrites the link from a description to a merchant (last-write-wins) -- called
     * as a side effect whenever a human assigns a merchant to a transaction
     * ({@code TransactionService}); the explicit link endpoints use {@code DescriptionLinkService},
     * which also fills existing transactions. Import never
     * calls this: it consumes existing links, it never creates new ones.
     *
     * @param userId      the user id
     * @param merchantId  the merchant to link the description to
     * @param description the raw description to link
     */
    @Transactional
    public void recordDescriptionLink(Long userId, Long merchantId, String description) {
        descriptionLinkRepository.upsert(userId, merchantId, description, lightNormalize(description));
    }

    /**
     * Returns every description linked to a merchant the user owns -- backs the merchant's own
     * description-links management screen.
     *
     * @param userId     the authenticated user id
     * @param merchantId the merchant id
     * @return the merchant's linked descriptions
     * @throws ResourceNotFoundException if the merchant doesn't exist or isn't owned by {@code userId}
     */
    public List<MerchantDescriptionLinkDto> getDescriptionLinks(Long userId, Long merchantId) {
        merchantRepository.findByIdAndUserId(merchantId, userId)
                .orElseThrow(() -> new ResourceNotFoundException(MERCHANT_NOT_FOUND));
        return descriptionLinkRepository.findByMerchantIdAndUserId(merchantId, userId).stream()
                .map(MerchantDescriptionLinkDtoMapper::toDto)
                .toList();
    }

    /**
     * Deletes a single description link the user owns. Never touches transactions already
     * assigned that merchant -- only affects future matching.
     *
     * @param userId the authenticated user id
     * @param linkId the link id to delete
     * @throws ResourceNotFoundException if the link doesn't exist or isn't owned by {@code userId}
     */
    @Transactional
    public void deleteDescriptionLink(Long userId, Long linkId) {
        descriptionLinkRepository.findByIdAndUserId(linkId, userId)
                .orElseThrow(() -> new ResourceNotFoundException("Description link not found."));
        descriptionLinkRepository.deleteByIdAndUserId(linkId, userId);
    }
}
