package com.leekleak.trafficlight.guard;

import java.time.*;
import java.time.temporal.ChronoUnit;


public final class Policy {
    public static final long MB=1_000_000L, GB=1000*MB;
    public enum Action { KEEP, SWITCH, STOP }
    public static boolean validPlan(long total,long left,long reserve){
        if(total==0)return left==0 && reserve==0;
        return total>0 && left>=0 && left<=total && reserve>=0 && reserve<total;
    }
    public static Action decide(long left,long margin,long spare,long reserve){
        if(left>margin)return Action.KEEP;
        return spare>reserve ? Action.SWITCH : Action.STOP;
    }
    public static long next(LocalDate anchor,int days, LocalDate today){
        LocalDate next;
        if(anchor.isAfter(today))next=anchor;
        else if(days>0)next=anchor.plusDays((ChronoUnit.DAYS.between(anchor,today)/days+1)*days);
        else {
            long n=ChronoUnit.MONTHS.between(YearMonth.from(anchor),YearMonth.from(today));
            next=anchor.plusMonths(n);
            if(!next.isAfter(today))next=anchor.plusMonths(n+1);
        }
        return next.atStartOfDay(ZoneId.systemDefault()).toInstant().toEpochMilli();
    }
    public static long remaining(String text,long unit,long cap){
        String input=text.trim().replace(',','.');
        if(!input.matches("[0-9]{1,9}(?:\\.[0-9]{1,9})?") || (unit!=MB&&unit!=GB))
            throw new IllegalArgumentException();
        long bytes=new java.math.BigDecimal(input).multiply(java.math.BigDecimal.valueOf(unit)).longValueExact();
        if(bytes>cap)throw new IllegalArgumentException();
        return bytes;
    }
}
