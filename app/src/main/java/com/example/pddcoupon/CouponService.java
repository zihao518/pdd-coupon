package com.example.pddcoupon;
import android.accessibilityservice.*;
import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.view.*;
import android.view.accessibility.*;
import android.widget.*;
import java.util.*;
import java.util.concurrent.*;

public class CouponService extends AccessibilityService {
    private ScheduledExecutorService exec;
    private volatile long lastAction = 0;
    private long clickSlot=0;private int clickCount=0;
    private volatile int btnX = -1, btnY = -1;
    private volatile long lastPullSlot = -1;
    private volatile boolean inPdd = false;
    private volatile String statusText = "等待进入拼多多";
    private TextView overlayTv;private LinearLayout overlayRoot;private LinearLayout overlayControls;
    private WindowManager wm;
    private boolean overlayShown = false;
    private boolean overlayDismissed = false;
    private Handler mainHandler = new Handler(Looper.getMainLooper());
    private long lastNotify = 0;
    private long lastVibrateSlot = -1;
    private long lastRemindSlot = -1;

    protected void onServiceConnected() {
        super.onServiceConnected();
        Prefs.log(this,"服务已开启");TimeSync.syncAsync();
        createChannel();
        exec = Executors.newSingleThreadScheduledExecutor();
        exec.scheduleAtFixedRate(this::tick, 0, 50, TimeUnit.MILLISECONDS);
    }

