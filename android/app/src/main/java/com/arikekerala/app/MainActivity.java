package com.arikekerala.app;
import android.app.Activity;
import android.os.Bundle;
import android.content.Intent;
import android.net.Uri;
import android.webkit.WebView;
import android.webkit.WebViewClient;
import android.webkit.WebResourceRequest;
import android.webkit.JavascriptInterface;
public class MainActivity extends Activity {
 private WebView web;
 public class ShareBridge { @JavascriptInterface public void share(String text) { Intent intent = new Intent(Intent.ACTION_SEND); intent.setType("text/plain"); intent.putExtra(Intent.EXTRA_TEXT, text); startActivity(Intent.createChooser(intent, "Share story")); } }
 @Override public void onCreate(Bundle state) { super.onCreate(state); web = new WebView(this); web.getSettings().setJavaScriptEnabled(true); web.getSettings().setDomStorageEnabled(true); web.addJavascriptInterface(new ShareBridge(), "AndroidShare"); web.setWebViewClient(new WebViewClient() { @Override public boolean shouldOverrideUrlLoading(WebView view, WebResourceRequest request) { Uri uri=request.getUrl(); if ("https".equals(uri.getScheme()) || "http".equals(uri.getScheme())) { try { startActivity(new Intent(Intent.ACTION_VIEW, uri)); } catch (android.content.ActivityNotFoundException ignored) {} return true; } return !"file".equals(uri.getScheme()); } }); setContentView(web); web.loadUrl("file:///android_asset/index.html"); }
 @Override public void onBackPressed() { web.evaluateJavascript("(function(){var d=document.querySelector('dialog[open]');if(d){d.close();return true;}return false;})()", result -> { if ("false".equals(result)) finish(); }); }
}
