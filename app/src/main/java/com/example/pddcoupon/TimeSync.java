package com.example.pddcoupon;
import java.io.*;
import java.net.*;
import java.text.*;
import java.util.*;
// 平台时间校准: SNTP(阿里云NTP)为主, 拼多多服务器HTTP Date头为备
public class TimeSync {
    public static volatile long offsetMs = 0;
    public static volatile String source = "未校准";
    public static long now(){ return System.currentTimeMillis()+offsetMs; }

    public static void syncAsync(){ syncNtp(null); }
    public static void syncNtp(Runnable done){
        new Thread(()->{
            Long off=sntp("ntp.aliyun.com");
            if(off==null)off=sntp("ntp1.aliyun.com");
            if(off!=null){offsetMs=off;source="NTP校准";}
            else syncPdd(done);
            if(done!=null)done.run();
        }).start();
    }
    public static void syncPdd(Runnable done){
        new Thread(()->{
            Long off=httpDate("https://mobile.yangkeduo.com");
            if(off==null)off=httpDate("https://www.pinduoduo.com");
            if(off!=null){offsetMs=off;source="拼多多平台时间";}
            if(done!=null)done.run();
        }).start();
    }
    private static Long sntp(String host){
        try{
            DatagramSocket sock=new DatagramSocket();sock.setSoTimeout(3000);
            byte[] buf=new byte[48];buf[0]=0x1B;
            InetAddress addr=InetAddress.getByName(host);
            long t1=System.currentTimeMillis();
            sock.send(new DatagramPacket(buf,48,addr,123));
            DatagramPacket resp=new DatagramPacket(buf,48);
            sock.receive(resp);
            long t4=System.currentTimeMillis();sock.close();
            long secs=((buf[40]&0xFFL)<<24)|((buf[41]&0xFFL)<<16)|((buf[42]&0xFFL)<<8)|(buf[43]&0xFFL);
            long frac=((buf[44]&0xFFL)<<24)|((buf[45]&0xFFL)<<16)|((buf[46]&0xFFL)<<8)|(buf[47]&0xFFL);
            long serverMs=(secs-2208988800L)*1000+frac*1000/0x100000000L;
            return serverMs-(t1+t4)/2;
        }catch(Exception e){return null;}
    }
    private static Long httpDate(String url){
        try{
            long t1=System.currentTimeMillis();
            HttpURLConnection c=(HttpURLConnection)new URL(url).openConnection();
            c.setRequestMethod("HEAD");c.setConnectTimeout(3000);c.setReadTimeout(3000);
            c.getResponseCode();
            String date=c.getHeaderField("Date");c.disconnect();
            long t4=System.currentTimeMillis();
            if(date==null)return null;
            SimpleDateFormat f=new SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss zzz",Locale.US);
            long serverMs=f.parse(date).getTime()+500; // Date头秒级精度,取中点
            return serverMs-(t1+t4)/2;
        }catch(Exception e){return null;}
    }
}
