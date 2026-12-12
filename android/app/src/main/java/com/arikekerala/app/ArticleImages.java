package com.arikekerala.app;
import android.net.Uri;
import android.text.Html;
import java.net.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import java.util.regex.*;

/** Bounded, publisher-only image metadata lookup; never executes publisher scripts. */
final class ArticleImages {
 interface Result {void accept(String image);}
 private final ExecutorService pool=new ThreadPoolExecutor(2,2,0L,TimeUnit.MILLISECONDS,new ArrayBlockingQueue<>(120),new ThreadPoolExecutor.DiscardPolicy());
 private final Map<String,String> cache=Collections.synchronizedMap(new LinkedHashMap<String,String>(128,.75f,true){protected boolean removeEldestEntry(Map.Entry<String,String> entry){return size()>256;}});
 private final Set<String> pending=Collections.synchronizedSet(new HashSet<>());
 private final Set<String> domains=new HashSet<>();
 void addPublisher(String domain){domains.add(domain);}
 boolean supported(String address){try{Uri u=Uri.parse(address);String h=u.getHost();if(!"https".equals(u.getScheme())||h==null||u.getUserInfo()!=null||u.getPort()!=-1)return false;for(String domain:domains)if(h.equals(domain)||h.endsWith("."+domain))return true;return false;}catch(Exception e){return false;}}
 void request(String address,Result result){if(!supported(address))return;if(cache.containsKey(address)){result.accept(cache.get(address));return;}if(!pending.add(address))return;pool.execute(()->{String image="";HttpURLConnection connection=null;try{
  connection=(HttpURLConnection)new URL(address).openConnection();connection.setInstanceFollowRedirects(false);connection.setConnectTimeout(6000);connection.setReadTimeout(6000);connection.setRequestProperty("User-Agent","Mozilla/5.0 arinjoo/1.6");
  if(connection.getResponseCode()!=200)throw new IOException();ByteArrayOutputStream output=new ByteArrayOutputStream();try(InputStream input=connection.getInputStream()){byte[] buffer=new byte[8192];int n;while((n=input.read(buffer))!=-1&&output.size()<700000)output.write(buffer,0,n);}
  String html=new String(output.toByteArray(),"UTF-8");Matcher meta=Pattern.compile("<meta\\b[^>]*>",Pattern.CASE_INSENSITIVE).matcher(html);
  while(meta.find()){Map<String,String> attrs=new HashMap<>();Matcher attr=Pattern.compile("([\\w:-]+)\\s*=\\s*([\"'])(.*?)\\2",Pattern.DOTALL).matcher(meta.group());while(attr.find())attrs.put(attr.group(1).toLowerCase(Locale.US),attr.group(3));String type=attrs.getOrDefault("property",attrs.getOrDefault("name",""));if(type.equalsIgnoreCase("og:image")||type.equalsIgnoreCase("twitter:image")){String candidate=Html.fromHtml(attrs.getOrDefault("content",""),Html.FROM_HTML_MODE_LEGACY).toString();URL resolved=new URL(new URL(address),candidate);if("https".equals(resolved.getProtocol())){image=resolved.toString();break;}}}
 }catch(Exception ignored){}finally{if(connection!=null)connection.disconnect();pending.remove(address);}if(!image.isEmpty())cache.put(address,image);result.accept(image);});}
 void close(){pool.shutdownNow();}
}
