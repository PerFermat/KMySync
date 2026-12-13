package de.spahr.ausgaben.reporting;

import java.util.Arrays;
import static de.spahr.ausgaben.reporting.Xirr.Status.*;

public final class XirrChecks {
    private static Xirr.Flow f(long day, long cents) { return new Xirr.Flow(day, cents); }
    private static Xirr.Result solve(Xirr.Flow... flows) { return Xirr.solve(Arrays.asList(flows)); }
    private static void status(Xirr.Status expected, Xirr.Result actual) {
        if (expected != actual.status) throw new AssertionError(expected + " != " + actual.status);
    }
    private static void near(double expected, double actual) {
        if (Math.abs(expected - actual) > 1e-8) throw new AssertionError(expected + " != " + actual);
    }
    public static void main(String[] args) {
        Xirr.Result r = solve(f(0, -10000), f(365, 11000));
        status(UNIQUE, r); near(.10, r.rate);
        r = solve(f(365, 8100), f(0, -10000));
        status(UNIQUE, r); near(-.19, r.rate);
        r = solve(f(0, -10000), f(730, 12100));
        status(UNIQUE, r); near(.10, r.rate);
        r = solve(f(0, -6000), f(0, -4000), f(365, 1000), f(365, 10000));
        status(UNIQUE, r); near(.10, r.rate);
        r = solve(f(0, -10000), f(365, 10000));
        status(UNIQUE, r); near(0, r.rate);
        r = solve(f(0, -10000), f(365, 23000), f(730, -13200));
        status(MULTIPLE_ROOTS, r); near(.10, r.candidates.get(0)); near(.20, r.candidates.get(1));
        if (r.rate != null) throw new AssertionError("Ambiguous scalar return");
        r = solve(f(0, -10000), f(365, 1000), f(730, -1000), f(1095, 11000));
        status(REVIEW, r);
        status(INSUFFICIENT_DATA, solve(f(0, -10000), f(0, 12000)));
        status(INSUFFICIENT_DATA, solve(f(0, -10000), f(365, -20000)));
        status(NO_ROOT_IN_RANGE, solve(f(0, -10000), f(1, 100000)));
        System.out.println("All 10 XIRR scenarios passed");
    }
}
