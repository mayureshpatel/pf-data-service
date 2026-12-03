package com.mayureshpatel.pfdataservice.dto.report.networth;

public enum NetWorthMeasure {
    NET_WORTH,
    ASSETS,
    DEBTS;

    public boolean includes(String kind) {
        return this == NET_WORTH || this.name().startsWith(kind);
    }
}
