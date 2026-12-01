package com.mayureshpatel.pfdataservice.repository.transaction;

import com.mayureshpatel.pfdataservice.domain.category.Category;
import com.mayureshpatel.pfdataservice.domain.merchant.Merchant;
import com.mayureshpatel.pfdataservice.domain.transaction.Tag;
import com.mayureshpatel.pfdataservice.domain.transaction.Transaction;
import com.mayureshpatel.pfdataservice.dto.transaction.CategoryTransactionsDto;
import com.mayureshpatel.pfdataservice.dto.transaction.TransactionCreateRequest;
import com.mayureshpatel.pfdataservice.repository.JdbcRepository;
import com.mayureshpatel.pfdataservice.repository.SoftDeleteSupport;
import com.mayureshpatel.pfdataservice.repository.SqlParams;
import com.mayureshpatel.pfdataservice.repository.category.mapper.CategoryRowMapper;
import com.mayureshpatel.pfdataservice.repository.merchant.mapper.MerchantRowMapper;
import com.mayureshpatel.pfdataservice.repository.tag.mapper.TagRowMapper;
import com.mayureshpatel.pfdataservice.repository.transaction.mapper.CategoryTransactionsRowMapper;
import com.mayureshpatel.pfdataservice.repository.transaction.mapper.TransactionDetailRowMapper;
import com.mayureshpatel.pfdataservice.repository.transaction.query.TransactionQueries;
import com.mayureshpatel.pfdataservice.repository.transaction.specification.TransactionSpecification;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Collectors;

@Repository("jdbcTransactionRepository")
@RequiredArgsConstructor
public class TransactionRepository implements JdbcRepository<Transaction, Long>, SoftDeleteSupport {

    private static final ZoneOffset UTC_ZONE = ZoneOffset.UTC;
    private static final String PARAM_START_DATE = "startDate";
    private static final String PARAM_END_DATE = "endDate";
    private static final String PARAM_ACCOUNT_ID = "accountId";
    private static final String PARAM_CATEGORY_ID = "categoryId";
    private static final String PARAM_AMOUNT = "amount";
    private static final String PARAM_DATE = "date";
    private static final String PARAM_DESCRIPTION = "description";
    private static final String PARAM_IDS = "ids";
    private static final String PARAM_APPLIED_ID = "appliedId";
    private static final String PARAM_PREVIOUS_ID = "previousId";
    private static final String MERCHANT_SORT_PROPERTY = "merchant.name";
    private static final String PARAM_TYPE = "type";
    private static final String PARAM_MERCHANT_ID = "merchantId";
    private static final int MAX_CANDIDATE_KEYWORDS = 20;

    private final JdbcClient jdbcClient;
    private final TransactionDetailRowMapper rowMapper;
    private final CategoryTransactionsRowMapper categoryTransactionsDtoMapper;
    private final CategoryRowMapper categoryRowMapper;
    private final MerchantRowMapper merchantRowMapper;

    @Override
    public Optional<Transaction> findById(Long id) {
        throw new UnsupportedOperationException("Use findById with userId");
    }

    @Override
    public Optional<Transaction> findById(Long id, Long userId) {
        return jdbcClient.sql(TransactionQueries.FIND_BY_ID_WITH_DETAILS)
                .param("id", id)
                .param(SqlParams.USER_ID, userId)
                .query(rowMapper)
                .optional();
    }

    @Override
    public List<Transaction> findAll() {
        return jdbcClient.sql(TransactionQueries.FIND_ALL)
                .query(rowMapper)
                .list();
    }

    public List<Transaction> findByUserId(Long userId) {
        return jdbcClient.sql(TransactionQueries.FIND_BY_USER_ID)
                .param(SqlParams.USER_ID, userId)
                .query(rowMapper)
                .list();
    }

    public List<Transaction> findMerchantlessByUserId(Long userId) {
        return jdbcClient.sql(TransactionQueries.FIND_MERCHANTLESS_BY_USER_ID)
                .param(SqlParams.USER_ID, userId)
                .query(rowMapper)
                .list();
    }

    public int overwriteCategory(Long userId, Long categoryId, List<Long> transactionIds) {
        return jdbcClient.sql(TransactionQueries.OVERWRITE_CATEGORY)
                .param(SqlParams.USER_ID, userId)
                .param(PARAM_CATEGORY_ID, categoryId)
                .param(PARAM_IDS, transactionIds)
                .update();
    }

