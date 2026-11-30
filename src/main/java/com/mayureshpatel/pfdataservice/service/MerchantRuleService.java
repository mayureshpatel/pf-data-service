package com.mayureshpatel.pfdataservice.service;

import com.mayureshpatel.pfdataservice.domain.TableAudit;
import com.mayureshpatel.pfdataservice.domain.category.MatchType;
import com.mayureshpatel.pfdataservice.domain.merchant.Merchant;
import com.mayureshpatel.pfdataservice.domain.merchant.MerchantRule;
import com.mayureshpatel.pfdataservice.domain.transaction.Transaction;
import com.mayureshpatel.pfdataservice.domain.user.User;
import com.mayureshpatel.pfdataservice.dto.merchant.AppliedMerchantChangeDto;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantRuleApplyRequest;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantRuleApplyResultDto;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantRuleApplyRule;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantRuleCreateRequest;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantRuleDto;
import com.mayureshpatel.pfdataservice.dto.merchant.MerchantRuleUpdateRequest;
import com.mayureshpatel.pfdataservice.dto.transaction.DescriptionAmountDto;
import com.mayureshpatel.pfdataservice.exception.ResourceNotFoundException;
import com.mayureshpatel.pfdataservice.mapper.MerchantRuleDtoMapper;
import com.mayureshpatel.pfdataservice.repository.merchant.MerchantRuleRepository;
import com.mayureshpatel.pfdataservice.repository.transaction.TransactionDescriptionRepository;
import com.mayureshpatel.pfdataservice.repository.transaction.TransactionRepository;
import com.mayureshpatel.pfdataservice.repository.user.UserRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import java.util.stream.Stream;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MerchantRuleService {

    private static final String RULE_NOT_FOUND = "Rule not found";

    private final MerchantRuleRepository merchantRuleRepository;
    private final UserRepository userRepository;
    private final MerchantService merchantService;
    private final TransactionRepository transactionRepository;
    private final TransactionDescriptionRepository transactionDescriptionRepository;
    private final MerchantRuleMatchCounter matchCounter;
    private final MerchantRuleMatchPreviewService matchPreviewService;

    @Transactional(readOnly = true)
    public List<MerchantRuleDto> getRules(Long userId) {
        List<MerchantRule> rules = merchantRuleRepository.findByUserId(userId);
        if (rules.isEmpty()) {
            return List.of();
        }
        return withCounts(userId, rules).toList();
    }

    @Transactional(readOnly = true)
    public List<MerchantRuleDto> getRulesForMerchant(Long userId, Long merchantId) {
        merchantService.requireOwnedMerchant(userId, merchantId);
        List<MerchantRule> allRules = merchantRuleRepository.findByUserId(userId);
        List<MerchantRule> rules = allRules.stream()
                .filter(rule -> rule.getMerchant() != null && merchantId.equals(rule.getMerchant().getId()))
                .toList();
        if (rules.isEmpty()) {
            return List.of();
        }
        Map<Long, MerchantRule> byId = rules.stream()
                .collect(Collectors.toMap(MerchantRule::getId, Function.identity()));
        return withCounts(userId, rules)
                .map(dto -> dto.toBuilder()
                        .losses(matchPreviewService.losses(userId, allRules, byId.get(dto.id())))
                        .build())
                .toList();
    }

    private Stream<MerchantRuleDto> withCounts(Long userId, List<MerchantRule> rules) {
        List<DescriptionAmountDto> ledger = transactionDescriptionRepository.findDescriptionAmounts(userId);
        Map<Long, MerchantRuleMatchCounter.Counts> counts = matchCounter.count(rules, ledger);
        return rules.stream()
                .map(rule -> {
                    MerchantRuleMatchCounter.Counts ruleCounts = counts.get(rule.getId());
                    return MerchantRuleDtoMapper.toDto(rule).toBuilder()
                            .matchedDescriptionCount(ruleCounts.descriptionCount())
                            .matchedTransactionCount(ruleCounts.transactionCount())
                            .build();
                });
    }

    @Transactional
    public Long createRule(Long userId, MerchantRuleCreateRequest request) {
        User user = userRepository.findById(userId)
                .orElseThrow(() -> new ResourceNotFoundException("User not found"));

        merchantService.requireOwnedMerchants(userId, List.of(request.getMerchantId()));

        MerchantRule rule = MerchantRule.builder()
                .user(user)
                .keywords(request.getKeywords())
                .matchType(request.getMatchType() != null ? request.getMatchType() : MatchType.OR)
                .priority(request.getPriority() != null ? request.getPriority() : 0)
                .merchant(Merchant.builder().id(request.getMerchantId()).build())
                .minAmount(request.getMinAmount())
                .maxAmount(request.getMaxAmount())
                .audit(TableAudit.insertAudit(user))
                .build();

        return merchantRuleRepository.insertAndReturnId(rule);
    }

    @Transactional
    public int updateRule(Long userId, MerchantRuleUpdateRequest request) {
        MerchantRule rule = requireOwnedRule(userId, request.getId());

        merchantService.requireOwnedMerchants(userId, List.of(request.getMerchantId()));

        MerchantRule updatedRule = rule.toBuilder()
                .keywords(request.getKeywords())
                .matchType(request.getMatchType() != null ? request.getMatchType() : MatchType.OR)
                .merchant(Merchant.builder().id(request.getMerchantId()).build())
                .priority(request.getPriority() != null ? request.getPriority() : 0)
                .minAmount(request.getMinAmount())
                .maxAmount(request.getMaxAmount())
                .audit(TableAudit.updateAudit(rule.getUser()))
                .build();

        return merchantRuleRepository.update(updatedRule);
    }

    @Transactional
    public void deleteRule(Long userId, Long ruleId) {
        requireOwnedRule(userId, ruleId);
        merchantRuleRepository.deleteById(ruleId, userId);
    }

    private Long resolveMerchant(Long userId, MerchantRuleApplyRule rule) {
        if (rule.merchantId() != null) {
            return rule.merchantId();
        }
        return merchantService.findOrCreateByName(userId, rule.newMerchantName());
    }

    private MerchantRule requireOwnedRule(Long userId, Long ruleId) {
        MerchantRule rule = merchantRuleRepository.findById(ruleId)
                .orElseThrow(() -> new ResourceNotFoundException(RULE_NOT_FOUND));

        if (!rule.getUser().getId().equals(userId)) {
            throw new AccessDeniedException("You do not own this rule");
        }
        return rule;
    }

    @Transactional
    public MerchantRuleApplyResultDto createAndApply(Long userId, MerchantRuleApplyRequest request) {
        List<Long> ids = request.transactionIds().stream().distinct().toList();
        List<Transaction> chosen = transactionRepository.findAllById(userId, ids);
        if (chosen.size() != ids.size()) {
            throw new AccessDeniedException("Access denied to transaction");
        }

        Long merchantId = resolveMerchant(userId, request.rule());
        Long ruleId = createRule(userId, request.rule().toCreateRequest(merchantId));

        List<Transaction> toChange = chosen.stream()
                .filter(transaction -> transaction.getMerchant() == null
                        || !merchantId.equals(transaction.getMerchant().getId()))
                .toList();

        if (!toChange.isEmpty()) {
            transactionRepository.overwriteMerchant(userId, merchantId, toChange.stream().map(Transaction::getId).toList());
        }

        List<AppliedMerchantChangeDto> changes = toChange.stream()
                .map(transaction -> new AppliedMerchantChangeDto(transaction.getId(),
                        transaction.getMerchant() == null ? null : transaction.getMerchant().getId()))
                .toList();
        return new MerchantRuleApplyResultDto(ruleId, merchantId, changes);
    }
}
