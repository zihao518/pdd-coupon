package com.example.pddcoupon;
import android.content.*;
public class Prefs {
    public static SharedPreferences get(Context c){return c.getSharedPreferences("settings",Context.MODE_PRIVATE);}
    public static boolean enabled(Context c){return get(c).getBoolean("enabled",true);}
    public static boolean overlay(Context c){return get(c).getBoolean("overlay",true);}
    public static boolean vibrate(Context c){return get(c).getBoolean("vibrate",true);}
    public static boolean notify(Context c){return get(c).getBoolean("notify",true);}
    public static void log(Context c,String s){
        String t=new java.text.SimpleDateFormat("HH:mm:ss",java.util.Locale.CHINA).format(new java.util.Date());
        String line=t+" "+s;
        String hist=get(c).getString("log_history","");
        String[] lines=hist.isEmpty()?new String[0]:hist.split("\n");
        StringBuilder sb=new StringBuilder(line);
        for(int i=0;i<lines.length&&i<9;i++)sb.append("\n").append(lines[i]);
        get(c).edit().putString("last_log",line).putString("log_history",sb.toString()).apply();
    }
}
