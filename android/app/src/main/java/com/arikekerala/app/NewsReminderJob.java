package com.arikekerala.app;

import android.app.job.JobParameters;
import android.app.job.JobService;

/** Fetch a current headline with network access while Android keeps the job alive. */
public class NewsReminderJob extends JobService {
 private Thread worker;
 @Override public boolean onStartJob(JobParameters params){
  worker=new Thread(()->{try{MorningNews.showHeadline(this);}finally{jobFinished(params,false);}});
  worker.start();return true;
 }
 @Override public boolean onStopJob(JobParameters params){if(worker!=null)worker.interrupt();return false;}
}
