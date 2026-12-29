package com.ruic.musicdock;

import android.annotation.SuppressLint;
import android.app.Activity;
import android.app.AlertDialog;
import android.graphics.Bitmap;
import android.graphics.Insets;
import android.net.Uri;
import android.os.*;
import android.view.*;
import android.webkit.*;
import android.widget.*;
import org.json.*;

public final class Login extends Activity {
    JSONObject site;
    WebView web;
    TextView status,domain;
    ProgressBar progress;
    String script;
    int generation;
    boolean active,ready;
    final Runnable inspect=()->observe(false);

    int dp(int n){return Math.round(getResources().getDisplayMetrics().density*n);}
    TextView label(String value,int size,int color){
        TextView t=new TextView(this);t.setText(value);t.setTextSize(size);t.setTextColor(color);
        t.setSingleLine();t.setGravity(Gravity.CENTER);return t;
    }
    void button(LinearLayout bar,String value,Runnable action){
        TextView t=label(value,15,0xffffd6a4);t.setOnClickListener(v->action.run());
        bar.addView(t,new LinearLayout.LayoutParams(0,dp(51),1));
    }
    @Override @SuppressLint("SetJavaScriptEnabled")
    protected void onCreate(Bundle saved){
        super.onCreate(saved);
        getWindow().addFlags(WindowManager.LayoutParams.FLAG_SECURE);
        try{
            JSONArray sites=Accounts.sites(this);
            for(int i=0;i<sites.length();i++){
                JSONObject p=sites.getJSONObject(i);
                if(p.getString("id").equals(getIntent().getStringExtra("site")))site=p;
            }
            if(site==null){Toast.makeText(this,"未找到平台配置："+getIntent().getStringExtra("site"),Toast.LENGTH_LONG).show();finish();return;}
            script=Accounts.asset(this,"account-ui.js")+"("+JSONObject.quote(site.getString("id"))+",";
            LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);
            root.setBackgroundColor(0xff10121b);
            if(Build.VERSION.SDK_INT>=30){
                getWindow().setDecorFitsSystemWindows(false);
                root.setOnApplyWindowInsetsListener((v,i)->{
                    Insets b=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
                    v.setPadding(b.left,b.top,b.right,b.bottom);return i;
                });
            }
            domain=label("",15,0xfff3f5ff);root.addView(domain,-1,dp(37));
            status=label("正在打开官网…",12,0xffb4bdd0);root.addView(status,-1,dp(27));
            progress=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);
            root.addView(progress,-1,dp(3));
            web=new WebView(this);web.setSaveEnabled(false);
            root.addView(web,new LinearLayout.LayoutParams(-1,0,1));
            LinearLayout bar=new LinearLayout(this);root.addView(bar,-1,dp(51));
            button(bar,"返回",()->{if(web.canGoBack())web.goBack();else finish();});
            button(bar,"官网登录",()->observe(true));
            button(bar,"刷新",()->web.reload());
            button(bar,"完成",this::finish);
            setContentView(root);
            WebSettings s=web.getSettings();
            s.setJavaScriptEnabled(true);s.setDomStorageEnabled(true);
            s.setAllowFileAccess(false);s.setAllowContentAccess(false);
            s.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);
            if(site.optBoolean("desktop")){
                s.setUserAgentString(s.getUserAgentString().replaceAll("[(]Linux; Android[^)]*[)]","(X11; Linux x86_64)").replace(" Mobile "," "));
                s.setUseWideViewPort(false);s.setLoadWithOverviewMode(true);
            }else{
                s.setUseWideViewPort(true);s.setLoadWithOverviewMode(true);
            }
            s.setBuiltInZoomControls(true);s.setDisplayZoomControls(false);
            s.setSupportMultipleWindows(true);s.setJavaScriptCanOpenWindowsAutomatically(true);
            CookieManager.getInstance().setAcceptThirdPartyCookies(web,true);
            web.setWebChromeClient(new WebChromeClient(){
                public void onProgressChanged(WebView v,int pct){
                    progress.setProgress(pct);progress.setVisibility(pct==100?View.INVISIBLE:View.VISIBLE);
                }
                @Override public boolean onCreateWindow(WebView view,boolean isDialog,boolean isUserGesture,Message resultMsg){
                    final WebView popup=new WebView(Login.this);
                    final boolean[] sent={false};
                    popup.setWebViewClient(new WebViewClient(){
                        @Override public boolean shouldOverrideUrlLoading(WebView pv,WebResourceRequest req){
                            Uri u=req.getUrl();
                            if(req.isForMainFrame()&&!sent[0]){
                                sent[0]=true;
                                if(Accounts.allowed(site,u))web.loadUrl(u.toString());
                                else status.setText("已阻止站外跳转（"+u.getHost()+"）");
                                popup.postDelayed(()->{try{popup.destroy();}catch(Exception ignored){}},800);
                            }
                            return true;
                        }
                        @Override public void onPageStarted(WebView pv,String u,Bitmap f){
                            if(sent[0]||u.startsWith("about:")||u.startsWith("data:"))return;
                            sent[0]=true;
                            Uri uri=Uri.parse(u);
                            if(Accounts.allowed(site,uri))web.loadUrl(u);
                            else status.setText("已阻止站外跳转（"+uri.getHost()+"）");
                            popup.postDelayed(()->{try{popup.destroy();}catch(Exception ignored){}},800);
                        }
                    });
                    WebView.WebViewTransport transport=(WebView.WebViewTransport)resultMsg.obj;
                    transport.setWebView(popup);
                    resultMsg.sendToTarget();
                    return true;
                }
            });
            web.setWebViewClient(new WebViewClient(){
                public boolean shouldOverrideUrlLoading(WebView v,WebResourceRequest r){
                    if(!r.isForMainFrame())return false;
                    Uri u=r.getUrl();
                    String scheme=u.getScheme();
                    if("http".equals(scheme)){
                        Uri https=u.buildUpon().scheme("https").build();
                        if(Accounts.allowed(site,https)){v.loadUrl(https.toString());return true;}
                    }
                    if(Accounts.allowed(site,u))return false;
                    if("about".equals(scheme)||"data".equals(scheme))return false;
                    if(!"https".equals(scheme)&&!"about".equals(scheme)){
                        status.setText("该登录方式需要在官方 App 中完成，音乐坞内暂不支持，请改用其他登录方式");
                    }else{
                        status.setText("已阻止站外跳转（"+u.getHost()+"），可返回后改用官方 App");
                    }
                    return true;
                }
                public void onPageStarted(WebView v,String u,Bitmap favicon){
                    generation++;ready=false;v.removeCallbacks(inspect);
                    if(u.startsWith("about:")||u.startsWith("data:"))return;
                    Uri uri=Uri.parse(u);
                    if(!Accounts.allowed(site,uri)){v.stopLoading();status.setText("已阻止非官方页面（"+uri.getHost()+"）");return;}
                    domain.setText(site.optString("name")+"  ·  "+uri.getHost());status.setText("正在打开官网…");
                }
                public void onPageFinished(WebView v,String u){
                    if(!u.equals(v.getUrl())||!Accounts.allowed(site,Uri.parse(u)))return;
                    ready=true;
                    String path=Uri.parse(u).getPath();
                    boolean home=!u.contains("/login")&&!u.contains("passport");
                    observe(home);
                }
                public void onReceivedError(WebView v,WebResourceRequest r,WebResourceError e){
                    if(r.isForMainFrame())status.setText("页面加载失败："+(e.getDescription()==null?"网络错误":e.getDescription())+"，请刷新或改用系统浏览器");
                }
                public void onReceivedHttpError(WebView v,WebResourceRequest r,WebResourceResponse e){
                    if(r.isForMainFrame())status.setText("官网返回错误 "+e.getStatusCode()+"，请刷新或改用系统浏览器");
                }
            });
            web.loadUrl(site.optString("mobile",site.getString("url")));
        }catch(Throwable e){
            String msg="系统网页组件不可用："+e.getClass().getSimpleName()+" "+(e.getMessage()==null?"":e.getMessage());
            android.util.Log.e("MusicDock",msg,e);
            try{
                new AlertDialog.Builder(this).setTitle("无法打开登录页").setMessage(msg+"\n\n请安装或启用 Android System WebView 后重试。")
                    .setPositiveButton("关闭",(d,w)->finish()).show();
            }catch(Throwable ignored){Toast.makeText(this,msg,Toast.LENGTH_LONG).show();finish();}
        }
    }
    void observe(boolean openLogin){
        if(!active||!ready||web==null||web.getUrl()==null||!Accounts.allowed(site,Uri.parse(web.getUrl())))return;
        web.removeCallbacks(inspect);
        int id=++generation;
        web.evaluateJavascript(script+openLogin+")",result->{
            if(!active||web==null||generation!=id)return;
            Dock app=(Dock)getApplication();
            String key=Accounts.webKey(site);
            if("1".equals(result)){
                if(System.currentTimeMillis()-app.prefs.getLong(key,0)>60000)
                    app.prefs.edit().putLong(key,System.currentTimeMillis()).apply();
                status.setText("官网已登录 · 有效期由平台决定");
            }else if("-1".equals(result)){
                app.prefs.edit().remove(key).apply();
                status.setText("请在官网完成登录 · 可双指缩放");
            }else status.setText("请以官网显示为准 · 可双指缩放");
            web.postDelayed(inspect,"1".equals(result)?8000:2300);
        });
    }
    @Override protected void onResume(){super.onResume();active=true;if(web!=null){web.onResume();observe(false);}}
    @Override protected void onPause(){
        active=false;generation++;
        if(web!=null){web.removeCallbacks(inspect);web.onPause();CookieManager.getInstance().flush();}
        super.onPause();
    }
    @Override protected void onDestroy(){
        if(web!=null){
            web.stopLoading();web.setWebChromeClient(null);web.setWebViewClient(new WebViewClient());
            if(web.getParent() instanceof ViewGroup)((ViewGroup)web.getParent()).removeView(web);
            web.destroy();web=null;
        }
        super.onDestroy();
    }
}
