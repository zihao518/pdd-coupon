package com.example.pddcoupon;
import android.app.*;
import android.content.*;
import android.os.*;
import android.provider.Settings;
public class KeepAliveService extends Service {
    private Handler h=new Handler(Looper.getMainLooper());
    private Runnable check=new Runnable(){public void run(){
        String s=Settings.Secure.getString(getContentResolver(),Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        boolean on=s!=null&&s.contains(getPackageName());
        NotificationManager nm=(NotificationManager)getSystemService(NOTIFICATION_SERVICE);
        if(!on){
            Intent i=new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS);
            PendingIntent pi=PendingIntent.getActivity(KeepAliveService.this,2,i,PendingIntent.FLAG_IMMUTABLE);
            Notification n=new Notification.Builder(KeepAliveService.this,"keep")
                .setContentTitle("抢券助手无障碍已被系统关闭")
                .setContentText("点此重新开启，否则悬浮窗和自动抢券不工作")
                .setSmallIcon(android.R.drawable.ic_dialog_alert)
                .setContentIntent(pi).setAutoCancel(true).build();
            nm.notify(99,n);
        }else nm.cancel(99);
        h.postDelayed(this,5*60*1000);
    }};
    public int onStartCommand(Intent i,int f,int id){
        NotificationManager nm=(NotificationManager)getSystemService(NOTIFICATION_SERVICE);
        nm.createNotificationChannel(new NotificationChannel("keep","保活",NotificationManager.IMPORTANCE_LOW));
        Intent open=new Intent(this,MainActivity.class);
        PendingIntent pi=PendingIntent.getActivity(this,1,open,PendingIntent.FLAG_IMMUTABLE);
        Notification n=new Notification.Builder(this,"keep")
            .setContentTitle("抢券助手运行中").setContentText("保活服务已开启，防止系统关闭无障碍")
            .setSmallIcon(android.R.drawable.ic_lock_idle_alarm).setContentIntent(pi).build();
        startForeground(98,n);
        h.removeCallbacks(check);h.postDelayed(check,60*1000);
        return START_STICKY;
    }
    public IBinder onBind(Intent i){return null;}
}
