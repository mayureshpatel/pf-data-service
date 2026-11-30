package com.mayureshpatel.pfdataservice.domain.bank;

import lombok.Getter;

@Getter
public enum BankName {
    CAPITAL_ONE("Capital One"),
    DISCOVER("Discover"),
    SYNOVUS("Synovus"),
    ALLY("Ally"),
    FIDELITY_RETIREMENT("Fidelity 401(k)"),
    FIDELITY_BROKERAGE("Fidelity brokerage"),
    STANDARD("Standard CSV"),
    UNIVERSAL("Universal CSV");

    private final String displayName;

    BankName(String displayName) {
        this.displayName = displayName;
    }

    public static BankName fromString(String text) {
        for (BankName b : BankName.values()) {
            if (b.name().equalsIgnoreCase(text) || b.displayName.equalsIgnoreCase(text)) {
                return b;
            }
        }
        throw new IllegalArgumentException("No enum constant for string: " + text);
    }
}