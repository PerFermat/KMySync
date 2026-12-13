package de.spahr.ausgaben.notify;

import android.app.*;
import android.content.*;
import androidx.core.app.NotificationCompat;
import androidx.core.app.NotificationManagerCompat;
import java.time.LocalDate;
import de.spahr.ausgaben.R;
import de.spahr.ausgaben.settings.FixedDepositStore;
import de.spahr.ausgaben.ui.FixedDepositActivity;

public final class FixedDepositReminderReceiver extends BroadcastReceiver {
    private static final String CHANNEL="fixed_deposit_due";
    @Override public void onReceive(Context context,Intent intent){
        Context app=context.getApplicationContext();
        if(intent==null)return;
        if(Intent.ACTION_BOOT_COMPLETED.equals(intent.getAction())){FixedDepositReminder.apply(app);return;}
        if(!FixedDepositReminder.ACTION.equals(intent.getAction()))return;
        PendingResult result=goAsync();
        new Thread(()->{
            try{
                int count=(int)new FixedDepositStore(app).read().stream()
                        .filter(f->f.dueForReminder(LocalDate.now())).count();
                if(count==0){NotificationManagerCompat.from(app).cancel(8121);return;}
                NotificationManager manager=(NotificationManager)app.getSystemService(Context.NOTIFICATION_SERVICE);
                if(manager==null)return;
                manager.createNotificationChannel(new NotificationChannel(CHANNEL,app.getString(R.string.fd_channel),NotificationManager.IMPORTANCE_DEFAULT));
                Intent open=new Intent(app,FixedDepositActivity.class).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
                PendingIntent pi=PendingIntent.getActivity(app,8121,open,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
                Notification n=new NotificationCompat.Builder(app,CHANNEL).setSmallIcon(R.drawable.ic_calendar)
                        .setContentTitle(app.getString(R.string.fd_title)).setContentText(app.getString(R.string.fd_notification,count))
                        .setVisibility(NotificationCompat.VISIBILITY_PRIVATE).setContentIntent(pi).setAutoCancel(true).build();
                NotificationManagerCompat.from(app).notify(8121,n);
            }catch(RuntimeException ignored){}finally{result.finish();}
        }).start();
    }
}
