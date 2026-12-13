package de.spahr.ausgaben.reporting;
import org.junit.Test;
import static org.junit.Assert.*;
public class ReportCurrencyConsistencyTest {
    @Test public void importedBaseOverridesEntryDefault(){
        assertEquals("INR",ReportCurrency.reportingBase(true,"INR","€"));
        assertEquals("₹",ReportCurrency.label(ReportCurrency.reportingBase(true,"₹","USD")));
        assertEquals("USD",ReportCurrency.reportingBase(true,"USD","INR"));
    }
    @Test public void standaloneAndMissingBaseUseConfiguredCurrency(){
        assertEquals("EUR",ReportCurrency.reportingBase(false,"USD","€"));
        assertEquals("GBP",ReportCurrency.reportingBase(true,"","GBP"));
        assertEquals("CUSTOM",ReportCurrency.reportingBase(false,"USD","custom"));
        assertFalse(ReportCurrency.same("$","USD"));
    }
    @Test public void unitsIndependentOfCurrency(){
        ReportFormat f=new ReportFormat(ReportFormat.Unit.LAKH,ReportFormat.NumberStyle.INDIAN);
        assertEquals("Amount (₹ Lakh)",f.amountHeading("Amount",ReportCurrency.label("INR"),"Lakh","Million"));
        assertEquals("Amount (USD Lakh)",f.amountHeading("Amount",ReportCurrency.label("USD"),"Lakh","Million"));
        assertEquals("1.00",f.amount(10000000));
    }
}
