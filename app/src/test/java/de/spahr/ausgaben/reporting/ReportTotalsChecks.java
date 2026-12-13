package de.spahr.ausgaben.reporting;

import java.util.Arrays;
import java.util.Collections;

/** Shared checks executable with plain Java and from the Android JUnit suite. */
public final class ReportTotalsChecks {
    private static void equal(long expected, long actual) {
        if (expected != actual) throw new AssertionError(expected + " != " + actual);
    }
    private static void check(boolean condition) { if (!condition) throw new AssertionError(); }
    public static void main(String[] args) {
        ReportTotals t = new ReportTotals("USD", Arrays.asList(
                new ReportTotals.Rate("EUR", "USD", 10, 1.2),
                new ReportTotals.Rate("EUR", "USD", 30, 1.5),
                new ReportTotals.Rate("USD", "XYZ", 10, 2)), null);
        t.addBalance("cash", 10000, "USD", 20);
        t.addBalance("bank", 5000, "EUR", 20);
        t.addBalance("loan", -4000, "USD", 20);
        t.addBalance("depot", 9000, "USD", 20);
        t.addBalance("other", 2000, "XYZ", 20);
        equal(26000, t.assets()); equal(4000, t.liabilities()); equal(22000, t.netWorth());
        check(t.balancesComplete());
        t.addBalance("unknown", 700, "ABC", 20);
        t.addBalance("future", 700, "EUR", 5);
        t.addBalance("zero", 0, "ABC", 20);
        t.missingBalance("unpriced security");
        equal(22000, t.netWorth()); equal(3, t.balanceIssues().size()); check(!t.balancesComplete());
        t.addFlow("bank", 10000, true, false, "EUR", 20);
        t.addFlow("bank", -4000, false, false, "USD", 20);
        t.addFlow("bank", 1000, false, false, "USD", 20);
        t.addFlow("bank", -500, true, false, "USD", 20);
        t.addFlow("bank", 99999, true, true, "USD", 20);
        equal(11500, t.income()); equal(3000, t.expenses()); equal(8500, t.surplus());
        check(t.flowsComplete());
        t.addFlow("bank", 100, null, false, "USD", 20);
        t.addFlow("bank", 100, true, false, "ABC", 20);
        check(!t.flowsComplete()); equal(2, t.flowIssues().size());
        ReportTotals g = new ReportTotals("USD", Collections.emptyList(), Arrays.asList("Cash", "cash"));
        g.addBalance("cash", 100, "USD", 20);
        g.addBalance("excluded", 900, "USD", 20);
        g.addFlow("excluded", 900, true, false, "USD", 20);
        equal(100, g.netWorth()); equal(0, g.income());
        boolean duplicate = false;
        try { g.addBalance("CASH", 100, "USD", 20); } catch (IllegalArgumentException e) { duplicate = true; }
        check(duplicate);
        ReportTotals invalid = new ReportTotals("USD", Arrays.asList(
                new ReportTotals.Rate("BAD", "USD", 1, Double.POSITIVE_INFINITY),
                new ReportTotals.Rate("BAD", "USD", 1, -2)), null);
        invalid.addBalance("bad", 100, "BAD", 2);
        check(!invalid.balancesComplete()); equal(0, invalid.netWorth());
        System.out.println("All reporting total checks passed");
    }
}
