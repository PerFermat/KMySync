package de.spahr.ausgaben.db;

import de.spahr.ausgaben.reporting.ReportTotals;
import de.spahr.ausgaben.reporting.AccountHierarchy;
import java.util.*;

/** A read-only, dated reporting snapshot. Keeps existing booking and security semantics separate. */
public final class FinancialInsightsData {
    public final String currency;
    public final ReportTotals current;
    public final long[] dates;
    public final Long[] netWorth;
    public final ReportTotals previous;
    public final Map<String, Integer> accountTypes;
    public final Map<String, Long> accountIds;
    public final AccountHierarchy hierarchy;
    public final Set<String> scopedAccounts;
    public final List<String> missingDescendants;

    private FinancialInsightsData(Input in, ReportTotals current, long[] dates, Long[] netWorth,
                                  ReportTotals previous) {
        String currency = in.base;
        this.previous = previous;
        Map<String, Integer> types = new LinkedHashMap<>();
        Map<String, Long> ids = new LinkedHashMap<>();
        for (Account a : in.accounts.values()) { types.put(a.name, a.kmyType); ids.put(a.name, a.id); }
        for (List<SecurityDao.TxPoint> list : in.txs.values()) {
            if (!list.isEmpty()) types.put(in.name(list.get(0).depot), 7);
        }
        this.accountTypes = Collections.unmodifiableMap(types);
        this.accountIds = Collections.unmodifiableMap(ids);
        this.hierarchy=in.hierarchy;
        Set<String> scoped=new LinkedHashSet<>();
        Set<String> missing=new LinkedHashSet<>();
        for(Account a:in.accounts.values())if(in.selected(a.name)){
            scoped.add(a.name);
            missing.addAll(hierarchy.missing(a.name,ids.keySet()));
        }
        this.scopedAccounts=Collections.unmodifiableSet(scoped);
        this.missingDescendants=Collections.unmodifiableList(new ArrayList<>(missing));
        this.currency = currency;
        this.current = current;
        this.dates = dates.clone();
        this.netWorth = netWorth.clone();
    }

    /** Rows captured together in a database transaction, then processed off the UI thread. */
    static final class Input {
        final String base;
        final AccountHierarchy hierarchy;
        final Map<String, Account> accounts = new LinkedHashMap<>();
        final Set<String> scope;
        final List<Booking> bookings;
        final List<AnalysisExtra> extras;
        final Map<Long, List<BookingSplit>> splits = new HashMap<>();
        final Map<String, Boolean> types = new HashMap<>();
        final Set<String> ambiguous = new HashSet<>();
        final List<ReportTotals.Rate> rates = new ArrayList<>();
        final List<FxRate> fx;
        final Map<String, Security> securities = new LinkedHashMap<>();
        final Map<String, List<SecurityDao.TxPoint>> txs = new LinkedHashMap<>();
        final Map<String, List<SecurityDao.PricePoint>> prices = new HashMap<>();
        final Set<String> depots = new HashSet<>();

        Input(String base, List<Account> accounts, List<String> scope, List<Booking> bookings,
              List<BookingSplit> splits, List<AnalysisExtra> extras, List<CategoryType> types,
              List<FxRate> fx, List<Security> securities, List<SecurityDao.TxPoint> txs,
              List<SecurityDao.PricePoint> prices) {
            this(base,accounts,scope,bookings,splits,extras,types,fx,securities,txs,prices,AccountHierarchy.empty());
        }

