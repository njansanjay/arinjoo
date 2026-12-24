package com.arikekerala.app;

import android.Manifest;
import android.app.AlarmManager;
import android.app.Notification;
import android.app.NotificationChannel;
import android.app.NotificationManager;
import android.app.PendingIntent;
import android.content.BroadcastReceiver;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.util.Xml;
import org.xmlpull.v1.XmlPullParser;
import java.io.InputStream;
import java.net.HttpURLConnection;
import java.net.URL;
import java.util.Calendar;

public class MorningNews extends BroadcastReceiver {
 private static final String PREFS="morning_news", ENABLED="enabled", CHANNEL="morning_news", ACTION="com.arikekerala.app.MORNING_NEWS";
 static boolean enabled(Context context){return context.getSharedPreferences(PREFS,0).getBoolean(ENABLED,false);}
 static void setEnabled(Context context, boolean value){context.getSharedPreferences(PREFS,0).edit().putBoolean(ENABLED,value).apply();schedule(context);}
 static void schedule(Context context){
  AlarmManager alarms=(AlarmManager)context.getSystemService(Context.ALARM_SERVICE);
  Intent intent=new Intent(context,MorningNews.class).setAction(ACTION);
  PendingIntent pending=PendingIntent.getBroadcast(context,0,intent,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
  alarms.cancel(pending);
  if(!enabled(context))return;
  Calendar next=Calendar.getInstance();next.set(Calendar.HOUR_OF_DAY,6);next.set(Calendar.MINUTE,0);next.set(Calendar.SECOND,0);next.set(Calendar.MILLISECOND,0);
  if(next.getTimeInMillis()<=System.currentTimeMillis())next.add(Calendar.DAY_OF_YEAR,1);
  alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,next.getTimeInMillis(),pending);
 }
 @Override public void onReceive(Context context,Intent intent){
  String action=intent.getAction();
  if(!ACTION.equals(action)){schedule(context);return;}
  if(!enabled(context))return;
  schedule(context);
  PendingResult result=goAsync();
  new Thread(()->{try{showHeadline(context);}finally{result.finish();}}).start();
 }
 private static void showHeadline(Context context){
  if(Build.VERSION.SDK_INT>=33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)return;
  HttpURLConnection connection=null;
  try{
   String endpoint="https://news.google.com/rss?hl=en-IN&gl=IN&ceid=IN:en";
   connection=(HttpURLConnection)new URL(endpoint).openConnection();connection.setConnectTimeout(4000);connection.setReadTimeout(4000);
   connection.setRequestProperty("User-Agent","arinjoo Android/1.9");
   if(connection.getResponseCode()!=200)return;
   XmlPullParser parser=Xml.newPullParser();try(InputStream input=connection.getInputStream()){
    parser.setInput(input,"UTF-8");boolean inItem=false;String title=null;
    for(int event=parser.getEventType();event!=XmlPullParser.END_DOCUMENT;event=parser.next()){
     if(event==XmlPullParser.START_TAG && "item".equals(parser.getName()))inItem=true;
     else if(inItem && event==XmlPullParser.START_TAG && "title".equals(parser.getName()))title=parser.nextText().trim();
     else if(inItem && event==XmlPullParser.END_TAG && "item".equals(parser.getName()))break;
    }
    if(title==null||title.isEmpty())return;
    NotificationManager manager=(NotificationManager)context.getSystemService(Context.NOTIFICATION_SERVICE);
    if(Build.VERSION.SDK_INT>=26)manager.createNotificationChannel(new NotificationChannel(CHANNEL,"Morning news",NotificationManager.IMPORTANCE_DEFAULT));
    Intent open=new Intent(context,MainActivity.class).setFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP|Intent.FLAG_ACTIVITY_SINGLE_TOP);
    PendingIntent tap=PendingIntent.getActivity(context,0,open,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
    Notification.Builder builder=Build.VERSION.SDK_INT>=26?new Notification.Builder(context,CHANNEL):new Notification.Builder(context);
    builder.setSmallIcon(R.mipmap.ic_launcher).setContentTitle("Today's top story").setContentText(title).setStyle(new Notification.BigTextStyle().bigText(title)).setContentIntent(tap).setAutoCancel(true);
    manager.notify(600,builder.build());
   }
  }catch(Exception ignored){}finally{if(connection!=null)connection.disconnect();}
 }
}
