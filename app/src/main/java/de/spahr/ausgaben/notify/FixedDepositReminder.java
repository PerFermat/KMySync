package de.spahr.ausgaben.notify;

import android.app.AlarmManager;
import android.app.PendingIntent;
import android.content.Context;
import android.content.Intent;
import java.time.LocalDate;
import java.time.LocalTime;
import java.time.ZoneId;
import de.spahr.ausgaben.settings.FixedDepositStore;
import de.spahr.ausgaben.settings.ProfileManager;

/** Independent inexact daily check. No network access, exact-alarm permission or ledger writes. */
public final class FixedDepositReminder {
    static final String ACTION="de.spahr.ausgaben.CHECK_FIXED_DEPOSITS";
    private FixedDepositReminder(){}
    public static void apply(Context context){
        Context app=context.getApplicationContext();
        AlarmManager alarm=(AlarmManager)app.getSystemService(Context.ALARM_SERVICE);
        if(alarm==null)return;
        boolean enabled=false;
        for(ProfileManager.Profile p:new ProfileManager(app).getProfiles()){
            try{
                if(new FixedDepositStore(app,p.id).read().stream().anyMatch(f->f.reminder&&!f.settled)){
                    enabled=true;break;
                }
            }catch(RuntimeException ignored){}
        }
        PendingIntent pending=PendingIntent.getBroadcast(app,8121,new Intent(app,FixedDepositReminderReceiver.class).setAction(ACTION),
                PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
        if(!enabled){alarm.cancel(pending);return;}
        long next=LocalDate.now().atTime(LocalTime.of(8,0)).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        if(next<=System.currentTimeMillis())next=LocalDate.now().plusDays(1).atTime(8,0).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
        alarm.setInexactRepeating(AlarmManager.RTC,next,AlarmManager.INTERVAL_DAY,pending);
    }
}
