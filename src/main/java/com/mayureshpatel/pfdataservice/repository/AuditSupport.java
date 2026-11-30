package com.mayureshpatel.pfdataservice.repository;

import java.time.OffsetDateTime;

public interface AuditSupport {

    default OffsetDateTime getCurrentTimestamp() {
        return OffsetDateTime.now();
    }

    default String insertAuditColumns(boolean includeCreatedBy) {
        return includeCreatedBy
                ? ", created_at, created_by"
                : ", created_at";
    }

    default String updateAuditColumns(boolean includeUpdatedBy) {
        return includeUpdatedBy
                ? ", updated_at = CURRENT_TIMESTAMP, updated_by = ?"
                : ", updated_at = CURRENT_TIMESTAMP";
    }
}
