package de.spahr.ausgaben.reporting;

import org.junit.Test;
import static org.junit.Assert.*;
import java.time.LocalDate;
import java.math.BigDecimal;

public class FixedDepositTest {
    private FixedDeposit fd(boolean settled,boolean reminder){
        return new FixedDeposit("id","Bank","Holder","123","Account","JPY",10000,LocalDate.of(2026,1,1),
                LocalDate.of(2027,1,1),new BigDecimal("7.5"),FixedDeposit.Method.QUARTERLY,10750L,250L,settled,reminder,7);
    }
    @Test public void maturityWindowsAndSettlement(){
        FixedDeposit f=fd(false,true);
        assertEquals(FixedDeposit.Status.ACTIVE,f.status(LocalDate.of(2026,12,24)));
        assertFalse(f.dueForReminder(LocalDate.of(2026,12,24)));
        assertTrue(f.dueForReminder(LocalDate.of(2026,12,25)));
        assertEquals(FixedDeposit.Status.DUE,f.status(LocalDate.of(2027,1,1)));
        assertEquals(FixedDeposit.Status.OVERDUE,f.status(LocalDate.of(2027,1,2)));
        assertFalse(fd(true,true).dueForReminder(LocalDate.of(2027,1,2)));
        assertFalse(fd(false,false).dueForReminder(LocalDate.of(2027,1,2)));
    }
    @Test public void exactDecimalAndDuplicateReference(){
        assertEquals(123456L,FixedDeposit.cents("1234.56"));
        assertEquals(123456L,FixedDeposit.cents("1234,56"));
        assertTrue(fd(false,true).sameReference(fd(true,false)));
    }
    @Test(expected=ArithmeticException.class) public void noSilentRounding(){FixedDeposit.cents("1.234");}
    @Test(expected=IllegalArgumentException.class) public void rejectReversedDates(){
        new FixedDeposit("id","B","H","R","","EUR",100,LocalDate.of(2026,2,1),LocalDate.of(2026,1,1),
                null,FixedDeposit.Method.UNSPECIFIED,null,null,false,true,7);
    }
}
