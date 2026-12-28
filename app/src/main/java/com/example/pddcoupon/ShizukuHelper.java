package com.example.pddcoupon;
import android.content.*;
import android.content.pm.PackageManager;
import android.provider.Settings;
import rikka.shizuku.Shizuku;
// Shizuku/MonetSU 兼容授权: 拿到 ADB 级权限后自动恢复无障碍开关
public class ShizukuHelper {
    public static boolean binderAlive(){
        try{return Shizuku.pingBinder();}catch(Exception e){return false;}
    }
    public static boolean granted(){
        try{return binderAlive()&&Shizuku.checkSelfPermission()==PackageManager.PERMISSION_GRANTED;}
        catch(Exception e){return false;}
    }
    public static void request(int code){
        try{if(binderAlive()&&!granted())Shizuku.requestPermission(code);}catch(Exception ignored){}
    }
    // 无障碍被系统关闭时, 通过 Shizuku shell 写回系统设置重新启用
    public static boolean reenableAccessibility(Context ctx){
        String svc=ctx.getPackageName()+"/"+ctx.getPackageName()+".CouponService";
        // 先试 WRITE_SECURE_SETTINGS 直写(ADB pm grant 授权后可用)
        try{
            String cur=Settings.Secure.getString(ctx.getContentResolver(),
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            String next=(cur==null||cur.isEmpty())?svc:(cur.contains(svc)?cur:cur+":"+svc);
            Settings.Secure.putString(ctx.getContentResolver(),
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES,next);
            Settings.Secure.putInt(ctx.getContentResolver(),
                Settings.Secure.ACCESSIBILITY_ENABLED,1);
            return true;
        }catch(Exception ignored){}
        if(!granted())return false;
        try{
            String cur=Settings.Secure.getString(ctx.getContentResolver(),
                Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES);
            String next=(cur==null||cur.isEmpty())?svc:(cur.contains(svc)?cur:cur+":"+svc);
            String cmd="settings put secure enabled_accessibility_services "+next
                      +" && settings put secure accessibility_enabled 1";
            java.lang.reflect.Method m=Shizuku.class.getDeclaredMethod(
                "newProcess",String[].class,String[].class,String.class);
            m.setAccessible(true);
            Process p=(Process)m.invoke(null,new String[]{"sh","-c",cmd},null,null);
            p.waitFor();
            return true;
        }catch(Exception e){return false;}
    }
}
