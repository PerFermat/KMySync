package de.spahr.ausgaben.reporting;

import org.junit.Test;
import static org.junit.Assert.assertEquals;
import static de.spahr.ausgaben.reporting.ReportFormat.Unit.*;
import static de.spahr.ausgaben.reporting.ReportFormat.NumberStyle.*;

public class ReportFormatTest {
    @Test public void numberStylesAndLargeAmounts() {
        assertEquals("12,34,567.89", new ReportFormat(ACTUAL, INDIAN).amount(123456789));
        assertEquals("-1.234.567,89", new ReportFormat(ACTUAL, EUROPEAN).amount(-123456789));
        assertEquals("1,234,567.89", new ReportFormat(ACTUAL, INTERNATIONAL).amount(123456789));
        assertEquals("1234,56", new ReportFormat(ACTUAL, PLAIN_COMMA).amount(123456));
        assertEquals("1234.56", new ReportFormat(ACTUAL, PLAIN_DOT).amount(123456));
        assertEquals("-92,23,37,20,36,85,47,758.08", new ReportFormat(ACTUAL, INDIAN).amount(Long.MIN_VALUE));
    }

    @Test public void scalingAndRoundingArePresentationOnly() {
        long amount = 384000000;
        assertEquals("38.40", new ReportFormat(LAKH, INTERNATIONAL).amount(amount));
        assertEquals("3.84", new ReportFormat(MILLION, INTERNATIONAL).amount(amount));
        assertEquals("3,840,000.00", new ReportFormat(ACTUAL, INTERNATIONAL).amount(amount));
        assertEquals("0.00", new ReportFormat(MILLION, INTERNATIONAL).amount(-1));
    }

    @Test public void percentagesDoNotRepeatHeadingUnits() {
        ReportFormat f = new ReportFormat(ACTUAL, INDIAN);
        assertEquals("12.5", f.share(48000, 384000));
        assertEquals("100.0", f.share(384000, 384000));
        assertEquals("\u2014", f.share(0, 0));
        assertEquals("12,5", new ReportFormat(ACTUAL, EUROPEAN).share(48000, 384000));
    }

    @Test public void headingsAcceptAnyCurrencyLabel() {
        assertEquals("Amount (\u20b9 Lakh)", new ReportFormat(LAKH, INTERNATIONAL)
                .amountHeading("Amount", "\u20b9", "Lakh", "Million"));
        assertEquals("Amount (XOF)", new ReportFormat(ACTUAL, INTERNATIONAL)
                .amountHeading("Amount", "XOF", "Lakh", "Million"));
        assertEquals("Amount (XYZ Million)", new ReportFormat(MILLION, INTERNATIONAL)
                .amountHeading("Amount", "XYZ", "Lakh", "Million"));
    }
}
