package com.arikekerala.app;
import android.app.Activity;
import android.os.Bundle;
import android.content.Intent;
import android.content.res.Configuration;
import android.net.Uri;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.WebResourceRequest;
import android.webkit.JavascriptInterface;
import android.Manifest;
import android.accounts.AccountManager;
import android.content.pm.PackageManager;
import android.location.Address;
import android.location.Geocoder;
import android.location.Location;
import android.location.LocationListener;
import android.location.LocationManager;
import android.os.Build;
import android.os.Looper;
import java.util.List;
import java.util.Locale;
import android.view.Gravity;
import android.view.View;
import android.view.WindowInsets;
import android.view.WindowInsetsController;
import android.graphics.Color;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.graphics.Typeface;
import android.provider.MediaStore;
import android.content.ContentValues;
import android.widget.FrameLayout;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.TextView;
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
 private FrameLayout root;
 private View splashView;
 private boolean splashDismissed = false;
 private static final int PICK_PROFILE_PHOTO=4101, TAKE_PROFILE_PHOTO=4102, PICK_GOOGLE_ACCOUNT=4103, REQ_LOCATION_PERMISSION=4104;
 private Uri pendingCameraPhoto;
 private org.json.JSONArray sourceCatalog(){try(InputStream input=getAssets().open("sources.json")){ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buffer=new byte[4096];int n;while((n=input.read(buffer))!=-1)out.write(buffer,0,n);return new org.json.JSONArray(out.toString("UTF-8"));}catch(Exception e){return new org.json.JSONArray();}}
 private final ArticleImages articleImages=new ArticleImages();
 private final Set<String> allowedLanguages = new HashSet<>(Arrays.asList("en","ml","ta","kn","te","hi"));
 private final Set<String> allowedTopics = new HashSet<>(Arrays.asList("nature","culture","food","crime","finance","world"));
 public class Bridge {
  @JavascriptInterface public String getSourceCatalog(){return sourceCatalog().toString();}
  @JavascriptInterface public boolean isSystemDark(){return isSystemDarkMode();}
  @JavascriptInterface public void setThemeMode(String mode){if(!"system".equals(mode)&&!"light".equals(mode)&&!"dark".equals(mode))return;getSharedPreferences("arinjoo_prefs",MODE_PRIVATE).edit().putString("theme",mode).apply();runOnUiThread(()->applyThemeChrome());}
  @JavascriptInterface public void onAppReady(){runOnUiThread(()->dismissSplash());}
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
  @JavascriptInterface public void chooseProfilePhoto(){runOnUiThread(()->openProfileGallery());}
  @JavascriptInterface public void takeProfilePhoto(){runOnUiThread(()->openProfileCamera());}
  @JavascriptInterface public void signInWithGoogle(){runOnUiThread(()->openGoogleAccountPicker());}
  @JavascriptInterface public void requestLocationPermission(){runOnUiThread(()->askOrResolveLocation());}
  @JavascriptInterface public void refreshLocationIfPermitted(){runOnUiThread(()->{if(hasLocationPermission())resolveUserLocation();});}
  @JavascriptInterface public void fetchLocalNews(String language, String city, String region, String requestId){
   if(!allowedLanguages.contains(language)||!requestId.matches("[0-9]+")||city==null)return;
   final String cleanCity=city.trim().replaceAll("[\"<>]","");
   final String cleanRegion=region==null?"":region.trim().replaceAll("[\"<>]","");
   if(cleanCity.isEmpty()||cleanCity.length()>80)return;
   new Thread(()->{
    java.util.List<String> endpoints=new java.util.ArrayList<>();
    String lang=language.equals("en")?"en-IN":language;
    String suffix="&hl="+lang+"&gl=IN&ceid=IN:"+language;
    try{
     String after=new java.text.SimpleDateFormat("yyyy-MM-dd",Locale.US).format(new java.util.Date(System.currentTimeMillis()-14L*86400000L));
     endpoints.add("https://news.google.com/rss/search?q="+URLEncoder.encode("\""+cleanCity+"\" after:"+after,"UTF-8")+suffix);
     if(!cleanRegion.isEmpty()&&!cleanRegion.equalsIgnoreCase(cleanCity)){
      endpoints.add("https://news.google.com/rss/search?q="+URLEncoder.encode("\""+cleanCity+"\" \""+cleanRegion+"\" after:"+after,"UTF-8")+suffix);
     }
    }catch(Exception ignored){}
    org.json.JSONArray xmls=new org.json.JSONArray();
    java.util.concurrent.ExecutorService pool=java.util.concurrent.Executors.newFixedThreadPool(2);
    java.util.List<java.util.concurrent.Future<String>> futures=new java.util.ArrayList<>();
    for(String endpoint:endpoints)futures.add(pool.submit(()->downloadFeed(endpoint)));
    long deadline=System.currentTimeMillis()+15000;
    for(java.util.concurrent.Future<String> future:futures){
     try{String xml=future.get(Math.max(1,deadline-System.currentTimeMillis()),java.util.concurrent.TimeUnit.MILLISECONDS);if(xml!=null&&!xml.isEmpty())xmls.put(xml);}catch(Exception ignored){future.cancel(true);}
    }
    pool.shutdownNow();
    String js="window.receiveLocalNewsBatch && window.receiveLocalNewsBatch("+requestId+","+xmls.toString()+")";
    runOnUiThread(()->web.evaluateJavascript(js,null));
   }).start();
  }
  @JavascriptInterface public void openExternalLink(String address){try{Uri uri=Uri.parse(address);if("https".equals(uri.getScheme())&&"github.com".equals(uri.getHost()))startActivity(new Intent(Intent.ACTION_VIEW,uri));}catch(Exception ignored){}}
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
 private void openProfileGallery(){try{Intent picker=new Intent(Intent.ACTION_OPEN_DOCUMENT);picker.setType("image/*");picker.addCategory(Intent.CATEGORY_OPENABLE);startActivityForResult(picker,PICK_PROFILE_PHOTO);}catch(Exception e){profilePhotoFailed();}}
 private void openProfileCamera(){
  Intent camera=new Intent(MediaStore.ACTION_IMAGE_CAPTURE);
  if(camera.resolveActivity(getPackageManager())==null){profilePhotoFailed();return;}
  pendingCameraPhoto=null;
  if(Build.VERSION.SDK_INT>=29){
   try{ContentValues values=new ContentValues();values.put(MediaStore.Images.Media.DISPLAY_NAME,"arinjoo-profile-"+System.currentTimeMillis()+".jpg");values.put(MediaStore.Images.Media.MIME_TYPE,"image/jpeg");values.put(MediaStore.Images.Media.RELATIVE_PATH,"Pictures/arinjoo");values.put(MediaStore.Images.Media.IS_PENDING,1);pendingCameraPhoto=getContentResolver().insert(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,values);}catch(Exception ignored){}
  }
  if(pendingCameraPhoto!=null){int flags=Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_WRITE_URI_PERMISSION;camera.putExtra(MediaStore.EXTRA_OUTPUT,pendingCameraPhoto);camera.addFlags(flags);for(android.content.pm.ResolveInfo info:getPackageManager().queryIntentActivities(camera,0)){try{grantUriPermission(info.activityInfo.packageName,pendingCameraPhoto,flags);}catch(Exception ignored){}}}
  try{startActivityForResult(camera,TAKE_PROFILE_PHOTO);}catch(Exception e){removePendingCameraPhoto();profilePhotoFailed();}
 }
 private void profilePhotoFailed(){if(web!=null)web.evaluateJavascript("window.profilePhotoError && window.profilePhotoError()",null);}
 private void removePendingCameraPhoto(){if(pendingCameraPhoto!=null){try{getContentResolver().delete(pendingCameraPhoto,null,null);}catch(Exception ignored){}pendingCameraPhoto=null;}}
 private void importProfilePhoto(Uri uri){
  try{
   BitmapFactory.Options bounds=new BitmapFactory.Options();bounds.inJustDecodeBounds=true;
   try(InputStream input=getContentResolver().openInputStream(uri)){BitmapFactory.decodeStream(input,null,bounds);}
   if(bounds.outWidth<=0||bounds.outHeight<=0){profilePhotoFailed();return;}
   int sample=1;while(Math.max(bounds.outWidth/sample,bounds.outHeight/sample)>1024)sample*=2;
   BitmapFactory.Options options=new BitmapFactory.Options();options.inSampleSize=sample;
   Bitmap bitmap;try(InputStream input=getContentResolver().openInputStream(uri)){bitmap=BitmapFactory.decodeStream(input,null,options);}
   if(bitmap==null){profilePhotoFailed();return;}
   sendProfilePhoto(bitmap);
   if(uri.equals(pendingCameraPhoto)&&Build.VERSION.SDK_INT>=29){ContentValues values=new ContentValues();values.put(MediaStore.Images.Media.IS_PENDING,0);getContentResolver().update(uri,values,null,null);}
  }catch(Exception e){profilePhotoFailed();if(uri.equals(pendingCameraPhoto))removePendingCameraPhoto();}
  finally{if(uri.equals(pendingCameraPhoto))pendingCameraPhoto=null;}
 }
 private void sendProfilePhoto(Bitmap original){
  try{
   int max=Math.max(original.getWidth(),original.getHeight());Bitmap bitmap=original;
   if(max>512){float ratio=512f/max;bitmap=Bitmap.createScaledBitmap(original,Math.max(1,Math.round(original.getWidth()*ratio)),Math.max(1,Math.round(original.getHeight()*ratio)),true);}
   ByteArrayOutputStream bytes=new ByteArrayOutputStream();bitmap.compress(Bitmap.CompressFormat.JPEG,84,bytes);
   if(bitmap!=original)bitmap.recycle();original.recycle();
   String photo="data:image/jpeg;base64,"+android.util.Base64.encodeToString(bytes.toByteArray(),android.util.Base64.NO_WRAP);
   web.evaluateJavascript("window.receiveProfilePhoto && window.receiveProfilePhoto("+JSONObject.quote(photo)+")",null);
  }catch(Exception e){try{original.recycle();}catch(Exception ignored){}profilePhotoFailed();}
 }
 @Override protected void onActivityResult(int requestCode,int resultCode,Intent data){
  super.onActivityResult(requestCode,resultCode,data);
  if(requestCode==PICK_GOOGLE_ACCOUNT){
   if(resultCode==RESULT_OK&&data!=null){
    String accountName=data.getStringExtra(AccountManager.KEY_ACCOUNT_NAME);
    if(accountName!=null&&!accountName.trim().isEmpty()){
     String js="window.receiveGoogleAccount && window.receiveGoogleAccount("+JSONObject.quote(accountName.trim())+")";
     if(web!=null)web.evaluateJavascript(js,null);
    }
   }
   return;
  }
  if(requestCode==PICK_PROFILE_PHOTO){if(resultCode==RESULT_OK&&data!=null&&data.getData()!=null)importProfilePhoto(data.getData());return;}
  if(requestCode==TAKE_PROFILE_PHOTO){
   if(resultCode==RESULT_OK){if(pendingCameraPhoto!=null)importProfilePhoto(pendingCameraPhoto);else if(data!=null&&data.getExtras()!=null&&data.getExtras().get("data") instanceof Bitmap)sendProfilePhoto((Bitmap)data.getExtras().get("data"));else profilePhotoFailed();}
   else removePendingCameraPhoto();
  }
 }
 @Override public void onRequestPermissionsResult(int requestCode,String[] permissions,int[] grantResults){
  super.onRequestPermissionsResult(requestCode,permissions,grantResults);
  if(requestCode==REQ_LOCATION_PERMISSION){
   if(hasLocationPermission())resolveUserLocation();
   else notifyLocationResult("","","","denied");
  }
 }
 private boolean hasLocationPermission(){
  return checkSelfPermission(Manifest.permission.ACCESS_COARSE_LOCATION)==PackageManager.PERMISSION_GRANTED
   || checkSelfPermission(Manifest.permission.ACCESS_FINE_LOCATION)==PackageManager.PERMISSION_GRANTED;
 }
 private void openGoogleAccountPicker(){
  try{
   Intent intent=AccountManager.newChooseAccountIntent(null,null,new String[]{"com.google"},null,null,null,null);
   if(intent.resolveActivity(getPackageManager())!=null)startActivityForResult(intent,PICK_GOOGLE_ACCOUNT);
   else if(web!=null)web.evaluateJavascript("window.receiveGoogleAccountError && window.receiveGoogleAccountError(\"unavailable\")",null);
  }catch(Exception e){
   if(web!=null)web.evaluateJavascript("window.receiveGoogleAccountError && window.receiveGoogleAccountError(\"unavailable\")",null);
  }
 }
 private void askOrResolveLocation(){
  if(hasLocationPermission())resolveUserLocation();
  else requestPermissions(new String[]{Manifest.permission.ACCESS_COARSE_LOCATION,Manifest.permission.ACCESS_FINE_LOCATION},REQ_LOCATION_PERMISSION);
 }
 @SuppressWarnings("MissingPermission")
 private void resolveUserLocation(){
  if(!hasLocationPermission()){notifyLocationResult("","","","denied");return;}
  try{
   LocationManager lm=(LocationManager)getSystemService(LOCATION_SERVICE);
   if(lm==null){notifyLocationResult("","","","unavailable");return;}
   Location best=null;
   for(String provider:new String[]{LocationManager.NETWORK_PROVIDER,LocationManager.GPS_PROVIDER,LocationManager.PASSIVE_PROVIDER}){
    try{
     Location loc=lm.getLastKnownLocation(provider);
     if(loc!=null&&(best==null||loc.getTime()>best.getTime()))best=loc;
    }catch(Exception ignored){}
   }
   if(best!=null&&(System.currentTimeMillis()-best.getTime())<3600000L){
    reverseGeocodeAndNotify(best.getLatitude(),best.getLongitude());
    return;
   }
   String activeProvider=lm.isProviderEnabled(LocationManager.NETWORK_PROVIDER)?LocationManager.NETWORK_PROVIDER:(lm.isProviderEnabled(LocationManager.GPS_PROVIDER)?LocationManager.GPS_PROVIDER:null);
   if(activeProvider==null){
    if(best!=null)reverseGeocodeAndNotify(best.getLatitude(),best.getLongitude());
    else notifyLocationResult("","","","unavailable");
    return;
   }
   final Location fallbackBest=best;
   if(android.os.Build.VERSION.SDK_INT>=30){
    lm.getCurrentLocation(activeProvider,null,getMainExecutor(),loc->{
     if(loc!=null)reverseGeocodeAndNotify(loc.getLatitude(),loc.getLongitude());
     else if(fallbackBest!=null)reverseGeocodeAndNotify(fallbackBest.getLatitude(),fallbackBest.getLongitude());
     else notifyLocationResult("","","","unavailable");
    });
   }else{
    final boolean[] done={false};
    final LocationListener listener=new LocationListener(){
     @Override public void onLocationChanged(Location loc){if(done[0])return;done[0]=true;try{lm.removeUpdates(this);}catch(Exception ignored){}reverseGeocodeAndNotify(loc.getLatitude(),loc.getLongitude());}
     @Override public void onStatusChanged(String p,int s,Bundle e){}
     @Override public void onProviderEnabled(String p){}
     @Override public void onProviderDisabled(String p){}
    };
    lm.requestSingleUpdate(activeProvider,listener,Looper.getMainLooper());
    new android.os.Handler(Looper.getMainLooper()).postDelayed(()->{
     if(done[0])return;done[0]=true;
     try{lm.removeUpdates(listener);}catch(Exception ignored){}
     if(fallbackBest!=null)reverseGeocodeAndNotify(fallbackBest.getLatitude(),fallbackBest.getLongitude());
     else notifyLocationResult("","","","unavailable");
    },6000);
   }
  }catch(Exception e){notifyLocationResult("","","","unavailable");}
 }
 private void reverseGeocodeAndNotify(double lat,double lon){
  new Thread(()->{
   String city="",region="",country="";
   try{
    if(Geocoder.isPresent()){
     Geocoder geocoder=new Geocoder(MainActivity.this,Locale.ENGLISH);
     List<Address> list=geocoder.getFromLocation(lat,lon,1);
     if(list!=null&&!list.isEmpty()){
      Address a=list.get(0);
      if(a.getLocality()!=null)city=a.getLocality();
      else if(a.getSubAdminArea()!=null)city=a.getSubAdminArea();
      if(a.getAdminArea()!=null)region=a.getAdminArea();
      if(a.getCountryName()!=null)country=a.getCountryName();
     }
    }
   }catch(Exception ignored){}
   if(city.isEmpty()){
    HttpURLConnection conn=null;
    try{
     String url="https://api.bigdatacloud.net/data/reverse-geocode-client?latitude="+lat+"&longitude="+lon+"&localityLanguage=en";
     conn=(HttpURLConnection)new URL(url).openConnection();
     conn.setConnectTimeout(8000);conn.setReadTimeout(8000);
     if(conn.getResponseCode()==200){
      ByteArrayOutputStream out=new ByteArrayOutputStream();byte[] buf=new byte[4096];int n;
      try(InputStream in=conn.getInputStream()){while((n=in.read(buf))!=-1)out.write(buf,0,n);}
      JSONObject json=new JSONObject(out.toString("UTF-8"));
      city=json.optString("city","");
      if(city.isEmpty())city=json.optString("locality","");
      if(region.isEmpty())region=json.optString("principalSubdivision","");
      if(country.isEmpty())country=json.optString("countryName","");
     }
    }catch(Exception ignored){}
    finally{if(conn!=null)conn.disconnect();}
   }
   notifyLocationResult(city,region,country,city.isEmpty()?"unavailable":"granted");
  }).start();
 }
 private void notifyLocationResult(String city,String region,String country,String status){
  String js="window.receiveUserLocation && window.receiveUserLocation("+JSONObject.quote(city==null?"":city)+","+JSONObject.quote(region==null?"":region)+","+JSONObject.quote(country==null?"":country)+","+JSONObject.quote(status)+")";
  if(web!=null)runOnUiThread(()->web.evaluateJavascript(js,null));
 }
 @Override public void onCreate(Bundle state) { super.onCreate(state); org.json.JSONArray publishers=sourceCatalog();for(int i=0;i<publishers.length();i++){JSONObject publisher=publishers.optJSONObject(i);if(publisher!=null)articleImages.addPublisher(publisher.optString("domain"));}articleImages.addPublisher("bbc.co.uk"); web=new WebView(this); web.getSettings().setJavaScriptEnabled(true); web.getSettings().setDomStorageEnabled(true); web.getSettings().setAllowFileAccess(true); web.getSettings().setAllowFileAccessFromFileURLs(false); web.getSettings().setAllowUniversalAccessFromFileURLs(false); web.addJavascriptInterface(new Bridge(),"AndroidShare"); web.setWebViewClient(new WebViewClient(){ @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request){ return true; } @Override public void onPageFinished(WebView view, String url){ view.postDelayed(() -> dismissSplash(), 350); }}); root=new FrameLayout(this);root.addView(web,new FrameLayout.LayoutParams(-1,-1));splashView=createSplashView();root.addView(splashView,new FrameLayout.LayoutParams(-1,-1));applyThemeChrome();setContentView(root);applyInsets(root); web.loadUrl("file:///android_asset/index.html"); }
 private boolean isSystemDarkMode(){return (getResources().getConfiguration().uiMode & Configuration.UI_MODE_NIGHT_MASK) == Configuration.UI_MODE_NIGHT_YES;}
 private String savedThemeMode(){return getSharedPreferences("arinjoo_prefs",MODE_PRIVATE).getString("theme","system");}
 private boolean isEffectiveDark(){String mode=savedThemeMode();return "dark".equals(mode)||(!"light".equals(mode)&&isSystemDarkMode());}
 private void applyThemeChrome(){
  boolean dark=isEffectiveDark();
  int bg=dark?Color.BLACK:Color.WHITE;
  if(root!=null)root.setBackgroundColor(bg);
  if(web!=null)web.setBackgroundColor(bg);
  getWindow().setStatusBarColor(bg);
  getWindow().setNavigationBarColor(bg);
  if(Build.VERSION.SDK_INT>=30){
   WindowInsetsController controller=getWindow().getInsetsController();
   if(controller!=null){int mask=WindowInsetsController.APPEARANCE_LIGHT_STATUS_BARS|WindowInsetsController.APPEARANCE_LIGHT_NAVIGATION_BARS;controller.setSystemBarsAppearance(dark?0:mask,mask);}
  }else{
   View decor=getWindow().getDecorView();
   int flags=decor.getSystemUiVisibility();
   int lightFlags=View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|(Build.VERSION.SDK_INT>=26?View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR:0);
   decor.setSystemUiVisibility(dark?(flags&~lightFlags):(flags|lightFlags));
  }
 }
 private View createSplashView(){
  boolean dark=isEffectiveDark();
  int bg=dark?Color.BLACK:Color.WHITE;
  int fg=dark?Color.WHITE:Color.parseColor("#18222B");
  LinearLayout overlay=new LinearLayout(this);overlay.setOrientation(LinearLayout.HORIZONTAL);overlay.setGravity(Gravity.CENTER);overlay.setBackgroundColor(bg);overlay.setClickable(true);
  float d=getResources().getDisplayMetrics().density;
  ImageView logo=new ImageView(this);
  try(InputStream in=getAssets().open("assets/home-logo.png")){Bitmap bmp=BitmapFactory.decodeStream(in);if(bmp!=null)logo.setImageBitmap(bmp);else logo.setImageResource(R.drawable.megaphone);}catch(Exception e){logo.setImageResource(R.drawable.megaphone);}
  int logoSize=Math.round(48*d);
  LinearLayout.LayoutParams logoLp=new LinearLayout.LayoutParams(logoSize,logoSize);
  logoLp.setMarginEnd(Math.round(11*d));
  overlay.addView(logo,logoLp);
  TextView wordmark=new TextView(this);wordmark.setText("arinjoo");wordmark.setTextColor(fg);wordmark.setTextSize(34f);wordmark.setTypeface(Typeface.create(Typeface.DEFAULT,Typeface.BOLD));wordmark.setLetterSpacing(-0.04f);
  overlay.addView(wordmark);
  return overlay;
 }
 private void dismissSplash(){
  if(splashDismissed||splashView==null)return;
  splashDismissed=true;
  splashView.animate().alpha(0f).setDuration(180).withEndAction(()->{if(root!=null&&splashView!=null){root.removeView(splashView);splashView=null;}}).start();
 }
 @Override public void onConfigurationChanged(Configuration newConfig){super.onConfigurationChanged(newConfig);applyThemeChrome();if(web!=null)web.evaluateJavascript("window.onSystemThemeChanged && window.onSystemThemeChanged()",null);}
 static void applyInsets(android.view.View view) { if (Build.VERSION.SDK_INT >= 35) { view.setOnApplyWindowInsetsListener((v, insets) -> { android.graphics.Insets bars=insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout() | WindowInsets.Type.ime()); v.setPadding(bars.left,bars.top,bars.right,bars.bottom); return insets; }); view.requestApplyInsets(); } }
 @Override public void onDestroy(){articleImages.close();web.destroy();super.onDestroy();}
 @Override public void onBackPressed() { web.evaluateJavascript("window.handleBack ? window.handleBack() : false", result -> {if("false".equals(result))finish();}); }
}
