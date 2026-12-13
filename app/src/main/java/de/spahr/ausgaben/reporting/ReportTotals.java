package de.spahr.ausgaben.reporting;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.*;

/** Read-only aggregation of native-currency account values and categorized cash flows. */
public final class ReportTotals {
    public static final class Rate {
        final String from, to;
        final long date;
        final double value;
        public Rate(String from, String to, long date, double value) {
            this.from = ReportCurrency.key(from); this.to = ReportCurrency.key(to); this.date = date; this.value = value;
        }
    }

    private final String base;
    private final List<Rate> rates;
    private final Set<String> scope;
    private final Set<String> seen = new HashSet<>();
    private final Set<String> balanceIssues = new LinkedHashSet<>();
    private final Set<String> flowIssues = new LinkedHashSet<>();
    private long assets, liabilities, income, expenses;
    private final Map<String, Long> balanceRows = new LinkedHashMap<>();
    private final List<FlowRow> flowRows = new ArrayList<>();

    public static final class FlowRow {
        public final String account, category, description;
        public final long date, cents;
        public final boolean income;
        FlowRow(String account, String category, String description, long date, long cents, boolean income) {
            this.account = account; this.category = category; this.description = description;
            this.date = date; this.cents = cents; this.income = income;
        }
    }

    public Map<String, Long> balanceRows() {
        return Collections.unmodifiableMap(new LinkedHashMap<>(balanceRows));
    }
    public List<FlowRow> flowRows() {
        return Collections.unmodifiableList(new ArrayList<>(flowRows));
    }

    /** Null scope means all accounts. A non-null scope selects unique account keys. */
    public ReportTotals(String base, Collection<Rate> rates, Collection<String> scope) {
        this.base = ReportCurrency.key(base);
        if (this.base.isEmpty()) throw new IllegalArgumentException("Base currency required");
        this.rates = new ArrayList<>(rates);
        this.scope = scope == null ? null : new HashSet<>();
        if (scope != null) for (String account : scope) this.scope.add(key(account));
    }

    private static String key(String value) {
        return value == null ? "" : value.trim().toUpperCase(Locale.ROOT);
    }

    private boolean selected(String account) {
        return scope == null || scope.contains(key(account));
    }

    /** Use the latest available rate on or before the valuation/transaction date. */
    private BigDecimal rate(String currency, long date) {
        String from = ReportCurrency.key(currency);
        if (from.isEmpty()) return null;
        if (from.equals(base)) return BigDecimal.ONE;
        Rate best = null;
        boolean inverse = false;
        for (Rate r : rates) {
            if (r.date > date || !Double.isFinite(r.value) || r.value <= 0) continue;
            boolean direct = r.from.equals(from) && r.to.equals(base);
            boolean reverse = r.to.equals(from) && r.from.equals(base);
            if (!direct && !reverse) continue;
            if (best == null || r.date > best.date || (r.date == best.date && direct && inverse)) {
                best = r; inverse = reverse;
            }
        }
        if (best == null) return null;
        BigDecimal value = BigDecimal.valueOf(best.value);
        return inverse ? BigDecimal.ONE.divide(value, java.math.MathContext.DECIMAL128) : value;
    }

    private Long convert(long cents, String currency, long date) {
        if (cents == 0) return 0L;
        BigDecimal rate = rate(currency, date);
        return rate == null ? null : BigDecimal.valueOf(cents).multiply(rate)
                .setScale(0, RoundingMode.HALF_UP).longValueExact();
    }

    /** One signed value per account: investment valuation replaces, not supplements, its ledger balance. */
    public void addBalance(String account, long cents, String currency, long date) {
        if (!selected(account)) return;
        if (!seen.add(key(account))) throw new IllegalArgumentException("Duplicate account value: " + account);
        Long value = convert(cents, currency, date);
        if (value == null) { balanceIssues.add(account + " (" + currency + ")"); return; }
        balanceRows.put(account, value);
        if (value >= 0) assets = Math.addExact(assets, value);
        else liabilities = Math.addExact(liabilities, Math.negateExact(value));
    }

    /** Mark a selected account whose value could not be established (e.g. unavailable security price). */
    public void missingBalance(String account) {
        if (selected(account)) balanceIssues.add(account);
    }

    /** A category amount signed as cash inflow/outflow; refunds retain the original category type. */
    public void addFlow(String account, long signedCents, Boolean incomeCategory,
                        boolean transfer, String currency, long date) {
        addFlow(account, "", "", signedCents, incomeCategory, transfer, currency, date);
    }

    public void addFlow(String account, String category, String description, long signedCents,
                        Boolean incomeCategory, boolean transfer, String currency, long date) {
        if (!selected(account) || transfer || signedCents == 0) return;
        if (incomeCategory == null) { flowIssues.add(account + ": unclassified"); return; }
        Long value = convert(signedCents, currency, date);
        if (value == null) { flowIssues.add(account + " (" + currency + ")"); return; }
        flowRows.add(new FlowRow(account, category, description, date,
                incomeCategory ? value : Math.negateExact(value), incomeCategory));
        if (incomeCategory) income = Math.addExact(income, value);
        else expenses = Math.subtractExact(expenses, value);
    }

    /** Selected transaction has a category flow that cannot be established from imported data. */
    public void missingFlow(String account) {
        if (selected(account)) flowIssues.add(account + ": incomplete mixed transaction");
    }

    public long assets() { return assets; }
    public long liabilities() { return liabilities; }
    public long netWorth() { return Math.subtractExact(assets, liabilities); }
    public long income() { return income; }
    public long expenses() { return expenses; }
    public long surplus() { return Math.subtractExact(income, expenses); }
    public boolean balancesComplete() { return balanceIssues.isEmpty(); }
    public boolean flowsComplete() { return flowIssues.isEmpty(); }
    public Set<String> balanceIssues() { return Collections.unmodifiableSet(new LinkedHashSet<>(balanceIssues)); }
    public Set<String> flowIssues() { return Collections.unmodifiableSet(new LinkedHashSet<>(flowIssues)); }
}
