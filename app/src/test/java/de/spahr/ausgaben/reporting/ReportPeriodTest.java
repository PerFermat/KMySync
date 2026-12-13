package de.spahr.ausgaben.reporting;
import org.junit.Test;
import static org.junit.Assert.*;
import java.time.*;
public class ReportPeriodTest {
    private final ZoneId zone=ZoneId.of("Asia/Kolkata");
    private long start(int y,int m,int d){return LocalDate.of(y,m,d).atStartOfDay(zone).toInstant().toEpochMilli();}
    @Test public void fiscalYearAndQuarter(){
        long now=start(2026,12,10);
        ReportPeriod y=ReportPeriod.of(now,zone,12,0,4);
        assertEquals(start(2026,4,1),y.from);assertEquals(start(2025,4,1),y.previousFrom);
        ReportPeriod q=ReportPeriod.of(now,zone,3,0,2);
        assertEquals(start(2026,11,1),q.from);assertEquals(start(2026,8,1),q.previousFrom);
    }
    @Test public void fullPeriodsUseFullPreviousMonth(){
        ReportPeriod p=ReportPeriod.of(start(2026,3,15),zone,1,-1,1);
        assertEquals(start(2026,2,1),p.from);assertEquals(start(2026,3,1)-1,p.to);
        assertEquals(start(2026,1,1),p.previousFrom);assertEquals(start(2026,2,1)-1,p.previousTo);
    }
    @Test public void partialPeriodsUseElapsedDays(){
        ReportPeriod p=ReportPeriod.of(start(2026,3,15),zone,1,0,1);
        assertEquals(start(2026,2,15),p.previousTo);
    }
    @Test public void arbitraryCurrencyAndSymbol(){
        assertTrue(ReportCurrency.same("₹","INR"));assertTrue(ReportCurrency.same("€","EUR"));
        assertTrue(ReportCurrency.same("xof","XOF"));assertFalse(ReportCurrency.same("$","USD"));
    }
    @Test public void customInclusiveAndEqualPriorDays(){
        ReportPeriod p=ReportPeriod.custom(start(2026,12,13),zone,LocalDate.of(2026,4,1),LocalDate.of(2026,4,3));
        assertEquals(start(2026,4,1),p.from);assertEquals(start(2026,4,4)-1,p.to);
        assertEquals(start(2026,3,29),p.previousFrom);assertEquals(p.from-1,p.previousTo);
    }
    @Test public void customTodayAndHistoricalDates(){
        long now=start(2026,12,13)+3600000;
        ReportPeriod p=ReportPeriod.custom(now,zone,LocalDate.of(2026,12,13),LocalDate.of(2026,12,13));
        assertEquals(now,p.to);assertEquals(start(2026,12,12),p.previousFrom);
        p=ReportPeriod.custom(now,zone,LocalDate.of(1995,1,1),LocalDate.of(1995,1,1));
        assertEquals(start(1995,1,1),p.from);assertEquals(start(1995,1,2)-1,p.to);
    }
    @Test(expected=IllegalArgumentException.class) public void customRejectsReversedDates(){
        ReportPeriod.custom(start(2026,12,13),zone,LocalDate.of(2026,12,13),LocalDate.of(2026,12,12));
    }
    @Test(expected=IllegalArgumentException.class) public void customRejectsFutureDates(){
        ReportPeriod.custom(start(2026,12,13),zone,LocalDate.of(2026,12,13),LocalDate.of(2026,12,14));
    }
    @Test public void customUsesCalendarDaysAcrossDst(){
        ZoneId z=ZoneId.of("Europe/Berlin");
        LocalDate begin=LocalDate.of(2026,3,28),end=LocalDate.of(2026,3,30);
        long now=LocalDate.of(2026,4,5).atStartOfDay(z).toInstant().toEpochMilli();
        ReportPeriod p=ReportPeriod.custom(now,z,begin,end);
        assertEquals(end.plusDays(1).atStartOfDay(z).toInstant().toEpochMilli()-1,p.to);
        assertEquals(begin.minusDays(3).atStartOfDay(z).toInstant().toEpochMilli(),p.previousFrom);
    }
}
