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
    private TextView statusTv, countdownTv, logTv;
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
        col.addView(text(sub,13,0xFF888888,false));
        row.addView(col,new LinearLayout.LayoutParams(0,-2,1));
        Switch sw=new Switch(this);sw.setChecked(Prefs.get(this).getBoolean(key,def));
        sw.setOnCheckedChangeListener((v,checked)->Prefs.get(this).edit().putBoolean(key,checked).apply());
        row.addView(sw);return row;
    }

    protected void onCreate(Bundle b){
        super.onCreate(b);
        if(Build.VERSION.SDK_INT>=33) requestPermissions(new String[]{"android.permission.POST_NOTIFICATIONS"},1);
        ScrollView scroll=new ScrollView(this);scroll.setBackgroundColor(0xFFF5F5F7);
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(20),dp(28),dp(20),dp(28));scroll.addView(root);

        root.addView(text("🎟 抢券助手",26,0xFFE02E24,true));
        TextView sub=text("8-20点每半小时 · 20-21点每15分钟 · 0点一场",14,0xFF666666,false);
        sub.setPadding(0,dp(6),0,0);root.addView(sub);

        LinearLayout statusCard=card();
        statusTv=text("",17,0xFF222222,true);statusCard.addView(statusTv);
        countdownTv=text("",30,0xFFE02E24,true);countdownTv.setPadding(0,dp(8),0,0);
        statusCard.addView(countdownTv);
        logTv=text("",13,0xFF888888,false);logTv.setPadding(0,dp(8),0,0);
        statusCard.addView(logTv);
        root.addView(statusCard);

        LinearLayout settings=card();
        settings.addView(text("设置",17,0xFF222222,true));
        settings.addView(switchRow("自动抢券","到点自动下拉刷新并点击按钮","enabled",true));
        settings.addView(switchRow("悬浮状态条","在拼多多页面顶部显示倒计时和状态","overlay",true));
        settings.addView(switchRow("震动提醒","开抢前10秒和点击时震动","vibrate",true));
        settings.addView(switchRow("通知提醒","后台常驻通知显示下一场时间","notify",true));
        TextView advTitle=text("提前刷新（到点前下拉）",16,0xFF222222,false);
        advTitle.setPadding(0,dp(14),0,dp(4));settings.addView(advTitle);
        RadioGroup rg=new RadioGroup(this);rg.setOrientation(RadioGroup.HORIZONTAL);
        int[] advVals={0,100,300,500,1000,2000};
        String[] advLabels={"0","0.1秒","0.3秒","0.5秒","1秒","2秒"};
        int curAdv=Prefs.get(this).getInt("advance_ms",500);
        for(int i=0;i<advVals.length;i++){
            RadioButton rb=new RadioButton(this);rb.setText(advLabels[i]);rb.setTextSize(13);
            rb.setId(advVals[i]);if(advVals[i]==curAdv)rb.setChecked(true);rg.addView(rb);
        }
        rg.setOnCheckedChangeListener((g,id)->Prefs.get(this).edit().putInt("advance_ms",id).apply());
        settings.addView(rg);
        TextView sizeTitle=text("悬浮窗大小",16,0xFF222222,false);
        sizeTitle.setPadding(0,dp(14),0,0);settings.addView(sizeTitle);
        SeekBar sb=new SeekBar(this);sb.setMax(16);
        sb.setProgress(Prefs.get(this).getInt("overlay_size",14)-12);
        sb.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar b,int prog,boolean fromUser){
                Prefs.get(MainActivity.this).edit().putInt("overlay_size",prog+12).apply();}
            public void onStartTrackingTouch(SeekBar b){}
            public void onStopTrackingTouch(SeekBar b){}
        });
        settings.addView(sb);
        TextView hint=text("悬浮窗可直接拖动调整位置，显示平台校准时间（精确到毫秒）",13,0xFF888888,false);
        settings.addView(hint);
        root.addView(settings);

        Button b1=button("① 开启无障碍服务（必须）",0xFFE02E24,Color.WHITE);
        b1.setOnClickListener(v->startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));
        root.addView(b1);
        Button b2=button("② 允许后台运行（电池优化白名单）",Color.WHITE,0xFF222222);
        b2.setOnClickListener(v->{
            try{Intent i=new Intent(Settings.ACTION_REQUEST_IGNORE_BATTERY_OPTIMIZATIONS,
                Uri.parse("package:"+getPackageName()));startActivity(i);}
            catch(Exception e){startActivity(new Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS));}
        });
        root.addView(b2);
        Button b3=button("③ 打开拼多多",0xFF07C160,Color.WHITE);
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

        setContentView(scroll);
    }

    private boolean accessibilityOn(){
        String s=Settings.Secure.getString(getContentResolver(),Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
        return s!=null && s.contains(getPackageName());
    }
    private void refresh(){
        boolean on=accessibilityOn();
        statusTv.setText(on?"● 服务运行中":"● 服务未开启");
        statusTv.setTextColor(on?0xFF07C160:0xFFE02E24);
        long remain=(Slots.nextSlotMillis(Calendar.getInstance())-System.currentTimeMillis())/1000;
        if(remain>=3600)countdownTv.setText(String.format(Locale.CHINA,"下一场 %d小时%02d分",remain/3600,(remain%3600)/60));
        else countdownTv.setText(String.format(Locale.CHINA,"下一场 %02d:%02d",remain/60,remain%60));
        logTv.setText("最近动作："+Prefs.get(this).getString("last_log","暂无"));
    }
    protected void onResume(){super.onResume();
        ticker=new Runnable(){public void run(){refresh();handler.postDelayed(this,500);}};
        handler.post(ticker);
    }
    protected void onPause(){super.onPause();handler.removeCallbacks(ticker);}
}
