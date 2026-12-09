package com.mayureshpatel.pfdataservice.repository.transaction.query;

import lombok.NoArgsConstructor;

@NoArgsConstructor(access = lombok.AccessLevel.PRIVATE)
public final class NetWorthQueries {

    public static final String AND_ACCOUNTS = " and accounts.id in (:accountIds)";

    // language=SQL
    public static final String FIND_MONTHLY_NET_FLOW = """
            select transactions.account_id,
                   to_char(date_trunc('month', transactions.date at time zone 'UTC'), 'YYYY-MM') as flow_month,
                   sum(case
                           when transactions.type in ('INCOME', 'TRANSFER_IN', 'CONTRIBUTION', 'EMPLOYER_CONTRIBUTION', 'EARNINGS', 'REFUND') then abs(transactions.amount)
                           when transactions.type = 'ADJUSTMENT' then transactions.amount
                           else -abs(transactions.amount)
                       end) as net_flow
            from transactions
                     join accounts on accounts.id = transactions.account_id
            where accounts.user_id = :userId
              and accounts.balance_mode = 'DERIVED'
              and transactions.deleted_at is null
              and transactions.date >= :from
            group by transactions.account_id, flow_month
            """;

    // language=SQL
    public static final String FIND_FIRST_TRANSACTION_DATES = """
            select transactions.account_id,
                   min((transactions.date at time zone 'UTC')::date) as first_date
            from transactions
                     join accounts on accounts.id = transactions.account_id
            where accounts.user_id = :userId
              and transactions.deleted_at is null
            group by transactions.account_id
            """;

    // language=SQL
    public static final String FIND_RECORDED_BALANCES = """
            select account_snapshots.account_id,
                   account_snapshots.snapshot_date,
                   account_snapshots.balance
            from account_snapshots
                     join accounts on accounts.id = account_snapshots.account_id
            where accounts.user_id = :userId
            """;

    // language=SQL
    public static final String FIND_STORY_FLOWS = """
            select transactions.account_id,
                   coalesce(sum(transactions.amount) filter (where transactions.type in ('INCOME', 'TRANSFER_IN', 'REFUND')), 0) as deposits,
                   coalesce(sum(transactions.amount) filter (where transactions.type in ('EXPENSE', 'TRANSFER_OUT', 'TRANSFER')), 0) as withdrawals,
                   coalesce(sum(transactions.amount) filter (where transactions.type not in ('INCOME', 'TRANSFER_IN', 'REFUND', 'EXPENSE', 'TRANSFER_OUT', 'TRANSFER')), 0) as other_flow
            from transactions
                     join accounts on accounts.id = transactions.account_id
            where accounts.user_id = :userId
              and transactions.deleted_at is null
              and transactions.date >= :start
              and transactions.date < :end
            group by transactions.account_id
            """;

    // language=SQL
    public static final String FIND_INCOME_EXPENSE = """
            select coalesce(sum(transactions.amount) filter (where transactions.type = 'INCOME'), 0) as income,
                   coalesce(sum(case when transactions.type = 'REFUND' then -transactions.amount else transactions.amount end)
                       filter (where transactions.type in ('EXPENSE', 'REFUND')), 0) as expense
            from transactions
                     join accounts on accounts.id = transactions.account_id
            where accounts.user_id = :userId
              and transactions.deleted_at is null
              and transactions.type in ('INCOME', 'EXPENSE', 'REFUND')
              and transactions.date >= :start
              and transactions.date < :end
            """;
}
