package com.mayureshpatel.pfdataservice.repository.file_import_history;

import com.mayureshpatel.pfdataservice.domain.transaction.FileImportHistory;
import com.mayureshpatel.pfdataservice.dto.transaction.fileimport.FileImportCreateRequest;
import com.mayureshpatel.pfdataservice.repository.JdbcRepository;
import com.mayureshpatel.pfdataservice.repository.file_import_history.mapper.FileImportHistoryRowMapper;
import com.mayureshpatel.pfdataservice.repository.file_import_history.query.FileImportHistoryQueries;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.stereotype.Repository;

import java.sql.Types;
import java.util.Optional;

@Repository
@RequiredArgsConstructor
public class FileImportHistoryRepository implements JdbcRepository<FileImportHistory, Long> {

    private final JdbcClient jdbcClient;
    private final FileImportHistoryRowMapper rowMapper;

    @Override
    public Optional<FileImportHistory> findById(Long id) {
        return jdbcClient.sql(FileImportHistoryQueries.FIND_BY_ID)
                .param("id", id)
                .query(rowMapper)
                .optional();
    }

    public boolean existsByAccountIdAndFingerprint(Long accountId, String fileHash, String contentHash) {
        return Boolean.TRUE.equals(jdbcClient.sql(FileImportHistoryQueries.EXISTS_BY_ACCOUNT_ID_AND_FINGERPRINT)
                .param("accountId", accountId)
                .param("fileHash", fileHash, Types.VARCHAR)
                .param("contentHash", contentHash, Types.VARCHAR)
                .query(Boolean.class)
                .single());
    }

    public int insert(FileImportCreateRequest request) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        Long accountId = Long.parseLong(request.getAccountId());
        jdbcClient.sql(FileImportHistoryQueries.INSERT)
                .param("accountId", accountId)
                .param("fileHash", request.getFileHash())
                .param("contentHash", null, Types.VARCHAR)
                .param("fileName", request.getFileName())
                .param("transactionCount", 0)
                .update(keyHolder);

        return keyHolder.getKey().intValue();
    }

    public int save(FileImportHistory history) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcClient.sql(FileImportHistoryQueries.INSERT)
                .param("accountId", history.getAccount().getId())
                .param("fileHash", history.getFileHash())
                .param("contentHash", history.getContentHash(), Types.VARCHAR)
                .param("fileName", history.getFileName())
                .param("transactionCount", history.getTransactionCount())
                .update(keyHolder);

        return keyHolder.getKey().intValue();
    }
}
