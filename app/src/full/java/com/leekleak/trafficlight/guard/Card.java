package com.leekleak.trafficlight.guard;

import android.content.*;
import android.telephony.*;

import java.time.*;
import static com.leekleak.trafficlight.guard.Policy.*;

public final class Card {
    final int id,slot;
    final SharedPreferences p;

    final String title;
    Card(Context c,SubscriptionInfo info){
        id=info.getSubscriptionId();slot=info.getSimSlotIndex()+1;
        title="卡 "+(info.getSimSlotIndex()+1)+"  ·  "+info.getCarrierName();
        p=c.getSharedPreferences("plan_"+id,0);
        if(p.contains("mode")||p.contains("number")){
            SharedPreferences.Editor ed=p.edit();
            for(String k:new String[]{"mode","cmd","number","pending","sms","hours","max","count","last","day"}) ed.remove(k);
            ed.apply();
        }
    }
    long get(String k){return p.getLong(k,0);}
    String str(String k){return p.getString(k,"");}
    long left(){return get("left");}
    long margin(){return p.getLong("margin",100*MB);}
    boolean configured(){return p.contains("cap");}
    String balance(){
        if(!configured())return "待配置";
        if(get("cap")==0)return "0 GB · 无可用流量";
        return format(left())+"   /   "+format(get("cap"));
    }
    void reset(long now){
        if(get("next")>0&&now>=get("next")){
            long n=next(LocalDate.parse(str("anchor")),(int)get("days"),LocalDate.now());
            p.edit().putLong("left",get("cap")).putLong("base",now).putLong("next",n)
              .remove("usage").apply();
        }
    }
    static String format(long bytes){
        long unit=bytes<GB?MB:GB;
        return java.math.BigDecimal.valueOf(bytes).divide(java.math.BigDecimal.valueOf(unit),3,
            java.math.RoundingMode.DOWN).stripTrailingZeros().toPlainString()+(unit==MB?" MB":" GB");
    }
    void calibrate(long value){
        synchronized(Card.class){
            long now=System.currentTimeMillis();
            reset(now);
            p.edit().putLong("left",value).putLong("base",now).putLong("manualTime",now)
                .remove("initialTime").remove("initial").remove("usage").apply();
        }
    }
}
