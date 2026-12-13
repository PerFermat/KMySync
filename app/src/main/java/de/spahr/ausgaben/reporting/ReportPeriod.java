package de.spahr.ausgaben.reporting;

import java.time.*;
import java.time.temporal.ChronoUnit;

/** Inclusive date ranges, fiscal-quarter anchored; full prior periods for closed periods. */
public final class ReportPeriod {
    public final long from,to,previousFrom,previousTo;
    private ReportPeriod(long from,long to,long previousFrom,long previousTo){
        this.from=from;this.to=to;this.previousFrom=previousFrom;this.previousTo=previousTo;
    }
    private static long millis(LocalDate d, ZoneId z){return d.atStartOfDay(z).toInstant().toEpochMilli();}
    public static ReportPeriod of(long now, ZoneId zone, int months, int offset, int yearStart){
        if((months!=1&&months!=3&&months!=12)||offset>0||yearStart<1||yearStart>12)
            throw new IllegalArgumentException("Invalid period");
        ZonedDateTime instant=Instant.ofEpochMilli(now).atZone(zone);
        LocalDate today=instant.toLocalDate();
        LocalDate current=today.withDayOfMonth(1);
        int elapsed=Math.floorMod(current.getMonthValue()-yearStart,12);
        LocalDate start=current.minusMonths(elapsed%months).plusMonths((long)offset*months);
        LocalDate next=start.plusMonths(months), prior=start.minusMonths(months);
        long from=millis(start,zone), end=millis(next,zone)-1, previousFrom=millis(prior,zone);
        long to=Math.min(end,now), previousTo=from-1;
        if(to<end){
            // Match elapsed calendar days and local time, not fixed 24h offsets across DST.
            long days=ChronoUnit.DAYS.between(start,today);
            LocalDate priorDay=prior.plusDays(days);
            if(priorDay.isBefore(start)){
                previousTo=Math.min(previousTo,priorDay.atTime(instant.toLocalTime()).atZone(zone).toInstant().toEpochMilli());
            }
        }
        return new ReportPeriod(from,to,previousFrom,previousTo);
    }
    /** Inclusive custom calendar dates; compare with the immediately preceding equal-day period. */
    public static ReportPeriod custom(long now, ZoneId zone, LocalDate start, LocalDate end){
        LocalDate today=Instant.ofEpochMilli(now).atZone(zone).toLocalDate();
        if(start==null||end==null||end.isBefore(start)||end.isAfter(today))
            throw new IllegalArgumentException("Invalid custom period");
        long days=ChronoUnit.DAYS.between(start,end)+1;
        long from=millis(start,zone);
        long to=Math.min(now,millis(end.plusDays(1),zone)-1);
        return new ReportPeriod(from,to,millis(start.minusDays(days),zone),from-1);
    }
}
