package com.arikekerala.app;

import java.util.Calendar;
import java.util.TimeZone;

final class ReminderSchedule {
 static Calendar next(Calendar now){
  Calendar next=Calendar.getInstance(TimeZone.getTimeZone("Asia/Kolkata"));
  next.setTimeInMillis(now.getTimeInMillis());
  next.set(Calendar.MINUTE,0);next.set(Calendar.SECOND,0);next.set(Calendar.MILLISECOND,0);
  next.set(Calendar.HOUR_OF_DAY,6);
  if(next.getTimeInMillis()<=now.getTimeInMillis())next.set(Calendar.HOUR_OF_DAY,18);
  if(next.getTimeInMillis()<=now.getTimeInMillis()){next.add(Calendar.DAY_OF_YEAR,1);next.set(Calendar.HOUR_OF_DAY,6);}
  return next;
 }
}
