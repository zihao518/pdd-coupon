package com.example.pddcoupon;
import android.app.*;
import android.content.*;
import android.net.Uri;
import android.os.*;
import android.provider.Settings;
import android.widget.Toast;
import androidx.core.content.FileProvider;
import java.io.*;
import java.net.*;
import org.json.*;

public class UpdateChecker {
    private static volatile boolean checking=false;
    private static volatile boolean dialogShowing=false;
    private static volatile boolean resumed=false;
    private static AlertDialog currentDialog=null;
    private static String cachedTag=null,cachedNotes=null,cachedUrl=null,cachedName=null,cachedCur=null;
    public static void setResumed(boolean r){resumed=r;}
    public interface UpdateListener{void onUpdate(String cur,String tag,String notes,String url,String name);}
    public interface ProgressListener{void onProgress(int percent,long done,long total);void onFail(String msg);}
    public static volatile UpdateListener listener=null;
    private static final String API="https://api.github.com/repos/zihao518/pdd-coupon/releases/latest";
    private static final String[] PROXIES={"","https://gh-proxy.com/","https://ghfast.top/","https://ghproxy.net/"};
    public static void check(Activity act, boolean manual){check(act,manual,null);}
    public static void check(Activity act, boolean manual, Runnable onDone){
        if(checking||dialogShowing){if(onDone!=null)act.runOnUiThread(onDone);return;}
        checking=true;
        new Thread(()->{
            try{
                BufferedReader r=null;Exception lastErr=null;
                for(String prefix:PROXIES){
                    try{
                        HttpURLConnection c=(HttpURLConnection)new URL(prefix+API).openConnection();
                        c.setConnectTimeout(8000);c.setReadTimeout(10000);
                        c.setRequestProperty("Accept","application/vnd.github+json");
                        c.setRequestProperty("User-Agent","pdd-coupon");
                        if(c.getResponseCode()>=400)throw new java.io.IOException("HTTP "+c.getResponseCode());
                        r=new BufferedReader(new InputStreamReader(c.getInputStream()));break;
                    }catch(Exception e){lastErr=e;}
                }
                if(r==null)throw lastErr!=null?lastErr:new java.io.IOException("check failed");
                StringBuilder sb=new StringBuilder();String line;
                while((line=r.readLine())!=null)sb.append(line);
                JSONObject j=new JSONObject(sb.toString());
                String tag=j.getString("tag_name").replace("v","");
                String notes=j.optString("body","");
                String apkUrl=null;String apkName=null;
                JSONArray assets=j.getJSONArray("assets");
                for(int i=0;i<assets.length();i++){
                    JSONObject a=assets.getJSONObject(i);
                    if(a.getString("name").endsWith(".apk")){
                        apkUrl=a.getString("browser_download_url");apkName=a.getString("name");break;
                    }
                }
                // 更新内容: 优先取 README 对应版本记录
                String changelog=fetchChangelog(tag);
                if(changelog!=null&&!changelog.isEmpty())notes="本次更新\n"+changelog;
                String cur=act.getPackageManager().getPackageInfo(act.getPackageName(),0).versionName;
                checking=false;
                if(apkUrl!=null && compare(tag,cur)>0){
                    String url=apkUrl,name=apkName,finalNotes=notes;
                    cachedTag=tag;cachedNotes=finalNotes;cachedUrl=url;cachedName=name;cachedCur=cur;
                    act.runOnUiThread(()->{
                        if(listener!=null)listener.onUpdate(cur,tag,finalNotes,url,name);
                        if(onDone!=null)onDone.run();});
                }else if(manual){
                    act.runOnUiThread(()->{Toast.makeText(act,"已是最新版 v"+cur,Toast.LENGTH_SHORT).show();
                        if(onDone!=null)onDone.run();});
                }else if(onDone!=null)act.runOnUiThread(onDone);
            }catch(Exception e){
                checking=false;
                if(manual)act.runOnUiThread(()->{Toast.makeText(act,"检查更新失败："+e.getMessage(),Toast.LENGTH_LONG).show();
                    if(onDone!=null)onDone.run();});
                else if(onDone!=null)act.runOnUiThread(onDone);
            }
        }).start();
    }
    private static int compare(String a,String b){
        // 版本命名重置过渡: 4.x -> 1.0.0 视为新版
        try{
            int am=Integer.parseInt(a.split("\\.")[0]);
            int bm=Integer.parseInt(b.split("\\.")[0]);
            if(bm>=4&&am==1)return 1;
        }catch(Exception ignored){}
        String[] x=a.split("\\."),y=b.split("\\.");
        for(int i=0;i<Math.max(x.length,y.length);i++){
            int xi=i<x.length?Integer.parseInt(x[i]):0;
            int yi=i<y.length?Integer.parseInt(y[i]):0;
            if(xi!=yi)return xi-yi;
        }
        return 0;
    }
    private static android.view.View overlayView=null;

