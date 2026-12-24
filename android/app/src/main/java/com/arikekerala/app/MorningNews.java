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
  if(!enabled(context)){((android.app.job.JobScheduler)context.getSystemService(Context.JOB_SCHEDULER_SERVICE)).cancel(600);return;}
  Calendar next=Calendar.getInstance();next.set(Calendar.MINUTE,0);next.set(Calendar.SECOND,0);next.set(Calendar.MILLISECOND,0);
  long now=System.currentTimeMillis();next.set(Calendar.HOUR_OF_DAY,6);
  if(next.getTimeInMillis()<=now)next.set(Calendar.HOUR_OF_DAY,17);
  if(next.getTimeInMillis()<=now){next.add(Calendar.DAY_OF_YEAR,1);next.set(Calendar.HOUR_OF_DAY,6);}
  alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,next.getTimeInMillis(),pending);
 }
 @Override public void onReceive(Context context,Intent intent){
  String action=intent.getAction();
  if(!ACTION.equals(action)){schedule(context);return;}
  if(!enabled(context))return;
  schedule(context);
  int hour=Calendar.getInstance().get(Calendar.HOUR_OF_DAY);if(hour!=6 && hour!=17)return;
  android.app.job.JobInfo job=new android.app.job.JobInfo.Builder(600,new android.content.ComponentName(context,NewsReminderJob.class)).setRequiredNetworkType(android.app.job.JobInfo.NETWORK_TYPE_ANY).build();
  ((android.app.job.JobScheduler)context.getSystemService(Context.JOB_SCHEDULER_SERVICE)).schedule(job);
 }
 static void showHeadline(Context context){
  if(!enabled(context))return;
  if(Build.VERSION.SDK_INT>=33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)return;
  HttpURLConnection connection=null;
  try{
   String endpoint="https://news.google.com/rss?hl=en-IN&gl=IN&ceid=IN:en";
   connection=(HttpURLConnection)new URL(endpoint).openConnection();connection.setConnectTimeout(4000);connection.setReadTimeout(4000);
   connection.setRequestProperty("User-Agent","arinjoo Android/1.9");
   if(connection.getResponseCode()!=200)return;
   XmlPullParser parser=Xml.newPullParser();try(InputStream input=connection.getInputStream()){
    parser.setInput(input,"UTF-8");boolean inItem=false;String title=null,link=null,date=null;
    for(int event=parser.getEventType();event!=XmlPullParser.END_DOCUMENT;event=parser.next()){
     if(event==XmlPullParser.START_TAG && "item".equals(parser.getName()))inItem=true;
     else if(inItem && event==XmlPullParser.START_TAG && "title".equals(parser.getName()))title=parser.nextText().trim();
     else if(inItem && event==XmlPullParser.START_TAG && "link".equals(parser.getName()))link=parser.nextText().trim();
     else if(inItem && event==XmlPullParser.START_TAG && "pubDate".equals(parser.getName()))date=parser.nextText().trim();
     else if(inItem && event==XmlPullParser.END_TAG && "item".equals(parser.getName()))break;
    }
    if(title==null||title.isEmpty()||date==null)return;
    long published=new java.text.SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss Z",java.util.Locale.US).parse(date).getTime();
    long age=System.currentTimeMillis()-published;if(age< -300000 || age>86400000)return;
    if(!enabled(context)||Thread.currentThread().isInterrupted())return;
    NotificationManager manager=(NotificationManager)context.getSystemService(Context.NOTIFICATION_SERVICE);
    if(Build.VERSION.SDK_INT>=26)manager.createNotificationChannel(new NotificationChannel(CHANNEL,"Daily news reminders",NotificationManager.IMPORTANCE_DEFAULT));
    Intent open=new Intent(context,MainActivity.class);
    if(link!=null && link.startsWith("https://")){open=new Intent(context,ReaderActivity.class).putExtra("url",link).putExtra("source","Google News");}
    PendingIntent tap=PendingIntent.getActivity(context,0,open,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
    Notification.Builder builder=Build.VERSION.SDK_INT>=26?new Notification.Builder(context,CHANNEL):new Notification.Builder(context);
    builder.setSmallIcon(R.drawable.ic_news_notification).setContentTitle("Time to read the news").setContentText(title).setStyle(new Notification.BigTextStyle().bigText(title+"\nCatch up on today’s top stories in arinjoo.")).setContentIntent(tap).setAutoCancel(true);
    manager.notify(600,builder.build());
   }
  }catch(Exception ignored){}finally{if(connection!=null)connection.disconnect();}
 }
}
