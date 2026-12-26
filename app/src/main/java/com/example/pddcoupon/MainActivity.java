package com.example.pddcoupon;
import android.app.Activity;import android.content.Intent;import android.os.Bundle;import android.provider.Settings;import android.widget.*;
public class MainActivity extends Activity{
 protected void onCreate(Bundle b){super.onCreate(b);
  LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);l.setPadding(40,40,40,40);
  TextView t=new TextView(this);t.setText("整点抢券助手\n\n1. 点下面按钮开启无障碍服务\n2. 提前打开拼多多整点抢券页并解锁\n3. 整点前停在抢券页并解锁，整点自动下拉刷新并点击按钮位置\n\n风险：自动化可能触发拼多多风控，自行承担。");t.setTextSize(16);l.addView(t);
  Button btn=new Button(this);btn.setText("开启无障碍服务");btn.setOnClickListener(v->startActivity(new Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS)));l.addView(btn);
  setContentView(l);
 }
}