    private static String fetchChangelog(String tag){
        String[] urls={
            "https://raw.githubusercontent.com/zihao518/pdd-coupon/main/README.md",
            "https://gh-proxy.com/https://raw.githubusercontent.com/zihao518/pdd-coupon/main/README.md",
            "https://ghfast.top/https://raw.githubusercontent.com/zihao518/pdd-coupon/main/README.md"};
        for(String u:urls){
            try{
                HttpURLConnection c=(HttpURLConnection)new URL(u).openConnection();
                c.setConnectTimeout(6000);c.setReadTimeout(6000);
                c.setRequestProperty("User-Agent","pdd-coupon");
                if(c.getResponseCode()>=400)continue;
                BufferedReader r=new BufferedReader(new InputStreamReader(c.getInputStream(),"UTF-8"));
                StringBuilder sb=new StringBuilder();String line;
                while((line=r.readLine())!=null)sb.append(line).append("\n");
                String md=sb.toString();
                String head="### v"+tag;
                int i=md.indexOf(head);
                if(i<0)continue;
                int start=md.indexOf("\n",i);
                int end=md.indexOf("\n### ",start);
                String sec=(end<0?md.substring(start):md.substring(start,end)).trim();
                if(!sec.isEmpty())return sec;
            }catch(Exception ignored){}
        }
        return null;
    }
    private static void showDialog(Activity act,String cur,String tag,String notes,String url,String name){
        float d=act.getResources().getDisplayMetrics().density;
        int pad=(int)(24*d);
        android.widget.LinearLayout root=new android.widget.LinearLayout(act);
        root.setOrientation(android.widget.LinearLayout.VERTICAL);
        root.setPadding(pad,pad,pad,pad/2);
        android.graphics.drawable.GradientDrawable bg=new android.graphics.drawable.GradientDrawable();
        bg.setColor(0xFFFFFFFF);bg.setCornerRadius(16*d);root.setBackground(bg);
        android.widget.TextView title=new android.widget.TextView(act);
        title.setText("发现新版本");title.setTextSize(20);
        title.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        title.setTextColor(0xFF222222);root.addView(title);
        android.widget.TextView ver=new android.widget.TextView(act);
        ver.setText("v"+cur+"  →  v"+tag);ver.setTextSize(16);
        ver.setTextColor(0xFFE02E24);ver.setPadding(0,pad/2,0,0);root.addView(ver);
        String clean=notes==null?"":notes.replaceAll("https?://\\S+","").replace("**Full Changelog**:","").replace("**","").trim();
        if(!clean.isEmpty()){
            android.widget.TextView nt=new android.widget.TextView(act);
            nt.setText(clean);nt.setTextSize(14);nt.setTextColor(0xFF666666);
            nt.setPadding(0,pad/2,0,0);root.addView(nt);
        }
        android.widget.LinearLayout btnRow=new android.widget.LinearLayout(act);
        btnRow.setOrientation(android.widget.LinearLayout.HORIZONTAL);
        btnRow.setGravity(android.view.Gravity.END);
        btnRow.setPadding(0,pad,0,0);
        android.widget.Button later=new android.widget.Button(act);
        later.setText("稍后再说");later.setTextColor(0xFF666666);
        later.setBackgroundColor(0x00000000);
        android.widget.Button ok=new android.widget.Button(act);
        ok.setText("下载安装");ok.setTextColor(0xFFE02E24);
        ok.setBackgroundColor(0x00000000);
        ok.setTypeface(android.graphics.Typeface.DEFAULT_BOLD);
        btnRow.addView(later);btnRow.addView(ok);root.addView(btnRow);
        if(currentDialog!=null&&currentDialog.isShowing())currentDialog.dismiss();
        AlertDialog dlg=new AlertDialog.Builder(act).setView(root).setCancelable(false).create();
        dlg.setCanceledOnTouchOutside(false);
        currentDialog=dlg;dialogShowing=true;
        dlg.setOnDismissListener(dd->{dialogShowing=false;if(currentDialog==dlg)currentDialog=null;Prefs.log(act,"更新弹窗已关闭");});
        later.setOnClickListener(v->dlg.dismiss());
        ok.setOnClickListener(v->{dlg.dismiss();download(act,url,name);});
        Prefs.log(act,"更新弹窗弹出 v"+tag);
        dlg.show();
    }
    public static void download(Activity act,String url,String name){download(act,url,name,null);}
    public static void download(Activity act,String url,String name,ProgressListener pl){
        Toast.makeText(act,"开始下载 "+name,Toast.LENGTH_SHORT).show();
        new Thread(()->{
            try{
                File dir=new File(act.getExternalCacheDir(),"update");
                if(!dir.exists())dir.mkdirs();
                File out=new File(dir,name);
                String[] mirrors={"", "https://gh-proxy.com/", "https://ghfast.top/", "https://ghproxy.net/", "https://mirror.ghproxy.com/"};
                InputStream in=null;Exception last=null;long total=-1;
                for(String prefix:mirrors){
                    try{
                        HttpURLConnection c=(HttpURLConnection)new URL(prefix+url).openConnection();
                        c.setInstanceFollowRedirects(true);
                        c.setConnectTimeout(8000);c.setReadTimeout(30000);
                        c.setRequestProperty("User-Agent","pdd-coupon");
                        if(c.getResponseCode()>=400)throw new java.io.IOException("HTTP "+c.getResponseCode());
                        total=c.getContentLengthLong();in=c.getInputStream();break;
                    }catch(Exception e){last=e;}
                }
                if(in==null)throw last!=null?last:new java.io.IOException("download failed");
                FileOutputStream fos=new FileOutputStream(out);
                byte[] buf=new byte[16384];int n;long done=0;int lastPct=-1;
                while((n=in.read(buf))>0){fos.write(buf,0,n);done+=n;
                    if(pl!=null&&total>0){int pct=(int)(done*100/total);
                        if(pct!=lastPct){lastPct=pct;long dF=done,tF=total;
                            act.runOnUiThread(()->pl.onProgress(pct,dF,tF));}}}
                fos.close();in.close();
                if(total>0&&done<total)throw new java.io.IOException("下载中断 "+done+"/"+total);
                act.runOnUiThread(()->install(act,out));
            }catch(Exception e){
                act.runOnUiThread(()->{Toast.makeText(act,"下载失败："+e.getMessage(),Toast.LENGTH_LONG).show();
                    if(pl!=null)pl.onFail(e.getMessage());});
            }
        }).start();
    }
    private static void install(Activity act,File apk){
        if(Build.VERSION.SDK_INT>=26 && !act.getPackageManager().canRequestPackageInstalls()){
            Toast.makeText(act,"请先允许本应用安装未知应用，然后重新点下载安装",Toast.LENGTH_LONG).show();
            act.startActivity(new Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES,
                Uri.parse("package:"+act.getPackageName())));
            return;
        }
        Uri uri=FileProvider.getUriForFile(act,act.getPackageName()+".fileprovider",apk);
        Intent i=new Intent(Intent.ACTION_VIEW);
        i.setDataAndType(uri,"application/vnd.android.package-archive");
        i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_ACTIVITY_NEW_TASK);
        act.startActivity(i);
    }
}
