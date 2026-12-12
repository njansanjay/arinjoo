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
  android.widget.FrameLayout toolbar=new android.widget.FrameLayout(this);
  android.widget.ImageButton back=new android.widget.ImageButton(this);back.setImageDrawable(new android.graphics.drawable.Drawable(){ public void draw(android.graphics.Canvas canvas){android.graphics.Paint paint=new android.graphics.Paint(3);paint.setColor(Color.rgb(25,45,35));paint.setStyle(android.graphics.Paint.Style.STROKE);paint.setStrokeWidth(2.3f*getResources().getDisplayMetrics().density);paint.setStrokeCap(android.graphics.Paint.Cap.ROUND);paint.setStrokeJoin(android.graphics.Paint.Join.ROUND);android.graphics.Rect b=getBounds();float cx=b.exactCenterX(),cy=b.exactCenterY(),d=Math.min(b.width(),b.height())*.22f;android.graphics.Path path=new android.graphics.Path();path.moveTo(cx+d*.4f,cy-d);path.lineTo(cx-d*.6f,cy);path.lineTo(cx+d*.4f,cy+d);canvas.drawPath(path,paint);}public void setAlpha(int a){}public void setColorFilter(android.graphics.ColorFilter c){}public int getOpacity(){return android.graphics.PixelFormat.TRANSLUCENT;}});back.setBackgroundColor(Color.TRANSPARENT);back.setColorFilter(Color.rgb(25,45,35));back.setContentDescription("Back");back.setOnClickListener(v->finish());
  int size=(int)(48*getResources().getDisplayMetrics().density);toolbar.addView(back,new android.widget.FrameLayout.LayoutParams(size,size,Gravity.START|Gravity.CENTER_VERTICAL));root.addView(toolbar,new LinearLayout.LayoutParams(-1,size));

  reader=new WebView(this);reader.getSettings().setJavaScriptEnabled(true);reader.getSettings().setDomStorageEnabled(true);reader.getSettings().setAllowFileAccess(false);reader.getSettings().setAllowContentAccess(false);reader.setWebViewClient(new WebViewClient(){
   @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request){Uri u=request.getUrl();String scheme=u.getScheme();if("https".equals(scheme))return false;return true;}
   @Override public void onPageFinished(WebView view,String pageUrl){Uri uri=Uri.parse(pageUrl);source.setText("Source: "+(uri.getHost()!=null?uri.getHost():"Publisher"));}
  });root.addView(reader,new LinearLayout.LayoutParams(-1,0,1));
  source=new TextView(this);source.setPadding(20,12,20,12);source.setTextColor(Color.DKGRAY);source.setText("Source: "+(name==null?"Publisher":name));root.addView(source,new LinearLayout.LayoutParams(-1,-2));setContentView(root);reader.loadUrl(url);
 }
 @Override public void onBackPressed(){if(reader.canGoBack())reader.goBack();else finish();}
 @Override public void onDestroy(){reader.destroy();super.onDestroy();}
}
