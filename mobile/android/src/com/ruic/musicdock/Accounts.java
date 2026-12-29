package com.ruic.musicdock;

import android.app.AlertDialog;
import android.content.*;
import android.net.Uri;
import android.graphics.drawable.InsetDrawable;
import android.webkit.*;
import android.widget.*;
import java.io.*;
import java.text.DateFormat;
import java.util.*;
import org.json.*;

final class Accounts {
    static final int WEB=31;
    static final String[] IDENTITY={"open.weixin.qq.com","graph.qq.com","ptlogin2.qq.com","oauth.weibo.com"};
    static String asset(Context c,String path) throws IOException {
        try(InputStream in=c.getAssets().open(path); ByteArrayOutputStream out=new ByteArrayOutputStream()){
            byte[] b=new byte[4096]; int n;
            while((n=in.read(b))>0)out.write(b,0,n);
            return out.toString("UTF-8");
        }
    }
    static JSONArray sites(Context c) throws Exception {return new JSONArray(asset(c,"accounts.json"));}
    static boolean allowed(JSONObject site,Uri uri){
        if(uri==null || !"https".equals(uri.getScheme()) || uri.getHost()==null
            || !uri.getHost().matches("[a-zA-Z0-9.-]+") || !authorityOk(uri))return false;
        return hostAllowed(site,uri);
    }
    static boolean authorityOk(Uri uri){
        String auth=uri.getEncodedAuthority();
        if(auth==null)return false;
        int at=auth.lastIndexOf('@');
        if(at>=0)auth=auth.substring(at+1);
        int colon=auth.lastIndexOf(':');
        if(colon>=0)auth=auth.substring(0,colon);
        return uri.getHost().equals(auth);
    }
    static boolean hostAllowed(JSONObject site,Uri uri){
        String host=uri.getHost();
        if(host==null)return false;
        host=host.toLowerCase(Locale.ROOT);
        JSONArray domains=site.optJSONArray("hosts");
        for(int i=0;i<domains.length();i++)if(matches(host,domains.optString(i)))return true;
        for(String d:IDENTITY)if(matches(host,d))return true;
        return false;
    }
    static boolean matches(String host,String domain){return host.equals(domain)||host.endsWith("."+domain);}
    static String webKey(JSONObject s){return "lastWebLogin."+s.optString("id");}
    static String webStatus(Main a,JSONObject site){
        long date=a.app.prefs.getLong(webKey(site),0);
        return date>0?"上次已登录 · "+DateFormat.getDateTimeInstance(DateFormat.SHORT,DateFormat.SHORT).format(new Date(date)):"尚未确认登录";
    }
    static void display(Main a,AlertDialog dialog){
        dialog.getWindow().setBackgroundDrawable(new InsetDrawable(a.shape(0xff11141e,a.line,24),a.dp(19),a.dp(16),a.dp(19),a.dp(16)));
        dialog.show();
    }
    static void show(Main a){
        try{
            JSONArray sites=sites(a);
            ScrollView scroll=new ScrollView(a);
            LinearLayout list=a.stack(true);a.pad(list,20,6);scroll.addView(list);
            TextView info=a.add(list,a.text("点击平台右侧的「登录 / 管理」按钮，选择登录方式。在音乐坞内登录后，登录信息保存在音乐坞内，App 内可直接播放该平台歌曲。",13,a.muted,false),-1,-2,0);
            info.setSingleLine(false);info.setLineSpacing(a.dp(3),1);
            AlertDialog dialog=new AlertDialog.Builder(a).setTitle("账号与登录").setView(scroll)
                .setPositiveButton("完成",null)
                .setNeutralButton("清除站内登录",(d,w)->confirmClear(a,sites)).create();
            for(int i=0;i<sites.length();i++){
                JSONObject s=sites.getJSONObject(i);
                a.space(list,0,9);
                LinearLayout row=a.add(list,a.stack(false),-1,70,0);a.pad(row,14,0);
                row.setGravity(android.view.Gravity.CENTER_VERTICAL);
                row.setBackground(a.glass(0xff262933,0xff171b25,17));
                LinearLayout labels=a.add(row,a.stack(true),0,-2,1);
                a.add(labels,a.text(s.optString("name"),16,a.white,true),-1,26,0);
                String status=Auth.status(a,s);
                a.add(labels,a.text(status.isEmpty()?webStatus(a,s):status,12,a.muted,false),-1,23,0);
                TextView manage=a.add(row,a.text("登录 / 管理  〉",13,a.gold,true),-2,-2,0);
                manage.setPadding(a.dp(12),a.dp(8),a.dp(12),a.dp(8));
                manage.setBackground(a.shape(0xff3a2f1f,0xffd9b36a,15));
                row.setOnClickListener(v->{dialog.dismiss();actions(a,s);});
            }
            display(a,dialog);
        } catch(Exception ex){a.app.say("无法加载平台配置");}
    }
    static void actions(Main a,JSONObject site){
        String id=site.optString("id"), name=site.optString("name");
        boolean oauth=Auth.config(site)!=null;
        ScrollView scroll=new ScrollView(a);
        LinearLayout list=a.stack(true);a.pad(list,20,8);scroll.addView(list);
        a.add(list,a.text(name+"  ·  登录",18,a.white,true),-1,-2,0);
        a.space(list,0,6);
        String status=Auth.status(a,site);if(status.isEmpty())status=webStatus(a,site);
        TextView st=a.add(list,a.text("当前状态："+status,13,a.muted,false),-1,-2,0);st.setSingleLine(false);
        a.space(list,0,12);
        TextView guide=a.add(list,a.text("在音乐坞内打开官网登录页，登录成功后登录信息保存在音乐坞内，搜索和播放可直接使用。",13,a.muted,false),-1,-2,0);
        guide.setSingleLine(false);guide.setLineSpacing(a.dp(3),1);
        a.space(list,0,16);
        final AlertDialog[] holder=new AlertDialog[1];
        if(oauth)addAction(a,list,"授权音乐坞","使用平台授权登录",false,()->{holder[0].dismiss();Auth.begin(a,site);});
        addAction(a,list,"在音乐坞内登录","推荐 · 登录后可直接播放",true,()->{holder[0].dismiss();openWeb(a,site);});
        if(oauth)addAction(a,list,"移除本机授权","删除本机保存的令牌",false,()->{holder[0].dismiss();confirmRemove(a,site);});
        holder[0]=new AlertDialog.Builder(a).setView(scroll).setNegativeButton("返回",(d,w)->show(a)).create();
        display(a,holder[0]);
    }
    static void addAction(Main a,LinearLayout list,String title,String desc,boolean primary,Runnable action){
        LinearLayout btn=a.add(list,a.stack(false),-1,64,0);
        a.pad(btn,16,0);
        btn.setGravity(android.view.Gravity.CENTER_VERTICAL);
        btn.setBackground(primary?a.shape(0xff3d3220,0xffd9b36a,16):a.glass(0xff2c303d,0xff1b1f2a,16));
        LinearLayout col=a.add(btn,a.stack(true),0,-2,1);
        a.add(col,a.text(title,15,primary?a.gold:a.white,true),-1,26,0);
        a.add(col,a.text(desc,12,a.muted,false),-1,22,0);
        a.add(btn,a.text("›",22,primary?a.gold:a.muted,true),-2,-2,0);
        btn.setClickable(true);
        btn.setOnClickListener(v->action.run());
        a.space(list,0,10);
    }
    static void openWeb(Main a,JSONObject site){
        try{WebView probe=new WebView(a);probe.destroy();}
        catch(Throwable e){a.app.say("系统 WebView 不可用，请安装或启用 Android System WebView："+e.getMessage());return;}
        try{
            a.app.say("正在打开登录页…");
            a.startActivityForResult(new Intent(a,Login.class).putExtra("site",site.optString("id")),WEB);
        }catch(Throwable e){a.app.say("无法打开登录页："+e.getClass().getSimpleName()+" "+e.getMessage());}
    }
    static void openExternal(Main a,JSONObject site){
        // Kept unused: external browser login does not return cookies to the app.
    }
    static void openApp(Main a,JSONObject site){
        // Kept unused: external app launch was removed from the account menu.
    }
    static void confirmRemove(Main a,JSONObject site){
        String id=site.optString("id");
        new AlertDialog.Builder(a).setTitle("移除本机授权？")
            .setMessage("将删除本机保存的令牌。要撤销平台授权，请前往该平台的账号设置。")
            .setPositiveButton("移除",(x,w)->{Auth.remove(a,id);show(a);}).setNegativeButton("取消",null).show();
    }
    static boolean external(Main a,JSONObject s,Uri url,boolean home){
        String pkg=s.optString("package");
        Intent jump=new Intent(Intent.ACTION_VIEW,url).addCategory(Intent.CATEGORY_BROWSABLE);
        if(home){
            try{a.startActivity(new Intent(jump).setPackage(pkg));return true;}catch(RuntimeException ignored){}
            try{
                Intent launch=a.getPackageManager().getLaunchIntentForPackage(pkg);
                if(launch!=null){a.startActivity(launch);return true;}
            }catch(RuntimeException ignored){}
        }
        try{a.startActivity(jump);return true;}catch(RuntimeException ignored){return false;}
    }
    static void clearWeb(android.app.Activity a,JSONArray sites,Runnable done){
        CookieManager jar=CookieManager.getInstance();
        WebStorage.getInstance().deleteAllData();
        WebView cache=new WebView(a);cache.clearCache(true);cache.destroy();
        jar.removeAllCookies(ok->{
            jar.flush();
            SharedPreferences.Editor edit=a.getSharedPreferences("dock",0).edit();
            for(int i=0;i<sites.length();i++)edit.remove(webKey(sites.optJSONObject(i)));
            edit.apply();
            done.run();
        });
    }
    static void confirmClear(Main a,JSONArray sites){
        display(a,new AlertDialog.Builder(a).setTitle("清除全部站内登录？")
            .setMessage("这会清除五个平台在音乐坞内的网页会话和站点数据。外部 App、浏览器、授权令牌和本地音乐均保留。")
            .setPositiveButton("清除",(d,w)->{
                try{
                    clearWeb(a,sites,()->{
                        a.app.say("已清除站内登录");
                        if(!a.isFinishing()&&!a.isDestroyed())show(a);
                    });
                }catch(RuntimeException e){a.app.say("系统网页组件不可用，未完成清除");}
            }).setNegativeButton("取消",(d,w)->show(a)).create());
    }
    static void receive(Main a,Intent intent){
        if(intent==null || !Intent.ACTION_VIEW.equals(intent.getAction()) || intent.getData()==null)return;
        Uri callback=intent.getData();
        intent.setData(null);
        Auth.receive(a,callback);
    }
}
