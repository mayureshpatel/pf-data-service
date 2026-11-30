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

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TransactionDescriptionService {

    private final TransactionDescriptionRepository transactionDescriptionRepository;

    public Page<TransactionDescriptionDto> getDescriptions(Long userId, String search, boolean unlinkedOnly, Pageable pageable) {
        return transactionDescriptionRepository.findDescriptions(userId, search, unlinkedOnly, pageable);
    }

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
