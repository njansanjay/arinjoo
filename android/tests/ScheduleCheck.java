package com.arikekerala.app;
import java.util.*;
class ScheduleCheck {
 public static void main(String[] args){
  for(String zone:new String[]{"Asia/Kolkata","America/New_York","Europe/Berlin"}){
   for(int[] test:new int[][]{{5,59,6,0},{6,0,18,0},{17,59,18,0},{18,0,6,1},{23,59,6,1}}){
    Calendar kerala=Calendar.getInstance(TimeZone.getTimeZone("Asia/Kolkata"));kerala.clear();kerala.set(2026,Calendar.MARCH,28,test[0],test[1]);
    Calendar now=Calendar.getInstance(TimeZone.getTimeZone(zone));now.setTimeInMillis(kerala.getTimeInMillis());
    Calendar next=ReminderSchedule.next(now);
    if(!"Asia/Kolkata".equals(next.getTimeZone().getID()) || next.get(Calendar.HOUR_OF_DAY)!=test[2] || next.get(Calendar.DAY_OF_MONTH)!=28+test[3] || next.getTimeInMillis()<=now.getTimeInMillis())throw new AssertionError(zone+Arrays.toString(test));
   }
  }
  System.out.println("15 schedule boundary and timezone checks passed");
 }
}