    private void createChannel(){
        NotificationManager nm=(NotificationManager)getSystemService(NOTIFICATION_SERVICE);
        nm.createNotificationChannel(new NotificationChannel("coupon","抢券状态",NotificationManager.IMPORTANCE_LOW));
    }
    private void notifyStatus(String text){
        if(!Prefs.notify(this))return;
        long now=System.currentTimeMillis();
        if(now-lastNotify<10000)return; lastNotify=now;
        Intent i=new Intent(this,MainActivity.class);
        PendingIntent pi=PendingIntent.getActivity(this,0,i,PendingIntent.FLAG_IMMUTABLE);
        Notification n=new Notification.Builder(this,"coupon")
            .setSmallIcon(android.R.drawable.ic_dialog_info)
            .setContentTitle("抢券助手运行中")
            .setContentText(text).setContentIntent(pi).setOngoing(true).build();
        ((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).notify(1,n);
    }
    private void remindSound(){
        try{
            android.media.Ringtone r=android.media.RingtoneManager.getRingtone(this,
                android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_NOTIFICATION));
            if(r!=null)r.play();
            mainHandler.postDelayed(()->{try{
                android.media.Ringtone r2=android.media.RingtoneManager.getRingtone(this,
                    android.media.RingtoneManager.getDefaultUri(android.media.RingtoneManager.TYPE_NOTIFICATION));
                if(r2!=null)r2.play();}catch(Exception ignored){}},1200);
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
    private void vibrate(long ms){
        if(!Prefs.vibrate(this))return;
        Vibrator v=(Vibrator)getSystemService(VIBRATOR_SERVICE);
        if(v!=null)v.vibrate(VibrationEffect.createOneShot(ms,VibrationEffect.DEFAULT_AMPLITUDE));
    }

    private void updateOverlay(){
        mainHandler.post(()->{
            if(!inPdd)overlayDismissed=false;
            boolean want=Prefs.get(this).getBoolean("enabled",true)&&Prefs.overlay(this)&&inPdd;
            if(want&&!overlayShown){
                wm=(WindowManager)getSystemService(WINDOW_SERVICE);
                overlayRoot=new LinearLayout(this);
                overlayRoot.setOrientation(LinearLayout.VERTICAL);
                GradientDrawable bg=new GradientDrawable();
                bg.setColor(0xE6E02E24);bg.setCornerRadius(40);
                overlayRoot.setBackground(bg);
                overlayRoot.setPadding(26,10,20,10);
                overlayTv=new TextView(this);
                overlayTv.setTextColor(Color.WHITE);
                overlayTv.setTextSize(Prefs.get(this).getInt("overlay_size",16));
                overlayTv.setGravity(Gravity.CENTER);
                overlayTv.setTypeface(android.graphics.Typeface.MONOSPACE);
                overlayTv.setText("00:00:00.00");
                overlayTv.setWidth((int)overlayTv.getPaint().measureText("00:00:00.00")+4);
                LinearLayout topRow=new LinearLayout(this);
                topRow.setOrientation(LinearLayout.HORIZONTAL);
                topRow.setGravity(Gravity.CENTER_VERTICAL);
                topRow.addView(overlayTv);
                TextView closeTv=new TextView(this);
                closeTv.setText("✕");
                closeTv.setTextColor(Color.WHITE);
                closeTv.setTextSize(Prefs.get(this).getInt("overlay_size",16));
                closeTv.setPadding(6,0,0,0);
                closeTv.setOnClickListener(v->{
                    // 点X = 关闭抢券开关, 需回App设置里手动开启
                    Prefs.get(this).edit().putBoolean("enabled",false).apply();
                    Prefs.log(this,"已点悬浮窗X关闭抢券开关");
                    try{wm.removeView(overlayRoot);}catch(Exception ignored){}
                    overlayShown=false;
                });
                topRow.addView(closeTv);
                overlayRoot.addView(topRow);
                overlayControls=new LinearLayout(this);
                overlayControls.setOrientation(LinearLayout.HORIZONTAL);
                overlayControls.setGravity(Gravity.CENTER);
                overlayControls.setVisibility(View.GONE);
                Button minus=new Button(this);minus.setText("－ 缩小");minus.setTextSize(13);
                Button plus=new Button(this);plus.setText("＋ 放大");plus.setTextSize(13);
                minus.setOnClickListener(v->{
                    int sz=Math.max(10,Prefs.get(this).getInt("overlay_size",16)-2);
                    Prefs.get(this).edit().putInt("overlay_size",sz).apply();overlayTv.setTextSize(sz);overlayTv.setWidth((int)overlayTv.getPaint().measureText("00:00:00.00")+4);});
                plus.setOnClickListener(v->{
                    int sz=Math.min(32,Prefs.get(this).getInt("overlay_size",16)+2);
                    Prefs.get(this).edit().putInt("overlay_size",sz).apply();overlayTv.setTextSize(sz);overlayTv.setWidth((int)overlayTv.getPaint().measureText("00:00:00.00")+4);});
                overlayControls.addView(minus);overlayControls.addView(plus);
                overlayRoot.addView(overlayControls);
                WindowManager.LayoutParams lp=new WindowManager.LayoutParams(
                    WindowManager.LayoutParams.WRAP_CONTENT,WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                    PixelFormat.TRANSLUCENT);
                lp.gravity=Gravity.TOP|Gravity.START;
                lp.x=Prefs.get(this).getInt("overlay_x",200);lp.y=Prefs.get(this).getInt("overlay_y",90);
                final WindowManager.LayoutParams flp=lp;
                overlayTv.setOnTouchListener(new View.OnTouchListener(){
                    float dx,dy;int ox,oy;boolean moved;
                    public boolean onTouch(View v,MotionEvent e){
                        if(e.getAction()==MotionEvent.ACTION_DOWN){dx=e.getRawX();dy=e.getRawY();ox=flp.x;oy=flp.y;moved=false;return true;}
                        if(e.getAction()==MotionEvent.ACTION_MOVE){
                            if(Math.abs(e.getRawX()-dx)>12||Math.abs(e.getRawY()-dy)>12)moved=true;
                            if(moved){flp.x=ox+(int)(e.getRawX()-dx);flp.y=oy+(int)(e.getRawY()-dy);
                                try{wm.updateViewLayout(overlayRoot,flp);}catch(Exception ignored){}}
                            return true;}
                        if(e.getAction()==MotionEvent.ACTION_UP){
                            if(moved)Prefs.get(CouponService.this).edit().putInt("overlay_x",flp.x).putInt("overlay_y",flp.y).apply();
                            else overlayControls.setVisibility(
                                overlayControls.getVisibility()==View.VISIBLE?View.GONE:View.VISIBLE);
                            return true;}
                        return false;
                    }});
                try{wm.addView(overlayRoot,lp);overlayShown=true;}catch(Exception ignored){}
            }else if(!want&&overlayShown){
                try{wm.removeView(overlayRoot);}catch(Exception ignored){}
                overlayShown=false;
            }
            if(overlayShown&&overlayTv!=null){
                java.text.SimpleDateFormat f=new java.text.SimpleDateFormat("HH:mm:ss.SS",Locale.CHINA);
                overlayTv.setText(f.format(new java.util.Date(TimeSync.now())));
            }
        });
    }

    private void tick() {
        try {
            AccessibilityNodeInfo root=getRootInActiveWindow();
            inPdd=root!=null&&"com.xunmeng.pinduoduo".equals(String.valueOf(root.getPackageName()));
            Calendar c=Calendar.getInstance();c.setTimeInMillis(TimeSync.now());
            int hour=c.get(Calendar.HOUR_OF_DAY), min=c.get(Calendar.MINUTE), sec=c.get(Calendar.SECOND);
            long remain=(Slots.nextSlotMillis(c)-TimeSync.now())/1000;
            boolean grabbing=Slots.isSlot(hour,min)&&sec<=12;
            if(!Prefs.enabled(this))statusText="已暂停（设置里开启自动抢券）";
            else if(!inPdd)statusText="等待进入拼多多抢券页";
            else if(grabbing)statusText="抢券中…";
            else if(remain>=3600)statusText=String.format(Locale.CHINA,"下一场 %d小时%02d分",remain/3600,(remain%3600)/60);
            else statusText=String.format(Locale.CHINA,"下一场 %02d:%02d · 已就绪",remain/60,remain%60);
            updateOverlay();
            notifyStatus(statusText);
            long ns=Slots.nextSlotMillis(c);
            if(Prefs.enabled(this)&&Prefs.get(this).getBoolean("remind1min",true)&&ns-TimeSync.now()<=60000&&ns-TimeSync.now()>50000&&lastRemindSlot!=ns){
                lastRemindSlot=ns;remindSound();vibrate(400);
                Prefs.log(this,"开抢前1分钟提醒");
            }

            if(!Prefs.enabled(this)||!inPdd)return;

            int w=getResources().getDisplayMetrics().widthPixels;
            int h=getResources().getDisplayMetrics().heightPixels;
            long nextSlot=Slots.nextSlotMillis(c);
            long advance=Prefs.get(this).getInt("advance_ms",500);
            if(nextSlot-TimeSync.now()<=10000&&lastVibrateSlot!=nextSlot){lastVibrateSlot=nextSlot;vibrate(200);TimeSync.syncAsync();}
            if(nextSlot-TimeSync.now()<=20000&&nextSlot-TimeSync.now()>advance){recordButton(w,h);return;}
            long now=TimeSync.now();
            // 提前刷新: 到点前 advance 毫秒下拉
            if(nextSlot-now<=advance&&nextSlot-now>0&&lastPullSlot!=nextSlot){
                lastPullSlot=nextSlot;pullDown(w,h);
                Prefs.log(this,"提前"+advance+"ms下拉刷新");vibrate(120);return;
            }
            if(!grabbing)return;
            long slotStart=now-(sec*1000L+c.get(Calendar.MILLISECOND));
            // 新逻辑: 下拉刷新后等按钮文字出现再连点, 200ms间隔, 2秒窗口, 抢到或超时停
            // 状态持久化: 服务重启/无障碍重连/校时跳变都不能重置本场进度
            android.content.SharedPreferences sp=Prefs.get(this);
            if(sp.getLong("click_slot",0)!=slotStart){
                sp.edit().putLong("click_slot",slotStart).putInt("click_count",0)
                  .putLong("click_deadline",0).putBoolean("click_done",false).putBoolean("second_pull",false).apply();
            }
            if(sp.getBoolean("click_done",false))return;
            if(now-slotStart>3000||sp.getInt("click_count",0)>=10){
                sp.edit().putBoolean("click_done",true).apply();
                Prefs.log(this,"本场结束（硬上限/3秒截止），共点击"+sp.getInt("click_count",0)+"次");return;
            }
            if(hasSuccessButton(h)){
                sp.edit().putBoolean("click_done",true).apply();
                Prefs.log(this,"已抢到（按钮已变化），停止点击");vibrate(300);return;
            }
            long deadline=sp.getLong("click_deadline",0);
            int count=sp.getInt("click_count",0);
            if(deadline==0){
                if(findGrabButton(h)!=null){
                    deadline=now+2000;
                    sp.edit().putLong("click_deadline",deadline).apply();
                    Prefs.log(this,"按钮已出现，开始连点（200ms间隔，2秒窗口）");
                }else if(now-slotStart>=250&&!sp.getBoolean("second_pull",false)){
                    sp.edit().putBoolean("second_pull",true).apply();
                    pullDown(w,h);Prefs.log(this,"按钮未出现，补拉刷新一次");return;
                }else if(now-slotStart>=1000){
                    // 按钮1秒未出现: 记录坐标兜底点2下后停
                    if(count>=2){sp.edit().putBoolean("click_done",true).apply();return;}
                    if(now-lastAction<200)return;
                    lastAction=now;count++;
                    sp.edit().putInt("click_count",count).apply();
                    int x=btnX>0?btnX:(int)(w*0.80f);
                    int y=btnY>0?btnY:(int)(h*0.235f);
                    tap(x,y);Prefs.log(this,"按钮未识别，坐标兜底点击（第"+count+"/2次）");
                    if(count>=2)sp.edit().putBoolean("click_done",true).apply();
                    return;
                }else return; // 等刷新完成、按钮出现
            }
            if(now>deadline){
                sp.edit().putBoolean("click_done",true).apply();
                Prefs.log(this,"2秒窗口结束，共点击"+count+"次，停止");return;
            }
            if(now-lastAction<200)return;
            int[] btn=findGrabButton(h);
            lastAction=now;count++;
            sp.edit().putInt("click_count",count).apply();
            if(btn!=null){tap(btn[0],btn[1]);Prefs.log(this,"连点抢券按钮（第"+count+"次）");}
            else{
                int x=btnX>0?btnX:(int)(w*0.80f);
                int y=btnY>0?btnY:(int)(h*0.235f);
                tap(x,y);Prefs.log(this,"连点记录位置（第"+count+"次）");
            }
        } catch(Exception ignored){}
    }

    private void recordButton(int w,int h){
        AccessibilityNodeInfo root=getRootInActiveWindow();if(root==null)return;
        int bestY=Integer.MAX_VALUE;
        for(AccessibilityNodeInfo n:root.findAccessibilityNodeInfosByText("待开始")){
            if(n.getText()==null||!"待开始".equals(n.getText().toString().trim()))continue;
            Rect r=new Rect();n.getBoundsInScreen(r);
            if(r.centerY()<h*0.35f&&r.centerX()>w*0.5f&&r.centerY()<bestY){
                bestY=r.centerY();btnX=r.centerX();btnY=r.centerY();
                statusText="已记录按钮位置，等待开抢";
            }
        }
    }
    private int[] findGrabButton(int h){
        AccessibilityNodeInfo root=getRootInActiveWindow();if(root==null)return null;
        for(String kw:new String[]{"立即抢","马上抢","立即领取","去抢券","开抢"}){
            for(AccessibilityNodeInfo n:root.findAccessibilityNodeInfosByText(kw)){
                if(n.getText()==null||!kw.equals(n.getText().toString().trim()))continue;
                Rect r=new Rect();n.getBoundsInScreen(r);
                if(r.centerY()>h*0.40f)continue;
                return new int[]{r.centerX(),r.centerY()};
            }
        }
        return null;
    }
    private boolean hasSuccessButton(int h){
        AccessibilityNodeInfo root=getRootInActiveWindow();if(root==null)return false;
        for(String kw:new String[]{"已领取","去使用","已抢到"}){
            for(AccessibilityNodeInfo n:root.findAccessibilityNodeInfosByText(kw)){
                if(n.getText()==null||!kw.equals(n.getText().toString().trim()))continue;
                Rect r=new Rect();n.getBoundsInScreen(r);
                if(r.centerY()<=h*0.40f)return true;
            }
        }
        return false;
    }
    private boolean clickExactButton(int w,int h){
        AccessibilityNodeInfo root=getRootInActiveWindow();if(root==null)return false;
        for(String kw:new String[]{"立即抢","马上抢","立即领取","去抢券","开抢"}){
            for(AccessibilityNodeInfo n:root.findAccessibilityNodeInfosByText(kw)){
                if(n.getText()==null||!kw.equals(n.getText().toString().trim()))continue;
                Rect r=new Rect();n.getBoundsInScreen(r);
                if(r.centerY()>h*0.40f)continue;
                tap(r.centerX(),r.centerY());return true;
            }
        }
        return false;
    }
    private void tap(int x,int y){
        int jx=x+(int)(Math.random()*16-8),jy=y+(int)(Math.random()*10-5);
        Path p=new Path();p.moveTo(jx,jy);
        dispatchGesture(new GestureDescription.Builder()
            .addStroke(new GestureDescription.StrokeDescription(p,0,80)).build(),null,null);
    }
    private void pullDown(int w,int h){
        Path p=new Path();p.moveTo(w/2f,h*0.20f);p.lineTo(w/2f,h*0.55f);
        dispatchGesture(new GestureDescription.Builder()
            .addStroke(new GestureDescription.StrokeDescription(p,0,350)).build(),null,null);
    }
    public void onAccessibilityEvent(AccessibilityEvent e){}
    public void onInterrupt(){}
    public void onDestroy(){
        if(exec!=null)exec.shutdownNow();
        mainHandler.post(()->{if(overlayShown)try{wm.removeView(overlayRoot);}catch(Exception ignored){}});
        ((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).cancel(1);
        super.onDestroy();
    }
}