    public int overwriteMerchant(Long userId, Long merchantId, List<Long> transactionIds) {
        return jdbcClient.sql(TransactionQueries.OVERWRITE_MERCHANT)
                .param(SqlParams.USER_ID, userId)
                .param(PARAM_MERCHANT_ID, merchantId)
                .param(PARAM_IDS, transactionIds)
                .update();
    }

    public List<Long> restoreCategory(Long userId, Long appliedCategoryId, Long previousCategoryId, List<Long> transactionIds) {
        return jdbcClient.sql(TransactionQueries.RESTORE_CATEGORY)
                .param(SqlParams.USER_ID, userId)
                .param(PARAM_APPLIED_ID, appliedCategoryId)
                .param(PARAM_PREVIOUS_ID, previousCategoryId)
                .param(PARAM_IDS, transactionIds)
                .query(Long.class)
                .list();
    }

    public List<Long> restoreMerchant(Long userId, Long appliedMerchantId, Long previousMerchantId, List<Long> transactionIds) {
        return jdbcClient.sql(TransactionQueries.RESTORE_MERCHANT)
                .param(SqlParams.USER_ID, userId)
                .param(PARAM_APPLIED_ID, appliedMerchantId)
                .param(PARAM_PREVIOUS_ID, previousMerchantId)
                .param(PARAM_IDS, transactionIds)
                .query(Long.class)
                .list();
    }

    public int assignMerchantsWhereMissing(Long userId, Map<Long, Long> merchantByTransaction) {
        if (merchantByTransaction == null || merchantByTransaction.isEmpty()) {
            return 0;
        }
        List<Map.Entry<Long, Long>> entries = List.copyOf(merchantByTransaction.entrySet());
        int batchSize = 500;
        int changed = 0;
        for (int from = 0; from < entries.size(); from += batchSize) {
            List<Map.Entry<Long, Long>> chunk = entries.subList(from, Math.min(from + batchSize, entries.size()));
            JdbcClient.StatementSpec spec = jdbcClient
                    .sql(TransactionQueries.assignMerchantsChunk(chunk.size()))
                    .param(SqlParams.USER_ID, userId);
            for (int i = 0; i < chunk.size(); i++) {
                spec = spec.param(TransactionQueries.ASSIGN_ID_PARAM_PREFIX + i, chunk.get(i).getKey())
                        .param(TransactionQueries.ASSIGN_MERCHANT_PARAM_PREFIX + i, chunk.get(i).getValue());
            }
            changed += spec.update();
        }
        return changed;
    }

    public List<Transaction> findCandidatesByDescriptionKeywords(Long userId, List<String> keywords) {
        List<String> patterns = toLikePatterns(keywords);
        if (patterns.size() <= MAX_CANDIDATE_KEYWORDS) {
            return findCandidatesByPatterns(userId, patterns);
        }
        Map<Long, Transaction> byId = new LinkedHashMap<>();
        for (int from = 0; from < patterns.size(); from += MAX_CANDIDATE_KEYWORDS) {
            List<String> chunk = patterns.subList(from, Math.min(from + MAX_CANDIDATE_KEYWORDS, patterns.size()));
            findCandidatesByPatterns(userId, chunk).forEach(transaction -> byId.putIfAbsent(transaction.getId(), transaction));
        }
        return byId.values().stream()
                .sorted(Comparator.comparing(Transaction::getTransactionDate,
                        Comparator.nullsLast(Comparator.<OffsetDateTime>reverseOrder())))
                .toList();
    }

    private List<Transaction> findCandidatesByPatterns(Long userId, List<String> patterns) {
        if (patterns.isEmpty()) {
            return List.of();
        }
        JdbcClient.StatementSpec spec = jdbcClient
                .sql(TransactionQueries.findCandidatesByDescriptionKeywords(patterns.size()))
                .param(SqlParams.USER_ID, userId);
        for (int i = 0; i < patterns.size(); i++) {
            spec = spec.param(TransactionQueries.CANDIDATE_KEYWORD_PARAM_PREFIX + i, patterns.get(i));
        }
        return spec.query(rowMapper).list();
    }

