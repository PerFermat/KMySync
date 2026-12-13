package de.spahr.ausgaben.reporting;

import java.util.*;

/** Annualized money-weighted return, on calendar days, with a 365-day year. */
public final class Xirr {
    private Xirr() {}

    public enum Status { UNIQUE, REVIEW, MULTIPLE_ROOTS, INSUFFICIENT_DATA, NO_ROOT_IN_RANGE }

    public static final class Flow {
        public final long day, cents;
        public Flow(long day, long cents) { this.day = day; this.cents = cents; }
    }

    public static final class Result {
        public final Status status;
        /** A single detected candidate, not a guaranteed unique return when status is REVIEW. */
        public final Double rate;
        public final List<Double> candidates;
        private Result(Status status, List<Double> candidates) {
            this.status = status;
            this.candidates = Collections.unmodifiableList(new ArrayList<>(candidates));
            this.rate = candidates.size() == 1 ? candidates.get(0) : null;
        }
    }

    // Gross annual growth factors between 1e-8 and 1e6. Do not extrapolate beyond this range.
    private static final double LOW = Math.log(1e-8), HIGH = Math.log(1e6);
    private static final double EPS = 1e-13;

    public static Result solve(Collection<Flow> input) {
        TreeMap<Long, Long> byDay = new TreeMap<>();
        for (Flow f : input) byDay.merge(f.day, f.cents, Math::addExact);
        byDay.values().removeIf(v -> v == 0L);
        if (byDay.size() < 2) return empty(Status.INSUFFICIENT_DATA);
        int changes = 0, previousSign = 0, i = 0;
        double[] amounts = new double[byDay.size()], years = new double[byDay.size()];
        long start = byDay.firstKey();
        for (Map.Entry<Long, Long> e : byDay.entrySet()) {
            int sign = Long.signum(e.getValue());
            if (previousSign != 0 && sign != previousSign) changes++;
            previousSign = sign;
            amounts[i] = e.getValue();
            years[i++] = Math.subtractExact(e.getKey(), start) / 365d;
        }
        if (changes == 0) return empty(Status.INSUFFICIENT_DATA);
        List<Double> roots = new ArrayList<>();
        if (changes == 1) {
            // One sign variation bounds the number of positive growth-factor roots to one.
            bracket(amounts, years, LOW, HIGH, roots);
            return roots.isEmpty() ? empty(Status.NO_ROOT_IN_RANGE) : result(Status.UNIQUE, roots);
        }
        // Non-conventional flows: search for sign-crossing roots, including exactly zero return.
        // A finite scan cannot certify uniqueness or rule out tangent roots; flag every single
        // detected candidate for review rather than presenting it as an unqualified return.
        final int steps = 1024;
        double left = LOW;
        for (int k = 1; k <= steps; k++) {
            double right = LOW + (HIGH - LOW) * k / steps;
            if (left < 0 && right > 0) {
                bracket(amounts, years, left, 0, roots);
                bracket(amounts, years, 0, right, roots);
            } else bracket(amounts, years, left, right, roots);
            left = right;
        }
        return result(roots.isEmpty() ? Status.NO_ROOT_IN_RANGE
                : roots.size() == 1 ? Status.REVIEW : Status.MULTIPLE_ROOTS, roots);
    }

    /** NPV divided by sum of absolute discounted flows, scaled to avoid overflow. */
    private static double residual(double[] amounts, double[] years, double logGrowth) {
        double shift = logGrowth < 0 ? -years[years.length - 1] * logGrowth : 0;
        double sum = 0, magnitude = 0, compensation = 0;
        for (int i = 0; i < amounts.length; i++) {
            double v = amounts[i] * Math.exp(-years[i] * logGrowth - shift);
            double y = v - compensation, next = sum + y;
            compensation = (next - sum) - y;
            sum = next;
            magnitude += Math.abs(v);
        }
        return sum / magnitude;
    }

    private static void bracket(double[] amounts, double[] years, double left, double right, List<Double> roots) {
        double a = residual(amounts, years, left), b = residual(amounts, years, right);
        if (Math.abs(a) <= EPS) addRoot(roots, left);
        if (Math.abs(b) <= EPS) addRoot(roots, right);
        if (Math.abs(a) <= EPS || Math.abs(b) <= EPS || Math.signum(a) == Math.signum(b)) return;
        for (int i = 0; i < 120; i++) {
            double mid = (left + right) / 2, v = residual(amounts, years, mid);
            if (Math.abs(v) <= EPS || right - left <= 1e-13) {
                if (Math.abs(v) <= 1e-9) addRoot(roots, mid);
                return;
            }
            if (Math.signum(v) == Math.signum(a)) { left = mid; a = v; }
            else right = mid;
        }
    }

    private static void addRoot(List<Double> roots, double logGrowth) {
        for (double root : roots) if (Math.abs(root - logGrowth) < 1e-7) return;
        roots.add(logGrowth);
    }

    private static Result result(Status status, List<Double> logs) {
        List<Double> rates = new ArrayList<>();
        for (double log : logs) rates.add(Math.expm1(log));
        return new Result(status, rates);
    }
    private static Result empty(Status status) { return new Result(status, Collections.emptyList()); }
}
