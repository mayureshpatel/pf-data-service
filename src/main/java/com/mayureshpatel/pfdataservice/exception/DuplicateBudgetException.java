package com.mayureshpatel.pfdataservice.exception;

public class DuplicateBudgetException extends RuntimeException {
    private static final long serialVersionUID = 1L;

    public DuplicateBudgetException(String message) {
        super(message);
    }

    public DuplicateBudgetException(String message, Throwable cause) {
        super(message, cause);
    }
}