    private static List<String> toLikePatterns(List<String> keywords) {
        if (keywords == null) {
            return List.of();
        }
        return keywords.stream()
                .filter(k -> k != null && !k.isBlank())
                .map(k -> "%" + k.toLowerCase(Locale.ROOT)
                        .replace("\\", "\\\\")
                        .replace("%", "\\%")
                        .replace("_", "\\_") + "%")
                .distinct()
                .toList();
    }

    public List<Transaction> findExistingForDuplicateCheck(Long accountId, OffsetDateTime startDate, OffsetDateTime endDate) {
        return jdbcClient.sql(TransactionQueries.FIND_EXISTING_FOR_DUPLICATE_CHECK)
                .param(PARAM_ACCOUNT_ID, accountId)
                .param(PARAM_START_DATE, startDate)
                .param(PARAM_END_DATE, endDate)
                .query(rowMapper)
                .list();
    }

    public int insert(TransactionCreateRequest request) {
        KeyHolder keyHolder = new GeneratedKeyHolder();

        jdbcClient.sql(TransactionQueries.INSERT)
                .param(PARAM_ACCOUNT_ID, request.getAccountId())
                .param(PARAM_CATEGORY_ID, request.getCategoryId())
                .param(PARAM_AMOUNT, request.getAmount())
                .param(PARAM_DATE, request.getTransactionDate())
                .param("postDate", request.getPostDate())
                .param(PARAM_DESCRIPTION, request.getDescription())
                .param(PARAM_TYPE, request.getType())
                .param(PARAM_MERCHANT_ID, request.getMerchantId())
                .update(keyHolder);

        return keyHolder.getKey().intValue();
    }

    @Override
    public int insert(Transaction transaction) {
        KeyHolder keyHolder = new GeneratedKeyHolder();

        jdbcClient.sql(TransactionQueries.INSERT)
                .param(PARAM_ACCOUNT_ID, transaction.getAccount().getId())
                .param(PARAM_CATEGORY_ID, transaction.getCategory() != null ? transaction.getCategory().getId() : null)
                .param(PARAM_AMOUNT, transaction.getAmount())
                .param(PARAM_DATE, transaction.getTransactionDate())
                .param("postDate", transaction.getPostDate())
                .param(PARAM_DESCRIPTION, transaction.getDescription())
                .param(PARAM_TYPE, transaction.getType().name())
                .param(PARAM_MERCHANT_ID, transaction.getMerchant() != null ? transaction.getMerchant().getId() : null)
                .update(keyHolder);

        return keyHolder.getKey().intValue();
    }

    public int update(Long userId, Transaction transaction) {
        return jdbcClient.sql(TransactionQueries.UPDATE)
                .param("id", transaction.getId())
                .param(SqlParams.USER_ID, userId)
                .param(PARAM_CATEGORY_ID, transaction.getCategory() != null ? transaction.getCategory().getId() : null)
                .param(PARAM_AMOUNT, transaction.getAmount())
                .param(PARAM_DATE, transaction.getTransactionDate())
                .param("postDate", transaction.getPostDate())
                .param(PARAM_DESCRIPTION, transaction.getDescription())
                .param(PARAM_TYPE, transaction.getType().name())
                .param(PARAM_MERCHANT_ID, transaction.getMerchant() != null ? transaction.getMerchant().getId() : null)
                .param(PARAM_ACCOUNT_ID, transaction.getAccount() != null ? transaction.getAccount().getId() : null)
                .update();
    }

    public Integer insertAll(List<TransactionCreateRequest> requestList) {
        if (requestList == null || requestList.isEmpty()) {
            return 0;
        }

        int totalInserted = 0;
        int batchSize = 500;

        for (int i = 0; i < requestList.size(); i += batchSize) {
            int toIndex = Math.min(i + batchSize, requestList.size());
            List<TransactionCreateRequest> chunk = requestList.subList(i, toIndex);
            totalInserted += insertChunk(chunk);
        }

        return totalInserted;
    }

