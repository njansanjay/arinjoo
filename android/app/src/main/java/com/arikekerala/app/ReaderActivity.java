package com.arikekerala.app;
import android.app.Activity;
import android.os.Bundle;
import android.graphics.Color;
import android.content.Intent;
import android.net.Uri;
import android.view.Gravity;
import android.view.ViewGroup;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.WebResourceRequest;
import android.webkit.WebResourceError;
import android.widget.Button;
import android.widget.LinearLayout;
import android.widget.TextView;

/** Publisher content runs in a separate WebView without the app's JavaScript bridge. */
public class ReaderActivity extends Activity {
 private WebView reader;
 private TextView source;
 @Override public void onCreate(Bundle state) {
  super.onCreate(state);
  String url=getIntent().getStringExtra("url"), name=getIntent().getStringExtra("source");
  if(url==null || !url.startsWith("https://")){finish();return;}
  LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(Color.WHITE);MainActivity.applyInsets(root);
  Button back=new Button(this);back.setText("‹   Back to arinjoo");back.setAllCaps(false);back.setGravity(Gravity.START|Gravity.CENTER_VERTICAL);back.setOnClickListener(v->finish());root.addView(back,new LinearLayout.LayoutParams(-1,-2));
  reader=new WebView(this);reader.getSettings().setJavaScriptEnabled(true);reader.getSettings().setDomStorageEnabled(true);reader.getSettings().setAllowFileAccess(false);reader.getSettings().setAllowContentAccess(false);reader.setWebViewClient(new WebViewClient(){
   @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request){Uri u=request.getUrl();String scheme=u.getScheme();if("https".equals(scheme))return false;return true;}
   @Override public void onPageFinished(WebView view,String pageUrl){Uri uri=Uri.parse(pageUrl);source.setText("Source: "+(uri.getHost()!=null?uri.getHost():"Publisher"));}
  });root.addView(reader,new LinearLayout.LayoutParams(-1,0,1));
  source=new TextView(this);source.setPadding(20,12,20,12);source.setTextColor(Color.DKGRAY);source.setText("Source: "+(name==null?"Publisher":name));root.addView(source,new LinearLayout.LayoutParams(-1,-2));setContentView(root);reader.loadUrl(url);
 }
 @Override public void onBackPressed(){if(reader.canGoBack())reader.goBack();else finish();}
 @Override public void onDestroy(){reader.destroy();super.onDestroy();}
}
