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
 private final Set<String> allowedLanguages = new HashSet<>(Arrays.asList("en","ml","ta","kn","te","hi"));
 private final Set<String> allowedTopics = new HashSet<>(Arrays.asList("nature","culture","food","crime","finance","world"));
 public class Bridge {
  @JavascriptInterface public void share(String text) { Intent intent = new Intent(Intent.ACTION_SEND); intent.setType("text/plain"); intent.putExtra(Intent.EXTRA_TEXT, text); startActivity(Intent.createChooser(intent, "Share story")); }
  @JavascriptInterface public void openSource(String address, String source) { try { Uri uri=Uri.parse(address); if ("https".equals(uri.getScheme())) { Intent intent = new Intent(MainActivity.this, ReaderActivity.class); intent.putExtra("url",address); intent.putExtra("source",source); startActivity(intent); } } catch (Exception ignored) {} }
  @JavascriptInterface public void fetchNews(String language, String topics, String before, String after, String requestId) {
   if (!allowedLanguages.contains(language) || !requestId.matches("[0-9]+") || !before.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}") || !after.matches("[0-9]{4}-[0-9]{2}-[0-9]{2}")) return;
   StringBuilder query = new StringBuilder();
   if ("world".equals(topics)) query.append("world news");
   else if (topics.isEmpty()) query.append("Kerala news");
   else { for (String topic : topics.split(",")) { if (!allowedTopics.contains(topic)) return; if (query.length()>0) query.append(" OR "); query.append("Kerala ").append(topic); } }
   final String search="("+query+") before:"+before+" after:"+after;
   new Thread(() -> {
    org.json.JSONArray results=new org.json.JSONArray();
    try {
     String lang=language.equals("en")?"en-IN":language;
     String endpoint="https://news.google.com/rss/search?q="+URLEncoder.encode(search,"UTF-8")+"&hl="+lang+"&gl=IN&ceid=IN:"+language;
     results.put(downloadFeed(endpoint));
    } catch(Exception ignored) {}
    // Supplement the latest English window with publisher feeds carrying article images.
    String today=new java.text.SimpleDateFormat("yyyy-MM-dd",java.util.Locale.US).format(new java.util.Date());
    if(language.equals("en") && (topics.isEmpty() || topics.equals("world")) && before.compareTo(today)>0) {
     try { results.put(downloadFeed(topics.equals("world")?"https://feeds.bbci.co.uk/news/world/rss.xml":"https://www.thehindu.com/news/national/kerala/feeder/default.rss")); } catch(Exception ignored) {}
    }
    String error=results.length()==0?JSONObject.quote("Unable to load news. Check your connection and try again."):"null";
    String js="window.receiveNewsBatch("+requestId+","+results.toString()+","+error+")";
    runOnUiThread(() -> web.evaluateJavascript(js,null));
   }).start();
  }
  private String downloadFeed(String endpoint) throws Exception {
   HttpURLConnection connection=(HttpURLConnection)new URL(endpoint).openConnection();
   try {
    connection.setConnectTimeout(12000);connection.setReadTimeout(12000);connection.setRequestProperty("User-Agent","arinjoo Android/1.5");
    if(connection.getResponseCode()!=200)throw new Exception("News source unavailable");
    ByteArrayOutputStream output=new ByteArrayOutputStream();byte[] buffer=new byte[8192];int n;
    try(InputStream input=connection.getInputStream()){while((n=input.read(buffer))!=-1){output.write(buffer,0,n);if(output.size()>1500000)throw new Exception("Feed too large");}}
    return new String(output.toByteArray(),"UTF-8");
   } finally {connection.disconnect();}
  }
 }
 @Override public void onCreate(Bundle state) { super.onCreate(state); web=new WebView(this); web.getSettings().setJavaScriptEnabled(true); web.getSettings().setDomStorageEnabled(true); web.getSettings().setAllowFileAccess(true); web.getSettings().setAllowFileAccessFromFileURLs(false); web.getSettings().setAllowUniversalAccessFromFileURLs(false); web.addJavascriptInterface(new Bridge(),"AndroidShare"); web.setWebViewClient(new WebViewClient(){ @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request){ return true; }}); android.widget.FrameLayout root=new android.widget.FrameLayout(this); root.setBackgroundColor(Color.WHITE); root.addView(web,new android.widget.FrameLayout.LayoutParams(-1,-1)); setContentView(root); applyInsets(root); web.loadUrl("file:///android_asset/index.html"); }
 static void applyInsets(android.view.View view) { if (Build.VERSION.SDK_INT >= 35) { view.setOnApplyWindowInsetsListener((v, insets) -> { android.graphics.Insets bars=insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout()); v.setPadding(bars.left,bars.top,bars.right,bars.bottom); return insets; }); view.requestApplyInsets(); } }
 @Override public void onBackPressed() { web.evaluateJavascript("window.handleBack ? window.handleBack() : false", result -> {if("false".equals(result))finish();}); }
}