    private int insertChunk(List<TransactionCreateRequest> chunk) {
        StringBuilder sql = new StringBuilder("""
            insert into transactions
                (amount, date, post_date, description, merchant_id, type, account_id, category_id, created_at, updated_at)
            values
            """);

        Map<String, Object> params = new HashMap<>();

        for (int i = 0; i < chunk.size(); i++) {
            TransactionCreateRequest req = chunk.get(i);
            
            sql.append(String.format("( :amount_%d, :date_%d, :postDate_%d, :description_%d, :merchantId_%d, :type_%d, :accountId_%d, :categoryId_%d, CURRENT_TIMESTAMP, CURRENT_TIMESTAMP )", 
                i, i, i, i, i, i, i, i));
            
            if (i < chunk.size() - 1) {
                sql.append(",\n");
            }

            params.put("amount_" + i, req.getAmount());
            params.put("date_" + i, req.getTransactionDate());
            params.put("postDate_" + i, req.getPostDate());
            params.put("description_" + i, req.getDescription());
            params.put("merchantId_" + i, req.getMerchantId());
            params.put("type_" + i, req.getType());
            params.put("accountId_" + i, req.getAccountId());
            params.put("categoryId_" + i, req.getCategoryId());
        }

        return jdbcClient.sql(sql.toString())
                .params(params)
                .update();
    }

    public Integer updateAll(Long userId, List<Transaction> requestList) {
        return requestList.stream()
                .map(t -> this.update(userId, t))
                .mapToInt(Integer::intValue).sum();
    }

    @Override
    public int deleteById(Long id, Long userId) {
        return jdbcClient.sql(TransactionQueries.DELETE_BY_ID)
                .param("id", id)
                .param(SqlParams.USER_ID, userId)
                .update();
    }

    @Override
    public int deleteById(Long id) {
        throw new UnsupportedOperationException("Use deleteById with userId");
    }

    @Override
    public long count() {
        return jdbcClient.sql(TransactionQueries.COUNT)
                .query(Long.class)
                .single();
    }

    public long countByAccountId(Long accountId) {
        return jdbcClient.sql(TransactionQueries.COUNT_BY_ACCOUNT_ID)
                .param(PARAM_ACCOUNT_ID, accountId)
                .query(Long.class)
                .single();
    }

    public long countByCategoryId(Long categoryId) {
        return jdbcClient.sql(TransactionQueries.COUNT_BY_CATEGORY_ID)
                .param(PARAM_CATEGORY_ID, categoryId)
                .query(Long.class)
                .single();
    }

    public List<CategoryTransactionsDto> getCountByCategory(Long userId) {
        return jdbcClient.sql(TransactionQueries.COUNT_BY_CATEGORY)
                .param(SqlParams.USER_ID, userId)
                .query(categoryTransactionsDtoMapper)
                .list();
    }

    public List<Category> getCategoriesWithTransactions(Long userId) {
        return jdbcClient.sql(TransactionQueries.CATEGORIES_WITH_TRANSACTIONS)
                .param(SqlParams.USER_ID, userId)
                .query(categoryRowMapper)
                .list();
    }

    public List<Merchant> getMerchantsWithTransactions(Long userId) {
        return jdbcClient.sql(TransactionQueries.MERCHANTS_WITH_TRANSACTIONS)
                .param(SqlParams.USER_ID, userId)
                .query(merchantRowMapper)
                .list();
    }

    public List<Transaction> findRecentNonTransferTransactions(Long userId, LocalDate startDate) {
        return jdbcClient.sql(TransactionQueries.FIND_RECENT_NON_TRANSFER)
                .param(SqlParams.USER_ID, userId)
                .param(PARAM_START_DATE, startDate.atStartOfDay(UTC_ZONE).toOffsetDateTime())
                .query(rowMapper)
                .list();
    }

    public List<Transaction> findTransferInOnCreditCardAccounts(Long userId) {
        return jdbcClient.sql(TransactionQueries.FIND_TRANSFER_IN_ON_CREDIT_CARD_ACCOUNTS)
                .param(SqlParams.USER_ID, userId)
                .query(rowMapper)
                .list();
    }

    public List<Transaction> findAllById(Long userId, List<Long> ids) {
        if (ids == null || ids.isEmpty()) return List.of();
        return jdbcClient.sql(TransactionQueries.FIND_ALL_BY_IDS_WITH_DETAILS)
                .param(PARAM_IDS, ids)
                .param(SqlParams.USER_ID, userId)
                .query(rowMapper)
                .list();
    }

    public void deleteAll(Long userId, List<Transaction> transactions) {
        List<Long> ids = transactions.stream()
                .map(Transaction::getId)
                .filter(Objects::nonNull)
                .toList();
        if (ids.isEmpty()) {
            return;
        }
        jdbcClient.sql(TransactionQueries.DELETE_BY_IDS)
                .param(PARAM_IDS, ids)
                .param(SqlParams.USER_ID, userId)
                .update();
    }

