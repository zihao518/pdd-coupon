package com.example.pddcoupon;
import android.accessibilityservice.*;
import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.GradientDrawable;
import android.os.*;
import android.view.*;
import android.view.accessibility.*;
import android.widget.TextView;
import java.util.*;
import java.util.concurrent.*;

public class CouponService extends AccessibilityService {
    private ScheduledExecutorService exec;
    private volatile long lastAction = 0;
    private volatile int btnX = -1, btnY = -1;
    private volatile long lastPullSlot = -1;
    private volatile boolean inPdd = false;
    private volatile String statusText = "等待进入拼多多";
    private TextView overlayTv;
    private WindowManager wm;
    private boolean overlayShown = false;
    private Handler mainHandler = new Handler(Looper.getMainLooper());
    private long lastNotify = 0;
    private long lastVibrateSlot = -1;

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
    private void vibrate(long ms){
        if(!Prefs.vibrate(this))return;
        Vibrator v=(Vibrator)getSystemService(VIBRATOR_SERVICE);
        if(v!=null)v.vibrate(VibrationEffect.createOneShot(ms,VibrationEffect.DEFAULT_AMPLITUDE));
    }

    private void updateOverlay(){
        mainHandler.post(()->{
            boolean want=Prefs.overlay(this)&&Prefs.enabled(this)&&inPdd;
            if(want&&!overlayShown){
                wm=(WindowManager)getSystemService(WINDOW_SERVICE);
                overlayTv=new TextView(this);
                overlayTv.setTextColor(Color.WHITE);overlayTv.setTextSize(Prefs.get(this).getInt("overlay_size",14));overlayTv.setGravity(android.view.Gravity.CENTER);
                overlayTv.setPadding(36,14,36,14);
                GradientDrawable bg=new GradientDrawable();
                bg.setColor(0xE6E02E24);bg.setCornerRadius(60);
                overlayTv.setBackground(bg);
                WindowManager.LayoutParams lp=new WindowManager.LayoutParams(
                    WindowManager.LayoutParams.WRAP_CONTENT,WindowManager.LayoutParams.WRAP_CONTENT,
                    WindowManager.LayoutParams.TYPE_ACCESSIBILITY_OVERLAY,
                    WindowManager.LayoutParams.FLAG_NOT_FOCUSABLE,
                    PixelFormat.TRANSLUCENT);
                lp.gravity=Gravity.TOP|Gravity.START;
                lp.x=Prefs.get(this).getInt("overlay_x",200);lp.y=Prefs.get(this).getInt("overlay_y",90);
                final WindowManager.LayoutParams flp=lp;
                overlayTv.setOnTouchListener(new View.OnTouchListener(){
                    float dx,dy;int ox,oy;
                    public boolean onTouch(View v,MotionEvent e){
                        if(e.getAction()==MotionEvent.ACTION_DOWN){dx=e.getRawX();dy=e.getRawY();ox=flp.x;oy=flp.y;return true;}
                        if(e.getAction()==MotionEvent.ACTION_MOVE){flp.x=ox+(int)(e.getRawX()-dx);flp.y=oy+(int)(e.getRawY()-dy);
                            try{wm.updateViewLayout(overlayTv,flp);}catch(Exception ignored){}return true;}
                        if(e.getAction()==MotionEvent.ACTION_UP){
                            Prefs.get(CouponService.this).edit().putInt("overlay_x",flp.x).putInt("overlay_y",flp.y).apply();return true;}
                        return false;
                    }});
                try{wm.addView(overlayTv,lp);overlayShown=true;}catch(Exception ignored){}
            }else if(!want&&overlayShown){
                try{wm.removeView(overlayTv);}catch(Exception ignored){}
                overlayShown=false;
            }
            if(overlayShown&&overlayTv!=null){
                overlayTv.setTextSize(Prefs.get(this).getInt("overlay_size",14));
                java.text.SimpleDateFormat f=new java.text.SimpleDateFormat("HH:mm:ss.SSS",Locale.CHINA);
                overlayTv.setText("🎟 "+f.format(new java.util.Date(TimeSync.now()))+"\n"+statusText
                    +"\n"+TimeSync.source+" 偏差"+TimeSync.offsetMs+"ms");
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
            if(now-lastAction<650)return;
            lastAction=now;
            if(lastPullSlot!=nextSlot-60000L&&sec<=1&&advance==0){
                lastPullSlot=nextSlot-60000L;pullDown(w,h);
                Prefs.log(this,"到点下拉刷新");vibrate(120);return;
            }
            if(clickExactButton(w,h)){Prefs.log(this,"已点击抢券按钮");return;}
            int x=btnX>0?btnX:(int)(w*0.80f);
            int y=btnY>0?btnY:(int)(h*0.235f);
            tap(x,y);Prefs.log(this,"已点击记录位置 ("+x+","+y+")");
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
        mainHandler.post(()->{if(overlayShown)try{wm.removeView(overlayTv);}catch(Exception ignored){}});
        ((NotificationManager)getSystemService(NOTIFICATION_SERVICE)).cancel(1);
        super.onDestroy();
    }
}
