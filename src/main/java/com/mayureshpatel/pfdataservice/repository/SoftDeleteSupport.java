package com.mayureshpatel.pfdataservice.repository;

public interface SoftDeleteSupport {

    default String getSoftDeleteFilter() {
        return "deleted_at IS NULL";
    }

    default String andSoftDeleteFilter() {
        return " AND " + getSoftDeleteFilter();
    }

    default String softDeleteUpdate(String tableName) {
        return "UPDATE " + tableName + " SET deleted_at = CURRENT_TIMESTAMP";
    }
}
