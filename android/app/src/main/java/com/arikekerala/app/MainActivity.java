package com.arikekerala.app;
import android.app.Activity;
import android.os.Bundle;
import android.content.Intent;
import android.net.Uri;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.WebResourceRequest;
import android.webkit.JavascriptInterface;
import android.os.Build;
import android.view.WindowInsets;
import android.graphics.Color;
import org.json.JSONObject;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.Arrays;
import java.util.HashSet;
import java.util.Set;

public class MainActivity extends Activity {
 private WebView web;
 private org.json.JSONArray sourceCatalog(){try(InputStream input=getAssets().open("sources.json")){ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buffer=new byte[4096];int n;while((n=input.read(buffer))!=-1)out.write(buffer,0,n);return new org.json.JSONArray(out.toString("UTF-8"));}catch(Exception e){return new org.json.JSONArray();}}
 private final ArticleImages articleImages=new ArticleImages();
 private final Set<String> allowedLanguages = new HashSet<>(Arrays.asList("en","ml","ta","kn","te","hi"));
 private final Set<String> allowedTopics = new HashSet<>(Arrays.asList("nature","culture","food","crime","finance","world"));
 public class Bridge {
  @JavascriptInterface public boolean morningNewsEnabled(){return MorningNews.enabled(MainActivity.this);}
  @JavascriptInterface public void setMorningNewsEnabled(boolean enabled){runOnUiThread(()->{if(enabled && Build.VERSION.SDK_INT>=33 && checkSelfPermission(android.Manifest.permission.POST_NOTIFICATIONS)!=android.content.pm.PackageManager.PERMISSION_GRANTED){requestPermissions(new String[]{android.Manifest.permission.POST_NOTIFICATIONS},600);return;}MorningNews.setEnabled(MainActivity.this,enabled);});}
  @JavascriptInterface public String getSourceCatalog(){return sourceCatalog().toString();}
  @JavascriptInterface public void requestImage(String address){articleImages.request(address,image->runOnUiThread(()->web.evaluateJavascript("window.receiveArticleImage("+JSONObject.quote(address)+","+JSONObject.quote(image)+")",null)));}
  @JavascriptInterface public void share(String text) { Intent intent = new Intent(Intent.ACTION_SEND); intent.setType("text/plain"); intent.putExtra(Intent.EXTRA_TEXT, text); startActivity(Intent.createChooser(intent, "Share story")); }
  @JavascriptInterface public String getShareTargets() {
   org.json.JSONArray apps=new org.json.JSONArray();java.util.Set<String> seen=new java.util.HashSet<>();
   Intent intent=new Intent(Intent.ACTION_SEND);intent.setType("text/plain");
   for(android.content.pm.ResolveInfo info:getPackageManager().queryIntentActivities(intent,0)){
    String pkg=info.activityInfo.packageName;if(!seen.add(pkg)||pkg.equals(getPackageName()))continue;
    try{JSONObject app=new JSONObject();app.put("package",pkg);app.put("name",info.loadLabel(getPackageManager()).toString());if(apps.length()<12){android.graphics.drawable.Drawable drawable=info.loadIcon(getPackageManager());android.graphics.Bitmap bitmap=android.graphics.Bitmap.createBitmap(96,96,android.graphics.Bitmap.Config.ARGB_8888);drawable.setBounds(0,0,96,96);drawable.draw(new android.graphics.Canvas(bitmap));java.io.ByteArrayOutputStream png=new java.io.ByteArrayOutputStream();bitmap.compress(android.graphics.Bitmap.CompressFormat.PNG,100,png);app.put("icon","data:image/png;base64,"+android.util.Base64.encodeToString(png.toByteArray(),android.util.Base64.NO_WRAP));bitmap.recycle();}apps.put(app);}catch(Exception ignored){}
   }return apps.toString();
  }
  @JavascriptInterface public void shareTo(String pkg,String text){runOnUiThread(()->{try{Intent intent=new Intent(Intent.ACTION_SEND);intent.setType("text/plain");intent.putExtra(Intent.EXTRA_TEXT,text);intent.setPackage(pkg);startActivity(intent);}catch(Exception e){android.widget.Toast.makeText(MainActivity.this,"App unavailable. Try More.",android.widget.Toast.LENGTH_SHORT).show();}});}
  @JavascriptInterface public void copyText(String text){runOnUiThread(()->{android.content.ClipboardManager clipboard=(android.content.ClipboardManager)getSystemService(CLIPBOARD_SERVICE);clipboard.setPrimaryClip(android.content.ClipData.newPlainText("News link",text));});}
  @JavascriptInterface public void openSource(String address, String source) { try { Uri uri=Uri.parse(address); if ("https".equals(uri.getScheme())) { Intent intent = new Intent(MainActivity.this, ReaderActivity.class); intent.putExtra("url",address); intent.putExtra("source",source); startActivity(intent); } } catch (Exception ignored) {} }
  @JavascriptInterface public void fetchNews(String language, String topics, String before, String after, String requestId) {
   if (!allowedLanguages.contains(language) || !requestId.matches("[0-9]+") || !before.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}") || !after.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")) return;
   StringBuilder query = new StringBuilder();
   if(topics.startsWith("source:") && topics.substring(7).matches("[a-zA-Z0-9.-]{3,100}")) query.append("site:").append(topics.substring(7));
   else if ("world".equals(topics)) query.append("world news");
   else if (topics.isEmpty()) query.append("Kerala news");
   else { for (String topic : topics.split(",")) { if (!allowedTopics.contains(topic)) return; if (query.length()>0) query.append(" OR "); query.append("Kerala ").append(topic); } }
   final String baseQuery=query.toString();
   new Thread(() -> {
    org.json.JSONArray results=new org.json.JSONArray();java.util.List<String> endpoints=new java.util.ArrayList<>();
    String dateFilter=" before:"+before+" after:"+after;
    String lang=language.equals("en")?"en-IN":language;
    String suffix="&hl="+lang+"&gl=IN&ceid=IN:"+language;
    try {
     if(topics.startsWith("source:")){
      if(language.equals("en"))switch(topics.substring(7)){
       case "bbc.com": endpoints.add("https://feeds.bbci.co.uk/news/rss.xml"); break;
       case "theguardian.com": endpoints.add("https://www.theguardian.com/world/rss"); break;
       case "ndtv.com": endpoints.add("https://feeds.feedburner.com/ndtvnews-top-stories"); break;
       case "thehindu.com": endpoints.add("https://www.thehindu.com/news/feeder/default.rss"); break;
       case "mathrubhumi.com": endpoints.add("https://english.mathrubhumi.com/rss/news"); break;
       case "onmanorama.com": endpoints.add("https://www.onmanorama.com/news/kerala.feeds.rss.xml"); break;
       case "indianexpress.com": endpoints.add("https://indianexpress.com/section/india/feed/"); break;
       case "nytimes.com": endpoints.add("https://rss.nytimes.com/services/xml/rss/nyt/World.xml"); break;
      }
      endpoints.add("https://news.google.com/rss/search?q="+URLEncoder.encode("site:"+topics.substring(7)+dateFilter,"UTF-8")+suffix);
     }
     else {
      endpoints.add("https://news.google.com/rss/search?q="+URLEncoder.encode("("+baseQuery+")"+dateFilter,"UTF-8")+suffix);
      org.json.JSONArray catalog=sourceCatalog();
      for(int offset=0;offset<catalog.length();offset+=10){StringBuilder sites=new StringBuilder();for(int i=offset;i<Math.min(offset+10,catalog.length());i++){if(sites.length()>0)sites.append(" OR ");sites.append("site:").append(catalog.getJSONObject(i).getString("domain"));}endpoints.add("https://news.google.com/rss/search?q="+URLEncoder.encode("("+baseQuery+") ("+sites+")"+dateFilter,"UTF-8")+suffix);}
      String today=new java.text.SimpleDateFormat("yyyy-MM-dd",java.util.Locale.US).format(new java.util.Date());
      if(language.equals("en")&&(topics.isEmpty()||topics.equals("world"))&&before.compareTo(today)>0){if(topics.equals("world")){endpoints.add("https://rss.nytimes.com/services/xml/rss/nyt/World.xml");endpoints.add("https://feeds.bbci.co.uk/news/world/rss.xml");endpoints.add("https://www.theguardian.com/world/rss");}else{endpoints.add("https://www.onmanorama.com/news/kerala.feeds.rss.xml");endpoints.add("https://english.mathrubhumi.com/rss/news");endpoints.add("https://www.thehindu.com/news/national/kerala/feeder/default.rss");endpoints.add("https://feeds.feedburner.com/ndtvnews-top-stories");}}
     }
    }catch(Exception ignored){}
    java.util.concurrent.ExecutorService pool=java.util.concurrent.Executors.newFixedThreadPool(4);
    java.util.List<java.util.concurrent.Future<String>> futures=new java.util.ArrayList<>();
    for(String endpoint:endpoints)futures.add(pool.submit(()->downloadFeed(endpoint)));
    long deadline=System.currentTimeMillis()+26000;
    for(java.util.concurrent.Future<String> future:futures){try{String xml=future.get(Math.max(1,deadline-System.currentTimeMillis()),java.util.concurrent.TimeUnit.MILLISECONDS);results.put(Boolean.TRUE);String chunk="window.receiveNewsChunk("+requestId+","+JSONObject.quote(xml)+")";runOnUiThread(()->web.evaluateJavascript(chunk,null));}catch(Exception ignored){future.cancel(true);}}
    pool.shutdownNow();
    String error=results.length()==0?JSONObject.quote("Unable to load news. Check your connection and try again."):"null";
    String js="window.receiveNewsBatch("+requestId+",[],"+error+")";
    runOnUiThread(() -> web.evaluateJavascript(js,null));
   }).start();
  }
  private String downloadFeed(String endpoint) throws Exception {
   HttpURLConnection connection=(HttpURLConnection)new URL(endpoint).openConnection();
   try {
    connection.setConnectTimeout(12000);connection.setReadTimeout(12000);connection.setRequestProperty("User-Agent","arinjoo Android/1.7");
    if(connection.getResponseCode()!=200)throw new Exception("News source unavailable");
    ByteArrayOutputStream output=new ByteArrayOutputStream();byte[] buffer=new byte[8192];int n;
    try(InputStream input=connection.getInputStream()){while((n=input.read(buffer))!=-1){output.write(buffer,0,n);if(output.size()>700000)throw new Exception("Feed too large");}}
    return new String(output.toByteArray(),"UTF-8");
   } finally {connection.disconnect();}
  }
  @JavascriptInterface public void fetchNewsLegacy(String language, String topics, String requestId) {
   if (!allowedLanguages.contains(language) || !requestId.matches("[0-9]+")) return;
   StringBuilder query = new StringBuilder();
   if ("world".equals(topics)) query.append("world news");
   else if (topics.isEmpty()) query.append("Kerala news");
   else { for (String topic : topics.split(",")) { if (!allowedTopics.contains(topic)) return; if (query.length()>0) query.append(" OR "); query.append("Kerala ").append(topic); } }
   new Thread(() -> {
    HttpURLConnection connection=null;
    try {
     String lang = language.equals("en") ? "en-IN" : language;
     String endpoint="https://news.google.com/rss/search?q="+URLEncoder.encode(query.toString(), "UTF-8")+"&hl="+lang+"&gl=IN&ceid=IN:"+language;
     connection=(HttpURLConnection)new URL(endpoint).openConnection(); connection.setConnectTimeout(12000); connection.setReadTimeout(12000); connection.setRequestProperty("User-Agent","Arike Android/1.2");
     if(connection.getResponseCode()!=200) throw new Exception("News source unavailable");
     ByteArrayOutputStream output=new ByteArrayOutputStream(); byte[] buffer=new byte[8192]; int n; try(InputStream input=connection.getInputStream()){while((n=input.read(buffer))!=-1){output.write(buffer,0,n);if(output.size()>1500000)throw new Exception("Feed too large");}}
     String xml=new String(output.toByteArray(),"UTF-8");
     String js="window.receiveNews("+requestId+","+JSONObject.quote(xml)+",null)"; runOnUiThread(() -> web.evaluateJavascript(js,null));
    } catch(Exception e) { String js="window.receiveNews("+requestId+",null,"+JSONObject.quote("Unable to load news. Check your connection and try again.")+")"; runOnUiThread(() -> web.evaluateJavascript(js,null)); }
    finally { if(connection!=null)connection.disconnect(); }
   }).start();
  }
 }
 @Override public void onCreate(Bundle state) { super.onCreate(state); MorningNews.schedule(this); org.json.JSONArray publishers=sourceCatalog();for(int i=0;i<publishers.length();i++){JSONObject publisher=publishers.optJSONObject(i);if(publisher!=null)articleImages.addPublisher(publisher.optString("domain"));}articleImages.addPublisher("bbc.co.uk"); web=new WebView(this); web.getSettings().setJavaScriptEnabled(true); web.getSettings().setDomStorageEnabled(true); web.getSettings().setAllowFileAccess(true); web.getSettings().setAllowFileAccessFromFileURLs(false); web.getSettings().setAllowUniversalAccessFromFileURLs(false); web.addJavascriptInterface(new Bridge(),"AndroidShare"); web.setWebViewClient(new WebViewClient(){ @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request){ return true; }}); android.widget.FrameLayout root=new android.widget.FrameLayout(this);root.setBackgroundColor(Color.WHITE);root.addView(web,new android.widget.FrameLayout.LayoutParams(-1,-1));setContentView(root);applyInsets(root); web.loadUrl("file:///android_asset/index.html"); }
 @Override public void onRequestPermissionsResult(int requestCode,String[] permissions,int[] results){super.onRequestPermissionsResult(requestCode,permissions,results);if(requestCode==600){MorningNews.setEnabled(this,results.length>0&&results[0]==android.content.pm.PackageManager.PERMISSION_GRANTED);web.evaluateJavascript("window.dispatchEvent(new Event(\"morningNewsPermissionChanged\"))",null);}}
 static void applyInsets(android.view.View view) { if (Build.VERSION.SDK_INT >= 35) { view.setOnApplyWindowInsetsListener((v, insets) -> { android.graphics.Insets bars=insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime()); v.setPadding(bars.left,bars.top,bars.right,bars.bottom); return insets; }); view.requestApplyInsets(); } }
 @Override public void onDestroy(){articleImages.close();web.destroy();super.onDestroy();}
 @Override public void onBackPressed() { web.evaluateJavascript("window.handleBack ? window.handleBack() : false", result -> {if("false".equals(result))finish();}); }
}
