package com.mayureshpatel.pfdataservice.service;

import com.mayureshpatel.pfdataservice.config.CacheConfig;
import com.mayureshpatel.pfdataservice.domain.currency.Currency;
import com.mayureshpatel.pfdataservice.exception.ResourceNotFoundException;
import com.mayureshpatel.pfdataservice.repository.currency.CurrencyRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.cache.annotation.Cacheable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CurrencyService {

    private final CurrencyRepository currencyRepository;

    @Cacheable(CacheConfig.CURRENCIES_CACHE)
    public List<Currency> getAllActiveCurrencies() {
        return this.currencyRepository.findByIsActive();
    }

    public Currency getCurrencyByCode(String code) throws ResourceNotFoundException {
        return this.currencyRepository.findById(code)
                .orElseThrow(() -> new ResourceNotFoundException("Currency with code " + code + " not found"));
    }
}
