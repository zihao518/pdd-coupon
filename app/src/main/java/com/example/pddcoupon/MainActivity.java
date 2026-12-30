package com.example.pddcoupon;
import android.app.*;
import android.content.*;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.view.*;
import android.widget.*;
import java.util.*;

public class MainActivity extends Activity {
    private Switch enabledSwitch;private Switch remindSwitch;private Switch vibrateSwitch;
    private TextView statusTv, countdownTv, logTv, logToggleTv;
    private boolean logExpanded=false;
    private Handler handler = new Handler(Looper.getMainLooper());
    private Runnable ticker;

    private int dp(int v){return (int)(v*getResources().getDisplayMetrics().density);}
    private GradientDrawable cardBg(int color,int radius){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;
    }
    private TextView text(String s,int size,int color,boolean bold){
        TextView t=new TextView(this);t.setText(s);t.setTextSize(size);t.setTextColor(color);
        if(bold)t.setTypeface(Typeface.DEFAULT_BOLD);return t;
    }
    private Button button(String s,int bg,int fg){
        Button b=new Button(this);b.setText(s);b.setTextSize(15);b.setTextColor(fg);
        b.setBackground(cardBg(bg,12));b.setAllCaps(false);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,dp(52));
        lp.topMargin=dp(10);b.setLayoutParams(lp);return b;
    }
    private LinearLayout card(){
        LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);
        l.setPadding(dp(18),dp(16),dp(18),dp(16));l.setBackground(cardBg(Color.WHITE,16));
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-1,-2);
        lp.topMargin=dp(14);l.setLayoutParams(lp);l.setElevation(dp(2));return l;
    }
    private View switchRow(String title,String sub,String key,boolean def){
        LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.HORIZONTAL);
        row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(0,dp(8),0,dp(8));
        LinearLayout col=new LinearLayout(this);col.setOrientation(LinearLayout.VERTICAL);
        col.addView(text(title,16,0xFF222222,false));
        if(sub!=null&&!sub.isEmpty())col.addView(text(sub,13,0xFF888888,false));
        row.addView(col,new LinearLayout.LayoutParams(0,-2,1));
        Switch sw=new Switch(this);sw.setChecked(Prefs.get(this).getBoolean(key,def));
        if("enabled".equals(key))enabledSwitch=sw;
        if("remind1min".equals(key))remindSwitch=sw;
        if("vibrate".equals(key))vibrateSwitch=sw;
        sw.setOnCheckedChangeListener((v,checked)->{
            Prefs.get(this).edit().putBoolean(key,checked).apply();
            if("enabled".equals(key)){
                // 联动: 抢券开关关 -> 取消1分钟提醒和10秒震动; 开 -> 一并开启
                Prefs.get(this).edit().putBoolean("remind1min",checked).putBoolean("vibrate",checked).apply();
                if(remindSwitch!=null&&remindSwitch.isChecked()!=checked)remindSwitch.setChecked(checked);
                if(vibrateSwitch!=null&&vibrateSwitch.isChecked()!=checked)vibrateSwitch.setChecked(checked);
            }
        });
        row.addView(sw);return row;
    }

    protected void onCreate(Bundle b){
        super.onCreate(b);
        if(Build.VERSION.SDK_INT>=33) requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},1);
        final ScrollView scroll=new ScrollView(this);scroll.setBackgroundColor(0xFFF5F5F7);
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20),dp(28),dp(20),dp(28));scroll.addView(root);

        root.addView(text("🎟 抢券助手",26,0xFFE02E24,true));
        TextView sub=text("8:00-19:30每半小时 · 20:00-20:45每15分钟 · 21:00/0:00各一场",14,0xFF666666,false);
        sub.setPadding(0,dp(6),0,0);root.addView(sub);

        LinearLayout statusCard=card();
        statusTv=text("",17,0xFF222222,true);statusCard.addView(statusTv);
        countdownTv=text("",30,0xFFE02E24,true);countdownTv.setPadding(0,dp(8),0,0);
        statusCard.addView(countdownTv);
        logTv=text("",13,0xFF888888,false);logTv.setPadding(0,dp(8),0,0);
        statusCard.addView(logTv);
        logToggleTv=text("展开日志 ▾",13,0xFFE02E24,true);
        logToggleTv.setPadding(0,dp(6),0,0);
        logToggleTv.setOnClickListener(v->{logExpanded=!logExpanded;refresh();});
        statusCard.addView(logToggleTv);
        root.addView(statusCard);

        LinearLayout settings=card();
        settings.addView(text("设置",17,0xFF222222,true));
        settings.addView(switchRow("抢券开关","开启自动刷新抢购","enabled",true));
        settings.addView(switchRow("悬浮状态条","在拼多多页面顶部显示倒计时和状态","overlay",true));
        settings.addView(switchRow("开抢前1分钟提醒","声音+震动+通知，提醒打开拼多多","remind1min",true));
        settings.addView(switchRow("震动提醒","开抢前10秒和点击时震动","vibrate",true));
        settings.addView(switchRow("通知提醒","后台常驻通知显示下一场时间","notify",true));
        TextView advTitle=text("刷新时机（拖动调整）",16,0xFF222222,false);
        advTitle.setPadding(0,dp(14),0,dp(4));settings.addView(advTitle);
        int curAdv=Prefs.get(this).getInt("advance_ms",10);
        if(curAdv<-100)curAdv=-100;if(curAdv>100)curAdv=100;
        TextView advVal=text(advLabel(curAdv),15,0xFFE02E24,true);
        settings.addView(advVal);
        TickSlider advBar=new TickSlider(this);
        advBar.setValue(curAdv);
        advBar.setLayoutParams(new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,dp(52)));
        advBar.listener=v->{
            advVal.setText(advLabel(v));
            Prefs.get(MainActivity.this).edit().putInt("advance_ms",v).apply();
        };
        settings.addView(advBar);
        LinearLayout advEnds=new LinearLayout(this);advEnds.setOrientation(LinearLayout.HORIZONTAL);
        TextView left=text("-100ms 延迟",12,0xFF888888,false);
        TextView mid=text("0 正点",12,0xFF888888,false);
        TextView right=text("+100ms 提前",12,0xFF888888,false);
        left.setLayoutParams(new LinearLayout.LayoutParams(0,LinearLayout.LayoutParams.WRAP_CONTENT,1));
        mid.setLayoutParams(new LinearLayout.LayoutParams(0,LinearLayout.LayoutParams.WRAP_CONTENT,1));
        mid.setGravity(android.view.Gravity.CENTER);
        right.setGravity(android.view.Gravity.END);
        advEnds.addView(left);advEnds.addView(mid);advEnds.addView(right);
        settings.addView(advEnds);
        TextView calTitle=text("时间校准",16,0xFF222222,false);
        calTitle.setPadding(0,dp(14),0,dp(4));settings.addView(calTitle);
        TextView calStatus=text("当前："+TimeSync.source+"，偏差 "+TimeSync.offsetMs+"ms",13,0xFF888888,false);
        settings.addView(calStatus);
        LinearLayout calRow=new LinearLayout(this);calRow.setOrientation(LinearLayout.HORIZONTAL);
        Button calPdd=new Button(this);calPdd.setText("校准拼多多时间");calPdd.setTextSize(13);
        Button calNtp=new Button(this);calNtp.setText("校准 NTP 时间");calNtp.setTextSize(13);
        calPdd.setOnClickListener(v->{calStatus.setText("校准中…");
            TimeSync.syncPdd(()->runOnUiThread(()->calStatus.setText(
                "当前："+TimeSync.source+"，偏差 "+TimeSync.offsetMs+"ms")));});
        calNtp.setOnClickListener(v->{calStatus.setText("校准中…");
            TimeSync.syncNtp(()->runOnUiThread(()->calStatus.setText(
                "当前："+TimeSync.source+"，偏差 "+TimeSync.offsetMs+"ms")));});
        calRow.addView(calPdd,new LinearLayout.LayoutParams(0,-2,1));
        calRow.addView(calNtp,new LinearLayout.LayoutParams(0,-2,1));
        settings.addView(calRow);
        TextView hint=text("悬浮窗只显示一行毫秒时间；点击悬浮窗可放大/缩小，拖动可移动位置",13,0xFF888888,false);
        hint.setPadding(0,dp(8),0,0);settings.addView(hint);
        root.addView(settings);

        Button b1=button("① 开启无障碍服务（必须）",0xFFE02E24,Color.WHITE);
        b1.setOnClickListener(v->startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        root.addView(b1);
        Button b2=button("② 允许后台运行（电池优化白名单）",0xFFE02E24,Color.WHITE);
        b2.setOnClickListener(v->{
            try{Intent i=new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                Uri.parse("package:"+getPackageName()));startActivity(i);}
            catch(Exception e){startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));}
        });
        root.addView(b2);
        Button b4=button("③ Shizuku/MonetSU 授权",0xFFE02E24,Color.WHITE);
        b4.setOnClickListener(v->{
            if(!ShizukuHelper.binderAlive())
                Toast.makeText(this,"未检测到 Shizuku/MonetSU 服务，请先在 MonetSU 里启动服务",Toast.LENGTH_LONG).show();
            else if(ShizukuHelper.granted())
                Toast.makeText(this,"已授权，无障碍被系统关闭时会自动恢复",Toast.LENGTH_SHORT).show();
            else ShizukuHelper.request(1001);
        });
        root.addView(b4);
        Button b3=button("④ 打开拼多多",0xFF07C160,Color.WHITE);
        b3.setOnClickListener(v->{
            Intent i=getPackageManager().getLaunchIntentForPackage("com.xunmeng.pinduoduo");
            if(i!=null)startActivity(i);
            else Toast.makeText(this,"未检测到拼多多",Toast.LENGTH_SHORT).show();
        });
        root.addView(b3);

        LinearLayout help=card();
        help.addView(text("使用方法",17,0xFF222222,true));
        TextView h=text("1. 开启无障碍服务，允许通知和后台运行\n"
            +"2. 提前用减减卡解锁，停在拼多多抢券页\n"
            +"3. 拼多多页面会出现红色悬浮窗，显示毫秒级平台时间和倒计时，可拖动\n"
            +"4. 到点自动下拉刷新并点击抢券按钮\n\n"
            +"⚠ 自动化可能触发拼多多风控，风险自行承担。",14,0xFF444444,false);
        h.setPadding(0,dp(10),0,0);h.setLineSpacing(dp(4),1f);help.addView(h);
        root.addView(help);

        LinearLayout about=card();
        about.addView(text("关于",17,0xFF222222,true));
        String ver="";try{ver=getPackageManager().getPackageInfo(getPackageName(),0).versionName;}catch(Exception e){}
        TextView verTv=text("当前版本 v"+ver,14,0xFF666666,false);
        verTv.setPadding(0,dp(8),0,0);about.addView(verTv);
        LinearLayout updateCard=new LinearLayout(this);
        updateCard.setOrientation(LinearLayout.VERTICAL);
        updateCard.setVisibility(View.GONE);
        GradientDrawable uBg=new GradientDrawable();
        uBg.setColor(0xFFFFF3E0);uBg.setCornerRadius(dp(12));
        uBg.setStroke(dp(1),0xFFE02E24);
        updateCard.setBackground(uBg);
        updateCard.setPadding(dp(14),dp(12),dp(14),dp(12));
        LinearLayout.LayoutParams uLp=new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,LinearLayout.LayoutParams.WRAP_CONTENT);
        uLp.topMargin=dp(10);updateCard.setLayoutParams(uLp);
        TextView uTitle=text("",16,0xFFE02E24,true);updateCard.addView(uTitle);
        TextView uNotes=text("",14,0xFF444444,false);
        uNotes.setPadding(0,dp(6),0,0);updateCard.addView(uNotes);
        ProgressBar uBar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
        uBar.setMax(100);uBar.setProgress(0);uBar.setVisibility(View.GONE);
        LinearLayout.LayoutParams barLp=new LinearLayout.LayoutParams(
            LinearLayout.LayoutParams.MATCH_PARENT,dp(14));
        barLp.topMargin=dp(10);uBar.setLayoutParams(barLp);
        updateCard.addView(uBar);
        TextView uProg=text("",13,0xFF666666,false);
        uProg.setVisibility(View.GONE);updateCard.addView(uProg);
        LinearLayout uBtns=new LinearLayout(this);uBtns.setOrientation(LinearLayout.HORIZONTAL);
        uBtns.setPadding(0,dp(10),0,0);
        Button uLater=button("稍后再说",0xFFEEEEEE,0xFF666666);
        Button uOk=button("下载安装",0xFFE02E24,Color.WHITE);
        LinearLayout.LayoutParams half=new LinearLayout.LayoutParams(0,LinearLayout.LayoutParams.WRAP_CONTENT,1);
        half.rightMargin=dp(6);uLater.setLayoutParams(half);
        LinearLayout.LayoutParams half2=new LinearLayout.LayoutParams(0,LinearLayout.LayoutParams.WRAP_CONTENT,1);
        half2.leftMargin=dp(6);uOk.setLayoutParams(half2);
        uBtns.addView(uLater);uBtns.addView(uOk);updateCard.addView(uBtns);
        about.addView(updateCard);
        uLater.setOnClickListener(v->updateCard.setVisibility(View.GONE));
        UpdateChecker.listener=(cur,tag,notes,url,name)->{
            uTitle.setText("发现新版本 v"+cur+" → v"+tag);
            String clean=notes==null?"":notes.replaceAll("https?://\\S+","")
                .replace("**Full Changelog**:","").replace("**","").trim();
            uNotes.setText(clean);
            uOk.setOnClickListener(v->{
                uOk.setEnabled(false);uLater.setEnabled(false);
                uOk.setText("下载中…");
                uBar.setVisibility(View.VISIBLE);uBar.setProgress(0);
                uProg.setVisibility(View.VISIBLE);uProg.setText("正在连接…");
                UpdateChecker.download(MainActivity.this,url,name,
                    new UpdateChecker.ProgressListener(){
                        public void onProgress(int pct,long done,long total){
                            uBar.setProgress(pct);
                            uProg.setText("下载中 "+pct+"%（"
                                +String.format(Locale.CHINA,"%.1f/%.1f MB",done/1048576f,total/1048576f)+"）");
                        }
                        public void onFail(String msg){
                            uProg.setText("下载中断/失败："+msg+"，可重试");
                            uOk.setEnabled(true);uLater.setEnabled(true);
                            uOk.setText("重新下载");
                        }
                    });
            });
            updateCard.setVisibility(View.VISIBLE);
            updateCard.post(()->scroll.smoothScrollTo(0,updateCard.getBottom()));
            Prefs.log(MainActivity.this,"发现新版本 v"+tag+"（页面内显示）");
        };
        Button bUpdate=button("检查更新",0xFFE02E24,Color.WHITE);
        bUpdate.setOnClickListener(v->{
            if(!bUpdate.isEnabled())return;
            bUpdate.setEnabled(false);bUpdate.setText("检查中…请等待");
            UpdateChecker.check(this,true,()->{
                bUpdate.setEnabled(true);bUpdate.setText("检查更新");
            });
        });
        about.addView(bUpdate);
        root.addView(about);

        setContentView(scroll);
        try{startForegroundService(new Intent(this,KeepAliveService.class));}catch(Exception ignored){}
    }

    private boolean accessibilityOn(){
        String s=Settings.Secure.getString(getContentResolver(),Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        return s!=null && s.contains(getPackageName());
    }
    private void refresh(){
        if(enabledSwitch!=null){
            boolean en=Prefs.get(this).getBoolean("enabled",true);
            if(enabledSwitch.isChecked()!=en)enabledSwitch.setChecked(en);
        }
        boolean on=accessibilityOn();
        statusTv.setText(on?"● 服务运行中":"● 服务未开启");
        statusTv.setTextColor(on?0xFF07C160:0xFFE02E24);
        long remain=(Slots.nextSlotMillis(Calendar.getInstance())-System.currentTimeMillis())/1000;
        if(remain>=3600)countdownTv.setText(String.format(Locale.CHINA,"下一场倒计时 %d小时%02d分",remain/3600,(remain%3600)/60));
        else countdownTv.setText(String.format(Locale.CHINA,"下一场倒计时 %02d:%02d",remain/60,remain%60));
        String hist=Prefs.get(this).getString("log_history","");
        if(hist.isEmpty()){logTv.setText("最近动作：暂无");logToggleTv.setVisibility(View.GONE);}
        else{
            String[] lines=hist.split("\n");
            logToggleTv.setVisibility(lines.length>1?View.VISIBLE:View.GONE);
            logToggleTv.setText(logExpanded?"收起日志 ▴":"展开日志（共"+lines.length+"条）▾");
            logTv.setText("最近动作："+(logExpanded?"\n"+hist:lines[0]));
        }
    }
    protected void onResume(){super.onResume();UpdateChecker.setResumed(true);
        ticker=new Runnable(){public void run(){refresh();handler.postDelayed(this,500);}};
        handler.post(ticker);
    }
    protected void onPause(){super.onPause();UpdateChecker.setResumed(false);handler.removeCallbacks(ticker);}


    // 带固定刻度格的拖动条: -100~+100, 10ms一格共21格; 拖动时拇指上方局部放大显示数值
    class TickSlider extends View {
        java.util.function.IntConsumer listener;
        private PopupWindow popup;private MagnifierView magView;
        private void showPopup(){
            if(popup!=null&&popup.isShowing()){magView.invalidate();return;}
            magView=new MagnifierView(getContext());
            popup=new PopupWindow(magView,getWidth(),dp(78),false);
            popup.setClippingEnabled(false);
            popup.showAsDropDown(this,0,-getHeight()-dp(74));
        }
        private void hidePopup(){if(popup!=null){popup.dismiss();popup=null;}}
        class MagnifierView extends View{
            MagnifierView(Context c){super(c);}
            protected void onDraw(Canvas cv){
                float mw=getWidth(),mh=getHeight();
                float cy=mh/2+dp(14);
                Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
                p.setStyle(Paint.Style.FILL);p.setColor(0xFFFFFFFF);
                RectF box=new RectF(dp(2),dp(2),mw-dp(2),mh-dp(2));
                cv.drawRoundRect(box,dp(10),dp(10),p);
                p.setStyle(Paint.Style.STROKE);p.setColor(0xFFE02E24);p.setStrokeWidth(dp(2));
                cv.drawRoundRect(box,dp(10),dp(10),p);
                float pxPer10=(mw-2*dp(18))/8f;
                p.setStrokeCap(Paint.Cap.ROUND);
                p.setColor(0xFFDDDDDD);p.setStrokeWidth(dp(3));
                cv.drawLine(dp(10),cy,mw-dp(10),cy,p);
                p.setTextAlign(Paint.Align.CENTER);
                for(int dv=-40;dv<=40;dv+=10){
                    int v=value+dv;if(v<-100||v>100)continue;
                    float x=mw/2f+dv/10f*pxPer10;
                    boolean major=v%50==0;
                    p.setStyle(Paint.Style.STROKE);
                    p.setColor(v==0?0xFFE02E24:0xFF999999);
                    p.setStrokeWidth(major?dp(3):dp(2));
                    float len=major?dp(18):dp(11);
                    cv.drawLine(x,cy-len/2,x,cy+len/2,p);
                    p.setStyle(Paint.Style.FILL);p.setColor(0xFF666666);
                    p.setTextSize(dp(10));
                    cv.drawText(String.valueOf(v),x,dp(34),p);
                }
                float cx=mw/2f;
                p.setStyle(Paint.Style.FILL);p.setColor(0xFFE02E24);
                Path tri=new Path();
                tri.moveTo(cx-dp(7),mh-dp(4));tri.lineTo(cx+dp(7),mh-dp(4));
                tri.lineTo(cx,mh-dp(14));tri.close();cv.drawPath(tri,p);
                cv.drawCircle(cx,cy,dp(7),p);
                p.setColor(0xFFFFFFFF);cv.drawCircle(cx,cy,dp(3),p);
                p.setColor(0xFFE02E24);p.setTypeface(Typeface.DEFAULT_BOLD);p.setTextSize(dp(14));
                cv.drawText((value>0?"+":"")+value+"ms",cx,dp(18),p);
            }
        }
        private int value=10;private boolean dragging=false;
        private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        TickSlider(Context c){super(c);}
        void setValue(int v){value=v;invalidate();}
        private float padX(){return dp(18);}
        private float trackY(){return getHeight()/2f;}
        private float xFor(int v){return padX()+(v+100)/200f*(getWidth()-2*padX());}
        private int valueFor(float x){
            float f=(x-padX())/(getWidth()-2*padX());
            int v=Math.round(f*20)*10-100;
            return Math.max(-100,Math.min(100,v));
        }
        protected void onDraw(Canvas cv){
            float y=trackY();
            // 轨道
            p.setStyle(Paint.Style.STROKE);p.setStrokeCap(Paint.Cap.ROUND);
            p.setColor(0xFFDDDDDD);p.setStrokeWidth(dp(4));
            cv.drawLine(padX(),y,getWidth()-padX(),y,p);
            p.setColor(0xFF009688);
            cv.drawLine(padX(),y,xFor(value),y,p);
            // 固定刻度格: 每10ms一小格, 每50ms一大格
            for(int v=-100;v<=100;v+=10){
                boolean major=v%50==0;
                p.setColor(v==0?0xFFE02E24:0xFF999999);
                p.setStrokeWidth(major?dp(2):dp(1));
                float len=major?dp(12):dp(7);
                cv.drawLine(xFor(v),y-len/2,xFor(v),y+len/2,p);
            }
            // 拇指
            p.setStyle(Paint.Style.FILL);p.setColor(0xFF009688);
            cv.drawCircle(xFor(value),y,dragging?dp(13):dp(11),p);
            p.setColor(0xFFFFFFFF);
            cv.drawCircle(xFor(value),y,dragging?dp(5):dp(4),p);
        }
        public boolean onTouchEvent(MotionEvent e){
            switch(e.getAction()){
                case MotionEvent.ACTION_DOWN:
                case MotionEvent.ACTION_MOVE:
                    dragging=true;
                    int v=valueFor(e.getX());
                    showPopup();
                    if(v!=value){value=v;if(listener!=null)listener.accept(v);if(magView!=null)magView.invalidate();}
                    invalidate();return true;
                case MotionEvent.ACTION_UP:
                case MotionEvent.ACTION_CANCEL:
                    dragging=false;hidePopup();invalidate();return true;
            }
            return super.onTouchEvent(e);
        }
    }

    private String advLabel(int v){
        if(v>0)return "提前 "+v+"ms 刷新（到点前下拉）";
        if(v<0)return "延迟 "+(-v)+"ms 刷新（到点后下拉）";
        return "正点刷新（到点下拉）";
    }
}
