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
import java.net.URLEncoder;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Calendar;
import java.util.Date;
import java.util.List;
import java.util.Locale;
import java.util.TimeZone;

public class MorningNews extends BroadcastReceiver {
 private static final String PREFS="morning_news", ENABLED="enabled", CHANNEL="morning_news", ACTION="com.arikekerala.app.MORNING_NEWS";
 private static final TimeZone KERALA=TimeZone.getTimeZone("Asia/Kolkata");
 static boolean enabled(Context context){return context.getSharedPreferences(PREFS,0).getBoolean(ENABLED,false);}
 static boolean configured(Context context){return context.getSharedPreferences(PREFS,0).contains(ENABLED);}
 static void setEnabled(Context context, boolean value){context.getSharedPreferences(PREFS,0).edit().putBoolean(ENABLED,value).apply();schedule(context);}
 static void setLanguage(Context context,String language){if(language.matches("en|ml|ta|kn|te|hi"))context.getSharedPreferences(PREFS,0).edit().putString("language",language).apply();}
 static void schedule(Context context){
  AlarmManager alarms=(AlarmManager)context.getSystemService(Context.ALARM_SERVICE);
  Intent intent=new Intent(context,MorningNews.class).setAction(ACTION);
  PendingIntent pending=PendingIntent.getBroadcast(context,0,intent,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
  alarms.cancel(pending);
  if(!enabled(context)){((android.app.job.JobScheduler)context.getSystemService(Context.JOB_SCHEDULER_SERVICE)).cancel(600);return;}
  Calendar next=ReminderSchedule.next(Calendar.getInstance());
  alarms.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP,next.getTimeInMillis(),pending);
 }
 @Override public void onReceive(Context context,Intent intent){
  String action=intent.getAction();
  if(!ACTION.equals(action)){schedule(context);return;}
  if(!enabled(context))return;
  schedule(context);
  int hour=Calendar.getInstance(KERALA).get(Calendar.HOUR_OF_DAY);if(!(hour>=6&&hour<9 || hour>=18&&hour<21))return;
  android.app.job.JobInfo job=new android.app.job.JobInfo.Builder(600,new android.content.ComponentName(context,NewsReminderJob.class)).setRequiredNetworkType(android.app.job.JobInfo.NETWORK_TYPE_ANY).build();
  ((android.app.job.JobScheduler)context.getSystemService(Context.JOB_SCHEDULER_SERVICE)).schedule(job);
 }
 static void showHeadline(Context context){
  if(!enabled(context))return;
  if(Build.VERSION.SDK_INT>=33 && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS)!=PackageManager.PERMISSION_GRANTED)return;
  int hour=Calendar.getInstance(KERALA).get(Calendar.HOUR_OF_DAY);
  int slot=hour>=6&&hour<9?6:hour>=18&&hour<21?18:0;
  if(slot==0)return;
  String key=new SimpleDateFormat("yyyy-MM-dd",Locale.US){{setTimeZone(KERALA);}}.format(new Date())+"-"+slot;
  if(key.equals(context.getSharedPreferences(PREFS,0).getString("last_digest","")))return;
  String language=context.getSharedPreferences(PREFS,0).getString("language","en");
  if(!language.matches("en|ml|ta|kn|te|hi"))language="en";
  HttpURLConnection connection=null;
  try{
   String locale=language.equals("en")?"en-IN":language;
   String query=language.equals("ml")?"കേരള വാർത്തകൾ":language.equals("ta")?"கேரளா செய்திகள்":
    language.equals("kn")?"ಕೇರಳ ಸುದ್ದಿ":language.equals("te")?"కేరళ వార్తలు":
    language.equals("hi")?"केरल समाचार":"Kerala news";
   String endpoint="https://news.google.com/rss/search?q="+URLEncoder.encode(query+" when:12h","UTF-8")+"&hl="+locale+"&gl=IN&ceid=IN:"+language;
   connection=(HttpURLConnection)new URL(endpoint).openConnection();connection.setConnectTimeout(10000);connection.setReadTimeout(10000);
   connection.setRequestProperty("User-Agent","arinjoo Android/1.9.4");
   if(connection.getResponseCode()!=200)return;
   List<String> titles=new ArrayList<>();
   XmlPullParser parser=Xml.newPullParser();try(InputStream input=connection.getInputStream()){
    parser.setInput(input,"UTF-8");boolean inItem=false;String title=null,date=null;
    for(int event=parser.getEventType();event!=XmlPullParser.END_DOCUMENT && titles.size()<3;event=parser.next()){
     if(event==XmlPullParser.START_TAG && "item".equals(parser.getName())){inItem=true;title=null;date=null;}
     else if(inItem && event==XmlPullParser.START_TAG && "title".equals(parser.getName()))title=parser.nextText().trim().replaceAll("\\s+"," ");
     else if(inItem && event==XmlPullParser.START_TAG && "pubDate".equals(parser.getName()))date=parser.nextText().trim();
     else if(inItem && event==XmlPullParser.END_TAG && "item".equals(parser.getName())){
      inItem=false;
      if(title!=null&&!title.isEmpty()&&date!=null){
       try{long age=System.currentTimeMillis()-new SimpleDateFormat("EEE, dd MMM yyyy HH:mm:ss Z",Locale.US).parse(date).getTime();
        if(age>=-300000&&age<=12*60*60*1000L&&matchesLanguage(title,language)&&!titles.contains(title))titles.add(title);
       }catch(Exception ignored){}
      }
     }
    }
    if(titles.isEmpty())return;
    if(!enabled(context)||Thread.currentThread().isInterrupted())return;
    NotificationManager manager=(NotificationManager)context.getSystemService(Context.NOTIFICATION_SERVICE);
    if(manager==null)return;
    if(Build.VERSION.SDK_INT>=26)manager.createNotificationChannel(new NotificationChannel(CHANNEL,"Kerala news digests",NotificationManager.IMPORTANCE_DEFAULT));
    Intent open=new Intent(context,MainActivity.class).setFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_CLEAR_TOP);
    PendingIntent tap=PendingIntent.getActivity(context,0,open,PendingIntent.FLAG_UPDATE_CURRENT|PendingIntent.FLAG_IMMUTABLE);
    Notification.Builder builder=Build.VERSION.SDK_INT>=26?new Notification.Builder(context,CHANNEL):new Notification.Builder(context);
    String[] headings=language.equals("ml")?new String[]{"കേരളത്തിലെ പ്രധാന വാർത്തകൾ","രാവിലെ","വൈകിട്ട്"}:
     language.equals("ta")?new String[]{"கேரளாவின் முக்கிய செய்திகள்","காலை","மாலை"}:
     language.equals("kn")?new String[]{"ಕೇರಳದ ಪ್ರಮುಖ ಸುದ್ದಿಗಳು","ಬೆಳಗ್ಗೆ","ಸಂಜೆ"}:
     language.equals("te")?new String[]{"కేరళ ముఖ్య వార్తలు","ఉదయం","సాయంత్రం"}:
     language.equals("hi")?new String[]{"केरल की प्रमुख खबरें","सुबह","शाम"}:
     new String[]{"Kerala top stories","Morning","Evening"};
    builder.setSmallIcon(R.drawable.ic_news_notification).setContentTitle(headings[0]+" · "+headings[slot==6?1:2]).setContentText(titles.get(0)).setStyle(new Notification.BigTextStyle().bigText(String.join("\n",titles))).setContentIntent(tap).setAutoCancel(true);
    manager.notify(slot==6?600:1800,builder.build());
    context.getSharedPreferences(PREFS,0).edit().putString("last_digest",key).apply();
   }
  }catch(Exception ignored){}finally{if(connection!=null)connection.disconnect();}
 }
 private static boolean matchesLanguage(String title,String language){
  if(language.equals("en"))return true;
  int first=language.equals("hi")?0x0900:language.equals("ta")?0x0B80:language.equals("te")?0x0C00:language.equals("kn")?0x0C80:0x0D00;
  for(int i=0;i<title.length();i++){char c=title.charAt(i);if(c>=first&&c<first+0x80)return true;}
  return false;
 }
}
