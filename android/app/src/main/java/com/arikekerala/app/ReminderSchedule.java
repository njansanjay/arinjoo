package com.arikekerala.app;

import java.util.Calendar;

final class ReminderSchedule {
 static Calendar next(Calendar now){
  Calendar next=(Calendar)now.clone();
  next.set(Calendar.MINUTE,0);next.set(Calendar.SECOND,0);next.set(Calendar.MILLISECOND,0);
  next.set(Calendar.HOUR_OF_DAY,6);
  if(next.getTimeInMillis()<=now.getTimeInMillis())next.set(Calendar.HOUR_OF_DAY,17);
  if(next.getTimeInMillis()<=now.getTimeInMillis()){next.add(Calendar.DAY_OF_YEAR,1);next.set(Calendar.HOUR_OF_DAY,6);}
  return next;
 }
}
