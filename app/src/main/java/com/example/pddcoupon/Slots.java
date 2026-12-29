package com.example.pddcoupon;
import java.util.*;
public class Slots {
    // 场次: 0:00 一次; 8:00-19:30 每半小时; 20:00-20:45 每15分钟; 21:00 一次; 其余无
    public static boolean isSlot(int hour,int min){
        if(hour==0&&min==0)return true;
        if(hour>=8&&hour<20&&(min==0||min==30))return true;
        if(hour==20&&(min==0||min==15||min==30||min==45))return true;
        if(hour==21&&min==0)return true;
        return false;
    }
    public static long nextSlotMillis(Calendar now){
        Calendar c=(Calendar)now.clone();
        c.set(Calendar.SECOND,0);c.set(Calendar.MILLISECOND,0);
        for(int i=0;i<60*25;i++){
            c.add(Calendar.MINUTE,1);
            if(isSlot(c.get(Calendar.HOUR_OF_DAY),c.get(Calendar.MINUTE)))
                return c.getTimeInMillis();
        }
        return c.getTimeInMillis();
    }
    public static boolean inSlotWindow(Calendar c,int beforeSec,int afterSec){
        long now=c.getTimeInMillis();
        Calendar s=(Calendar)c.clone();s.set(Calendar.SECOND,0);s.set(Calendar.MILLISECOND,0);
        if(isSlot(s.get(Calendar.HOUR_OF_DAY),s.get(Calendar.MINUTE))
            &&now-s.getTimeInMillis()<=afterSec*1000L)return true;
        long next=nextSlotMillis(c);
        return next-now<=beforeSec*1000L;
    }
}
