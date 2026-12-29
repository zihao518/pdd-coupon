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
        if(!on&&ShizukuHelper.reenableAccessibility(KeepAliveService.this)){
            Prefs.log(KeepAliveService.this,"无障碍被关, 已通过Shizuku自动恢复");
            on=true;
        }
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
        try{
            if(Prefs.enabled(KeepAliveService.this)&&Prefs.get(KeepAliveService.this).getBoolean("remind1min",true)){
                java.util.Calendar cal=java.util.Calendar.getInstance();
                cal.setTimeInMillis(TimeSync.now());
                long ns=Slots.nextSlotMillis(cal);
                long diff=ns-TimeSync.now();
                long last=Prefs.get(KeepAliveService.this).getLong("last_remind_slot",-1);
                if(diff<=65000&&diff>45000&&last!=ns){
                    Prefs.get(KeepAliveService.this).edit().putLong("last_remind_slot",ns).apply();
                    playAlarm();
                    Prefs.log(KeepAliveService.this,"开抢前1分钟提醒已触发");
                }
            }
        }catch(Exception ignored){}
        h.postDelayed(this,5000);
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
        h.removeCallbacks(check);h.post(check);
        return START_STICKY;
    }
    private void playAlarm(){
        new Thread(()->{
            android.media.ToneGenerator tg=null;
            try{
                tg=new android.media.ToneGenerator(android.media.AudioManager.STREAM_ALARM,100);
                for(int i=0;i<3;i++){
                    tg.startTone(android.media.ToneGenerator.TONE_PROP_BEEP,700);
                    Thread.sleep(1000);
                }
            }catch(Exception ignored){}
            finally{if(tg!=null)tg.release();}
        }).start();
        try{
            Vibrator v=(Vibrator)getSystemService(VIBRATOR_SERVICE);
            if(v!=null)v.vibrate(VibrationEffect.createWaveform(new long[]{0,400,200,400,200,400},-1));
        }catch(Exception ignored){}
        try{
            Intent open=new Intent(this,MainActivity.class);
            PendingIntent pi=PendingIntent.getActivity(this,3,open,PendingIntent.FLAG_IMMUTABLE);
            Notification n=new Notification.Builder(this,"keep")
                .setContentTitle("抢券提醒").setContentText("1分钟后开抢，请打开拼多多停在抢券页")
                .setSmallIcon(android.R.drawable.ic_lock_idle_alarm)
                .setContentIntent(pi).setAutoCancel(true).build();
            ((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).notify(97,n);
        }catch(Exception ignored){}
    }
    public IBinder onBind(Intent i){return null;}
}
