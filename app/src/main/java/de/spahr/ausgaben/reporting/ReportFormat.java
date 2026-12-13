package de.spahr.ausgaben.reporting;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.Objects;

/** Read-only presentation helpers; stored amounts retain the application's existing cent scale. */
public final class ReportFormat {
    public enum Unit {
        ACTUAL(1), LAKH(100_000), MILLION(1_000_000);
        private final BigDecimal divisor;
        Unit(long divisor) { this.divisor = BigDecimal.valueOf(divisor); }
    }

    public enum NumberStyle {
        INTERNATIONAL(',', '.', 3), EUROPEAN('.', ',', 3), INDIAN(',', '.', 2),
        PLAIN_DOT('\0', '.', 0), PLAIN_COMMA('\0', ',', 0);
        private final char grouping;
        private final char decimal;
        private final int secondaryGroup;
        NumberStyle(char grouping, char decimal, int secondaryGroup) {
            this.grouping = grouping;
            this.decimal = decimal;
            this.secondaryGroup = secondaryGroup;
        }
    }

    private final Unit unit;
    private final NumberStyle style;

    public ReportFormat(Unit unit, NumberStyle style) {
        this.unit = Objects.requireNonNull(unit);
        this.style = Objects.requireNonNull(style);
    }

    /** For a column whose header already identifies currency and unit. */
    public String amount(long cents) {
        BigDecimal value = BigDecimal.valueOf(cents, 2)
                .divide(unit.divisor, 2, RoundingMode.HALF_UP);
        return number(value);
    }

    /** Percent values without a percent symbol, for a column labelled Share (%). */
    public String share(long partCents, long totalCents) {
        if (totalCents <= 0) return "\u2014";
        BigDecimal percent = BigDecimal.valueOf(partCents).movePointRight(2)
                .divide(BigDecimal.valueOf(totalCents), 1, RoundingMode.HALF_UP);
        return number(percent);
    }

    /** Annualised rate is independent of monetary display units. */
    public String percentage(double rate) {
        if (!Double.isFinite(rate)) return "\u2014";
        return number(BigDecimal.valueOf(rate).movePointRight(2).setScale(2, RoundingMode.HALF_UP));
    }

    /** Labels are supplied by the caller from the configured currency and localized resources. */
    public String amountHeading(String amountLabel, String currencyLabel,
                                String lakhLabel, String millionLabel) {
        String currency = currencyLabel == null ? "" : currencyLabel.trim();
        String unitLabel = unit == Unit.LAKH ? lakhLabel : unit == Unit.MILLION ? millionLabel : "";
        String qualifier = (currency + " " + unitLabel).trim();
        return qualifier.isEmpty() ? amountLabel : amountLabel + " (" + qualifier + ")";
    }

    private String number(BigDecimal value) {
        String plain = value.abs().toPlainString();
        int dot = plain.indexOf('.');
        String integer = dot < 0 ? plain : plain.substring(0, dot);
        String fraction = dot < 0 ? "" : plain.substring(dot + 1);
        StringBuilder out = new StringBuilder();
        if (value.signum() < 0) out.append('-');
        for (int i = 0; i < integer.length(); i++) {
            int remaining = integer.length() - i;
            if (i > 0 && style.secondaryGroup > 0 && remaining >= 3
                    && (remaining - 3) % style.secondaryGroup == 0) out.append(style.grouping);
            out.append(integer.charAt(i));
        }
        if (!fraction.isEmpty()) out.append(style.decimal).append(fraction);
        return out.toString();
    }
}
