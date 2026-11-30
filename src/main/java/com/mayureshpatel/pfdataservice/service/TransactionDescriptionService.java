package com.mayureshpatel.pfdataservice.service;

import com.mayureshpatel.pfdataservice.dto.transaction.DescriptionGroupDto;
import com.mayureshpatel.pfdataservice.dto.transaction.DescriptionGroupPageDto;
import com.mayureshpatel.pfdataservice.dto.transaction.TransactionDescriptionDto;
import com.mayureshpatel.pfdataservice.repository.transaction.TransactionDescriptionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PagedModel;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Read-only views of the user's transaction descriptions for the merchants page: the paged
 * description picker and the Unlinked tab's description groups. Split out of
 * {@link TransactionService} (PF-994) once its summed cyclomatic complexity passed PMD's class
 * threshold; these reads never touch balances, which is what holds the rest of that class together.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TransactionDescriptionService {

    private final TransactionDescriptionRepository transactionDescriptionRepository;

    /**
     * Lists the user's distinct transaction descriptions with their usage counts and current
     * merchant links, for the merchants page's description picker.
     *
     * @param userId       the user id
     * @param search       an optional case-insensitive substring to match
     * @param unlinkedOnly when true, only descriptions with no merchant link
     * @param pageable     the requested page and size
     * @return the requested page of descriptions
     */
    public Page<TransactionDescriptionDto> getDescriptions(Long userId, String search, boolean unlinkedOnly, Pageable pageable) {
        return transactionDescriptionRepository.findDescriptions(userId, search, unlinkedOnly, pageable);
    }

    /**
     * Lists the user's descriptions folded into groups that share the same merchant text (store
     * numbers and a trailing location stripped), for the merchants page's Unlinked tab, so the user
     * links once per group. Look-alike groups (kroger, kroger fuel ctr) are marked similar and kept
     * apart. The search takes an include phrase plus {@code -exclude} terms; see
     * {@link DescriptionGrouper#group}.
     *
     * @param userId       the user id
     * @param search       an optional search, such as {@code kroger -fuel}
     * @param unlinkedOnly when true, only descriptions with no merchant link are grouped
     * @param pageable     the requested page and size of groups (ordering is fixed)
     * @return the page of groups and the user's total unlinked description count
     */
    public DescriptionGroupPageDto getDescriptionGroups(Long userId, String search, boolean unlinkedOnly, Pageable pageable) {
        List<TransactionDescriptionDto> descriptions = transactionDescriptionRepository.findAllDescriptions(userId, unlinkedOnly);
        long unlinkedCount = descriptions.stream().filter(d -> d.merchantId() == null).count();
        List<DescriptionGroupDto> groups = DescriptionGrouper.group(descriptions, search);

        int from = (int) Math.min(pageable.getOffset(), groups.size());
        int to = Math.min(from + pageable.getPageSize(), groups.size());
        int size = pageable.getPageSize();
        long totalPages = size == 0 ? 0 : (groups.size() + size - 1) / size;
        return new DescriptionGroupPageDto(
                groups.subList(from, to),
                new PagedModel.PageMetadata(size, pageable.getPageNumber(), groups.size(), totalPages),
                unlinkedCount);
    }
}
