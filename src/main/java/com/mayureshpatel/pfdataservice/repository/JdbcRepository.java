package com.mayureshpatel.pfdataservice.repository;

import java.util.List;
import java.util.Optional;

public interface JdbcRepository<T, ID> {

    default int insert(T entity) {
        throw new UnsupportedOperationException();
    }

    default int update(T entity) {
        throw new UnsupportedOperationException();
    }

    default Optional<T> findById(ID id) {
        throw new UnsupportedOperationException();
    }

    default Optional<T> findById(ID id, Long userId) {
        throw new UnsupportedOperationException("findById with userId is not implemented");
    }

    default List<T> findAll() {
        throw new UnsupportedOperationException();
    }

    default int delete(T entity) {
        throw new UnsupportedOperationException();
    }

    default int deleteById(ID id) {
        throw new UnsupportedOperationException();
    }

    default int deleteById(ID id, Long deletedBy) {
        throw new UnsupportedOperationException();
    }

    default long count() {
        throw new UnsupportedOperationException();
    }
}