        Input(String base, List<Account> accounts, List<String> scope, List<Booking> bookings,
              List<BookingSplit> splits, List<AnalysisExtra> extras, List<CategoryType> types,
              List<FxRate> fx, List<Security> securities, List<SecurityDao.TxPoint> txs,
              List<SecurityDao.PricePoint> prices,AccountHierarchy hierarchy) {
            this.base = base;
            this.hierarchy=hierarchy;
            this.scope = scope == null ? null : new HashSet<>();
            if (scope != null) for (String name : scope) this.scope.add(key(name));
            for (Account a : accounts) {
                if (this.accounts.put(key(a.name), a) != null)
                    throw new IllegalArgumentException("Ambiguous account name");
                if (a.isDepot()) depots.add(key(a.name));
            }
            this.bookings = bookings;
            this.extras = extras;
            for (BookingSplit s : splits) this.splits.computeIfAbsent(s.bookingId, k -> new ArrayList<>()).add(s);
            for (CategoryType t : types) {
                String k = key(t.category);
                Boolean previous = this.types.put(k, t.isIncome);
                if (previous != null && previous != t.isIncome) ambiguous.add(k);
            }
            this.fx = fx;
            for (FxRate r : fx) rates.add(new ReportTotals.Rate(r.fromCur, r.toCur, r.date, r.rate));
            for (Security s : securities) {
                this.securities.put(securityKey(s.depot, s.kmyId), s);
                depots.add(key(s.depot));
            }
            for (SecurityDao.TxPoint t : txs) {
                this.txs.computeIfAbsent(securityKey(t.depot, t.kmyId), k -> new ArrayList<>()).add(t);
                depots.add(key(t.depot));
            }
            for (SecurityDao.PricePoint p : prices)
                this.prices.computeIfAbsent(securityKey(p.depot, p.kmyId), k -> new ArrayList<>()).add(p);
        }

        boolean selected(String account) { return scope == null || scope.contains(key(account)); }

        String currency(String account) {
            Account a = accounts.get(key(account));
            if (a == null) return "";
            return a.currency == null || a.currency.trim().isEmpty() ? base : a.currency;
        }

        String name(String account) {
            Account a = accounts.get(key(account));
            return a == null ? account : a.name;
        }

        Boolean categoryType(String category, Boolean explicit, boolean direction) {
            if (category == null || category.trim().isEmpty()) return null;
            if (explicit != null) return explicit;
            String k = key(category);
            // Same legacy fallback as CategorySideDao: explicit type, unambiguous category, direction.
            return !ambiguous.contains(k) && types.containsKey(k) ? types.get(k) : direction;
        }
    }

    private static String key(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }
    private static String securityKey(String depot, String id) { return key(depot) + "\n" + id; }

    static FinancialInsightsData compute(Input in, long now, long[] dates, long monthStart) {
        return compute(in, now, dates, monthStart, now, 1, 0);
    }

    static FinancialInsightsData compute(Input in, long now, long[] dates, long from, long to,
                                         long previousFrom, long previousTo) {
        ReportTotals current = balances(in, now);
        addFlows(in, current, from, to);
        ReportTotals previous = new ReportTotals(in.base, in.rates, in.scope);
        if (previousFrom <= previousTo) addFlows(in, previous, previousFrom, previousTo);
        long first = Long.MAX_VALUE;
        for (Booking b : in.bookings) if (in.selected(b.account)) first = Math.min(first, b.createdAt);
        for (List<SecurityDao.TxPoint> list : in.txs.values())
            for (SecurityDao.TxPoint t : list) if (in.selected(t.depot)) first = Math.min(first, t.date);
        Long[] trend = new Long[dates.length];
        for (int i = 0; i < dates.length; i++) {
            if (dates[i] < first || dates[i] > now) continue;
            ReportTotals at = dates[i] == now ? current : balances(in, dates[i]);
            if (at.balancesComplete()) trend[i] = at.netWorth();
        }
        return new FinancialInsightsData(in, current, dates, trend, previous);
    }

    private static void addFlows(Input in, ReportTotals current, long from, long to) {
        // Match actual imported transaction IDs, not simply the existence of the other account.
        // A selected peer without its reporting owner cannot establish complete category totals.
        Set<String> owners = new HashSet<>();
        for (Booking b : in.bookings) {
            if (!in.selected(b.account) || b.createdAt < from || b.createdAt > to || !b.exported) continue;
            if (b.kmyTxId.startsWith(Booking.MIXED_FLOW_OWNER_PREFIX))
                owners.add(b.kmyTxId.substring(Booking.MIXED_FLOW_OWNER_PREFIX.length()));
        }
        for (Booking b : in.bookings) {
            if (!in.selected(b.account) || b.createdAt < from || b.createdAt > to || !b.exported) continue;
            if (b.kmyTxId.startsWith(Booking.MIXED_FLOW_PEER_PREFIX)) {
                String sourceId = b.kmyTxId.substring(Booking.MIXED_FLOW_PEER_PREFIX.length());
                if (!owners.contains(sourceId)) current.missingFlow(b.account);
            }
        }
        for (Booking b : in.bookings) {
            if (!in.selected(b.account) || b.isTransfer || b.createdAt < from || b.createdAt > to) continue;
            List<BookingSplit> parts = in.splits.get(b.id);
            if (parts == null || parts.isEmpty()) {
                long signed = b.isIncome ? b.amountCents : Math.negateExact(b.amountCents);
                current.addFlow(b.account, b.category, b.payee, signed, in.categoryType(b.category, b.categoryIsIncome, b.isIncome),
                        false, in.currency(b.account), b.createdAt);
            } else {
                for (BookingSplit p : parts) {
                    long signed = b.isIncome ? p.amountCents : Math.negateExact(p.amountCents);
                    current.addFlow(b.account, p.category, b.payee, signed,
                            in.categoryType(p.category, p.categoryIsIncome, signed >= 0),
                            false, in.currency(b.account), b.createdAt);
                }
            }
        }
        for (AnalysisExtra extra : in.extras) {
            if (extra.createdAt < from || extra.createdAt > to) continue;
            current.addFlow(extra.account, extra.category, "", extra.isIncome ? extra.amountCents : Math.negateExact(extra.amountCents),
                    extra.isIncome, false, in.currency(extra.account), extra.createdAt);
        }
    }

