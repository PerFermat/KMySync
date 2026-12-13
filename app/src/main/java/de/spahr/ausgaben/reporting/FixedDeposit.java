package de.spahr.ausgaben.reporting;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.Locale;
import java.util.Objects;

/** Metadata only: independent of accounting entries and sync. Dates are calendar days. */
public final class FixedDeposit {
    public enum Method { UNSPECIFIED, SIMPLE, MONTHLY, QUARTERLY, ANNUAL, PAYOUT, OTHER }
    public enum Status { ACTIVE, UPCOMING, DUE, OVERDUE, SETTLED }
    public final String id,bank,holder,reference,account,currency,accountKey,accountSource;
    public final long principal;
    public final Long maturityAmount,taxWithheld;
    public final LocalDate start,maturity;
    public final BigDecimal rate;
    public final Method method;
    public final boolean settled,reminder;
    public final int leadDays;

    public FixedDeposit(String id,String bank,String holder,String reference,String account,String currency,
                        long principal,LocalDate start,LocalDate maturity,BigDecimal rate,Method method,
                        Long maturityAmount,Long taxWithheld,boolean settled,boolean reminder,int leadDays){
        this(id,bank,holder,reference,account,currency,principal,start,maturity,rate,method,maturityAmount,taxWithheld,settled,reminder,leadDays,"","");
    }
    public FixedDeposit(String id,String bank,String holder,String reference,String account,String currency,
                        long principal,LocalDate start,LocalDate maturity,BigDecimal rate,Method method,
                        Long maturityAmount,Long taxWithheld,boolean settled,boolean reminder,int leadDays,
                        String accountKey,String accountSource){
        this.id=required(id);this.bank=required(bank);this.holder=required(holder);this.reference=required(reference);
        this.account=account==null?"":account.trim();this.currency=required(currency);
        this.accountKey=accountKey==null?"":accountKey.trim();this.accountSource=accountSource==null?"":accountSource.trim();
        this.principal=principal;this.start=Objects.requireNonNull(start);this.maturity=Objects.requireNonNull(maturity);
        this.rate=rate;this.method=Objects.requireNonNull(method);this.maturityAmount=maturityAmount;
        this.taxWithheld=taxWithheld;this.settled=settled;this.reminder=reminder;this.leadDays=leadDays;
        if(principal<=0||!maturity.isAfter(start)||leadDays<0||leadDays>365||
                (rate!=null&&(rate.signum()<0||rate.compareTo(BigDecimal.valueOf(1000))>0))||
                (maturityAmount!=null&&maturityAmount<0)||(taxWithheld!=null&&taxWithheld<0))
            throw new IllegalArgumentException("Invalid deposit");
    }
    private static String required(String s){
        if(s==null||s.trim().isEmpty())throw new IllegalArgumentException("Missing field");
        return s.trim();
    }
    private static String key(String s){return s.trim().toLowerCase(Locale.ROOT);}
    public boolean sameReference(FixedDeposit other){
        return key(bank).equals(key(other.bank))&&key(holder).equals(key(other.holder))&&key(reference).equals(key(other.reference));
    }
    public Status status(LocalDate today){
        if(settled)return Status.SETTLED;
        if(today.isAfter(maturity))return Status.OVERDUE;
        if(today.equals(maturity))return Status.DUE;
        return !today.isBefore(maturity.minusDays(leadDays))?Status.UPCOMING:Status.ACTIVE;
    }
    public boolean dueForReminder(LocalDate today){
        Status s=status(today);return reminder&&(s==Status.UPCOMING||s==Status.DUE||s==Status.OVERDUE);
    }
    /** User input uses ungrouped decimal numbers. No silent rounding. */
    public static BigDecimal decimal(String value){
        return new BigDecimal(value.trim().replace(',','.'));
    }
    public static long cents(String value){return decimal(value).movePointRight(2).longValueExact();}
}