    public BigDecimal getNetFlowFromDate(Long accountId, LocalDate date) {
        return jdbcClient.sql(TransactionQueries.GET_NET_FLOW_FROM_DATE)
                .param(PARAM_ACCOUNT_ID, accountId)
                .param(PARAM_DATE, date.atStartOfDay(UTC_ZONE).toOffsetDateTime())
                .query(BigDecimal.class)
                .optional()
                .orElse(BigDecimal.ZERO);
    }

    public List<Transaction> findExpensesSince(Long userId, LocalDate startDate) {
        return jdbcClient.sql(TransactionQueries.FIND_EXPENSES_SINCE)
                .param(SqlParams.USER_ID, userId)
                .param(PARAM_START_DATE, startDate.atStartOfDay(UTC_ZONE).toOffsetDateTime())
                .query(rowMapper)
                .list();
    }

    public Page<Transaction> findAll(TransactionSpecification.FilterResult filter, Pageable pageable) {
        String baseFrom = "from transactions " +
                TransactionQueries.ENRICHED_JOINS + " " +
                "where " + filter.whereClause();

        long total = jdbcClient.sql("select count(*) " + baseFrom)
                .params(filter.parameters())
                .query(Long.class)
                .single();

        String sortClause = resolveSortClause(pageable);

        String pageSql = "select " + TransactionQueries.ENRICHED_COLUMNS + " " + baseFrom + sortClause +
                " limit :limit offset :offset";

        Map<String, Object> params = new HashMap<>(filter.parameters());
        params.put("limit", pageable.getPageSize());
        params.put("offset", pageable.getOffset());

        List<Transaction> content = jdbcClient.sql(pageSql)
                .params(params)
                .query(rowMapper)
                .list();

        return new PageImpl<>(attachTags(content), pageable, total);
    }

    private String resolveSortClause(Pageable pageable) {
        if (!pageable.getSort().isSorted()) {
            return " order by transactions.date desc";
        }

        Sort.Order order = pageable.getSort().iterator().next();
        String col = resolveSortColumn(order.getProperty());
        String direction = order.getDirection().isAscending() ? "asc" : "desc";
        if (MERCHANT_SORT_PROPERTY.equals(order.getProperty())) {
            return resolveMerchantSortClause(direction);
        }
        return " order by " + col + " " + direction;
    }

    private String resolveMerchantSortClause(String direction) {
        String nulls = "asc".equals(direction) ? "nulls last" : "nulls first";
        return " order by lower(merchants.name) " + direction + " " + nulls +
                ", transactions.date desc, transactions.id desc";
    }

    private String resolveSortColumn(String property) {
        return switch (property) {
            case "date" -> "transactions.date";
            case "description" -> "transactions.description";
            case MERCHANT_SORT_PROPERTY -> "merchants.name";
            case "category.name" -> "categories.name";
            case "amount" -> "transactions.amount";
            case "type" -> "transactions.type";
            case "account.name" -> "accounts.name";
            default -> "transactions.date";
        };
    }

    private List<Transaction> attachTags(List<Transaction> content) {
        List<Long> transactionIds = content.stream().map(Transaction::getId).toList();
        Map<Long, List<Tag>> tagsByTransactionId = findTagsByTransactionIds(transactionIds);
        List<Transaction> withTags = new java.util.ArrayList<>(content.size());
        for (Transaction t : content) {
            withTags.add(t.toBuilder().tags(tagsByTransactionId.getOrDefault(t.getId(), List.of())).build());
        }
        return withTags;
    }

    private Map<Long, List<Tag>> findTagsByTransactionIds(List<Long> transactionIds) {
        if (transactionIds.isEmpty()) {
            return Map.of();
        }
        return jdbcClient.sql(TransactionQueries.FIND_TAGS_BY_TRANSACTION_IDS)
                .param("transactionIds", transactionIds)
                .query((rs, rowNum) -> Map.entry(rs.getLong("transaction_id"), TagRowMapper.mapRow(rs, "")))
                .list()
                .stream()
                .collect(Collectors.groupingBy(Map.Entry::getKey, Collectors.mapping(Map.Entry::getValue, Collectors.toList())));
    }
}