    private static ReportTotals balances(Input in, long date) {
        ReportTotals totals = new ReportTotals(in.base, in.rates, in.scope);
        Map<String, Long> ledger = new LinkedHashMap<>();
        for (Booking b : in.bookings) {
            if (b.createdAt > date || !in.selected(b.account) || in.depots.contains(key(b.account))) continue;
            long signed = b.isIncome ? b.amountCents : Math.negateExact(b.amountCents);
            ledger.merge(key(b.account), signed, Math::addExact);
        }
        for (Map.Entry<String, Long> e : ledger.entrySet())
            totals.addBalance(in.name(e.getKey()), e.getValue(), in.currency(e.getKey()), date);

        Map<String, Long> values = new LinkedHashMap<>();
        for (Map.Entry<String, List<SecurityDao.TxPoint>> entry : in.txs.entrySet()) {
            String depot = entry.getValue().get(0).depot;
            if (!in.selected(depot)) continue;
            double shares = 0;
            for (SecurityDao.TxPoint t : entry.getValue()) if (t.date <= date) shares += t.shares;
            if (Math.abs(shares) <= 0.00000001) continue;
            Security s = in.securities.get(entry.getKey());
            if (s == null || !Double.isFinite(shares) || shares < 0) {
                totals.missingBalance(depot); continue;
            }
            long priceDate = 0;
            double price = 0;
            List<SecurityDao.PricePoint> history = in.prices.get(entry.getKey());
            if (history != null) for (SecurityDao.PricePoint p : history)
                if (p.date <= date && p.date >= priceDate && p.date > 0) { priceDate = p.date; price = p.price; }
            if (s.priceDate > 0 && s.priceDate <= date && s.priceDate >= priceDate) {
                price = s.price; priceDate = s.priceDate;
            }
            // The importer converts security prices into base currency when origPrice is present.
            // Otherwise foreign prices cannot safely be treated as base-currency values.
            boolean sameCurrency = de.spahr.ausgaben.reporting.ReportCurrency.same(s.currency,in.base);
            if (priceDate == 0 || !(price > 0) || !Double.isFinite(price)
                    || (!sameCurrency && !(s.origPrice > 0 && priceDate == s.priceDate && hasDatedRate(in, s.currency, priceDate)))) {
                totals.missingBalance(depot + " / " + s.name);
                // Scope may contain just the depot name, so also mark the selected depot itself.
                totals.missingBalance(depot);
                continue;
            }
            double cents = shares * price * 100;
            if (!Double.isFinite(cents) || cents >= Long.MAX_VALUE) {
                totals.missingBalance(depot); continue;
            }
            values.merge(key(depot), Math.round(cents), Math::addExact);
        }
        for (Map.Entry<String, Long> e : values.entrySet())
            totals.addBalance(in.name(e.getKey()), e.getValue(), in.base, date);
        return totals;
    }

    private static boolean hasDatedRate(Input in, String currency, long date) {
        for (FxRate r : in.fx) {
            if (r.date > date || !(r.rate > 0) || !Double.isFinite(r.rate)) continue;
            String from = key(r.fromCur), to = key(r.toCur), c = key(currency), b = key(in.base);
            if ((from.equals(c) && to.equals(b)) || (from.equals(b) && to.equals(c))) return true;
        }
        return false;
    }
}
