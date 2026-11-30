package com.mayureshpatel.pfdataservice.service;

import com.mayureshpatel.pfdataservice.config.CacheConfig;
import com.mayureshpatel.pfdataservice.dto.account.AccountTypeCreateRequest;
import com.mayureshpatel.pfdataservice.dto.account.AccountTypeDto;
import com.mayureshpatel.pfdataservice.mapper.AccountTypeDtoMapper;
import com.mayureshpatel.pfdataservice.repository.account.AccountTypeRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.CacheEvict;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;

import java.util.List;

@Service
@RequiredArgsConstructor
public class AccountTypeService {

    private final AccountTypeRepository accountTypeRepository;

    @Cacheable(CacheConfig.ACCOUNT_TYPES_CACHE)
    public List<AccountTypeDto> getAllActiveAccountTypes() {
        return AccountTypeDtoMapper.toDto(accountTypeRepository.findByIsActiveTrueOrderBySortOrder());
    }

    @CacheEvict(value = CacheConfig.ACCOUNT_TYPES_CACHE, allEntries = true)
    public int create(AccountTypeCreateRequest request) {
        return accountTypeRepository.insert(request);
    }

    @CacheEvict(value = CacheConfig.ACCOUNT_TYPES_CACHE, allEntries = true)
    public int delete(String code) {
        return accountTypeRepository.deleteByCode(code);
    }
}
