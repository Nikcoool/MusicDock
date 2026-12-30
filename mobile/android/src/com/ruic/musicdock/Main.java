package com.ruic.musicdock;

import android.app.*;
import android.content.*;
import android.content.res.ColorStateList;
import android.graphics.*;
import android.graphics.drawable.*;
import android.net.Uri;
import android.os.*;
import android.text.*;
import android.view.*;
import android.view.inputmethod.*;
import android.widget.*;
import java.io.*;
import java.util.*;
import java.util.concurrent.*;
import static android.view.View.*;

public final class Main extends Activity {
    final int bg=0xff08090e,white=0xfff2f4ff,muted=0xffa1a6b7,gold=0xffffd6a4,ice=0xffa6cdff,panel=0xff191c26,line=0xff30343e;
    Dock app;
    LinearLayout root,page,browse,searchBox,mini,nav;
    TextView title,artist,elapsed,length,summary,localTitle,miniTitle,filter,extras,quality;
    TextView[] lyric=new TextView[3],labels=new TextView[3];
    Icons play,save,miniPlay,mode;
    SeekBar seek;
    ListView list;
    EditText query,libraryQuery;
    Orb orb;
    int tab,gen,pending,errors;
    boolean visible,drag,selecting;
    String term="",exportPath;
    int sourceFilter=-1;
    final List<Future<?>> tasks=new ArrayList<>();
    final List<Track> rows=new ArrayList<>();
    final Set<String> selected=new HashSet<>();
    final ThreadPoolExecutor searches=Dock.pool(4);
    final Runnable listener=this::refresh;
    final Rows adapter=new Rows();
    final PlaylistRows playlistAdapter=new PlaylistRows();
    final List<String> playlistNames=new ArrayList<>();
    LinearLayout librarySeg,detailBar;
    TextView segLocal,segPlaylist,detailTitle,importBtn;
    int libMode;
    String libPlaylist;

    int dp(float size){return Math.round(getResources().getDisplayMetrics().density*size);}
    LinearLayout stack(boolean vertical){
        LinearLayout l=new LinearLayout(this);l.setOrientation(vertical?1:0);l.setGravity(Gravity.CENTER_VERTICAL);return l;
    }
    int dim(int i){return i<=0?i:dp(i);}
    <T extends View>T add(LinearLayout parent,T v,int w,int h,float weight){
        parent.addView(v,new LinearLayout.LayoutParams(dim(w),dim(h),weight));return v;
    }
    void space(LinearLayout l,int w,int h){add(l,new Space(this),w,h,0);}
    void pad(View v,int x,int y){v.setPadding(dp(x),dp(y),dp(x),dp(y));}
    GradientDrawable shape(int color,int border,int r){
        GradientDrawable d=new GradientDrawable();d.setCornerRadius(dp(r));d.setColor(color);d.setStroke(dp(1),border);return d;
    }
    GradientDrawable glass(int a,int b,int r){
        GradientDrawable d=new GradientDrawable(GradientDrawable.Orientation.TL_BR,new int[]{a,b});
        d.setCornerRadius(dp(r));d.setStroke(dp(1),0x31ffffff);return d;
    }
    TextView text(String s,int size,int color,boolean bold){
        TextView v=new TextView(this);v.setText(s);v.setTextColor(color);v.setTextSize(size);
        v.setSingleLine();v.setEllipsize(TextUtils.TruncateAt.END);v.setGravity(Gravity.CENTER_VERTICAL);
        if(bold)v.setTypeface(Typeface.DEFAULT_BOLD);
        return v;
    }
    TextView button(String s,int color,Runnable run){
        TextView v=text(s,14,color,true);v.setGravity(Gravity.CENTER);pad(v,10,0);
        v.setOnClickListener(x->run.run());return v;
    }
    Icons icon(String symbol,String label,int color,int size,Runnable run){
        Icons i=new Icons(this,symbol,label,color,size);i.setOnClickListener(v->run.run());return i;
    }
    EditText input(String hint){
        EditText e=new EditText(this);e.setTextColor(white);e.setHint(hint);e.setHintTextColor(muted);
        e.setSingleLine();e.setTextSize(15);e.setBackground(null);pad(e,10,0);e.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        return e;
    }
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);app=(Dock)getApplication();
        if(state!=null){exportPath=state.getString("export");libMode=state.getInt("libMode",0);libPlaylist=state.getString("libPlaylist");}
        root=stack(true);root.setBackgroundColor(bg);root.setFocusableInTouchMode(true);
        if(Build.VERSION.SDK_INT>=30){
            getWindow().setDecorFitsSystemWindows(false);
            root.setOnApplyWindowInsetsListener((v,i)->{
                Insets b=i.getInsets(WindowInsets.Type.systemBars()|WindowInsets.Type.displayCutout()|WindowInsets.Type.ime());
                v.setPadding(b.left,b.top,b.right,b.bottom);return i;
            });
        }
        LinearLayout header=add(root,stack(false),-1,62,0);pad(header,17,0);
        Icons logo=add(header,icon("pulse","音乐坞",bg,21,()->show(0)),34,34,0);
        logo.setBackground(glass(0xffebf5ff,0xffffc785,20));space(header,10,0);
        LinearLayout brand=add(header,stack(true),0,-2,1);
        TextView mark=add(brand,text("音乐坞",17,white,true),-1,-2,0);mark.setLetterSpacing(.09f);
        TextView english=add(brand,text("MUSICDOCK",9,muted,false),-1,-2,0);english.setLetterSpacing(.18f);
        LinearLayout tools=add(header,stack(false),-2,42,0);tools.setBackground(glass(0xff2a2a32,0xff141720,25));
        add(tools,icon("controls","设置",white,21,this::settings),48,42,0);
        add(tools,icon("list","歌单",white,21,()->{libMode=1;show(2);}),46,42,0);
        add(tools,icon("download","下载队列",white,21,()->show(3)),46,42,0);
        buildPlayer();buildBrowse();
        mini=add(root,stack(false),-1,54,0);pad(mini,18,0);mini.setBackgroundColor(panel);
        mini.setOnClickListener(v->show(0));
        add(mini,icon("pulse","返回播放页",gold,22,()->show(0)),32,44,0);
        miniTitle=add(mini,text("",15,white,true),0,48,1);pad(miniTitle,10,0);
        miniPlay=add(mini,icon("play","播放",white,21,app::toggle),48,48,0);
        add(mini,icon("next","下一首",white,20,()->app.step(1)),44,48,0);
        LinearLayout bottom=add(root,stack(false),-1,76,0);pad(bottom,18,0);
        nav=add(bottom,stack(false),-1,54,0);nav.setBackground(glass(0xff292a33,0xff13161c,30));pad(nav,5,4);
        for(int i=0;i<3;i++){
            int n=i;LinearLayout item=add(nav,stack(false),0,-1,1);item.setGravity(Gravity.CENTER);item.setOnClickListener(v->show(n));
            String s=new String[]{"正在播放","搜索","曲库"}[i];
            add(item,new Icons(this,new String[]{"pulse","search","music"}[i],s,white,18),24,24,0);
            labels[i]=add(item,text(" "+s,14,white,true),-2,-2,0);
        }
        setContentView(root);show(state==null?0:state.getInt("tab"));
        if(state==null)Accounts.receive(this,getIntent());
    }
    @Override protected void onNewIntent(Intent intent){
        super.onNewIntent(intent);
        Accounts.receive(this,intent);
    }
    void buildPlayer(){
        page=add(root,stack(true),-1,0,1);
        orb=add(page,new Orb(this),-1,0,1);
        orb.setOnClickListener(v->allLyrics());orb.setContentDescription("查看歌词");
        LinearLayout captions=add(page,stack(true),-1,-2,0);pad(captions,22,4);
        for(int i=0;i<3;i++){
            int n=i;lyric[i]=add(captions,text("",i==1?19:14,i==1?white:0xff888ea1,i==1),-1,i==1?38:29,0);
            lyric[i].setGravity(Gravity.CENTER);
            lyric[i].setOnClickListener(v->{if(v.getTag()!=null&&app.player!=null)app.player.seek((int)v.getTag());else allLyrics();});
        }
        LinearLayout wrap=add(page,stack(true),-1,-2,0);pad(wrap,17,5);
        LinearLayout card=add(wrap,stack(true),-1,-2,0);card.setBackground(glass(0xff302c2d,0xff192333,28));pad(card,17,12);
        LinearLayout info=add(card,stack(false),-1,56,0);
        LinearLayout names=add(info,stack(true),0,-2,1);
        title=add(names,text("",20,white,true),-1,30,0);
        artist=add(names,text("",13,muted,false),-1,23,0);
        save=add(info,icon("download","下载",gold,21,()->download(app.current)),44,44,0);
        add(info,icon("queue","播放列表",white,21,this::queue),40,44,0);
        LinearLayout bar=add(card,stack(false),-1,38,0);
        elapsed=add(bar,text("0:00",11,muted,false),36,-1,0);
        seek=add(bar,new SeekBar(this),0,-1,1);
        length=add(bar,text("",11,muted,false),36,-1,0);length.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);
        seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
            public void onProgressChanged(SeekBar v,int p,boolean user){if(user)elapsed.setText(Track.clock(p/1000));}
            public void onStartTrackingTouch(SeekBar v){drag=true;}
            public void onStopTrackingTouch(SeekBar v){drag=false;if(app.player!=null)app.player.seek(v.getProgress());}
        });
        LinearLayout buttons=add(card,stack(false),-1,65,0);buttons.setGravity(Gravity.CENTER);
        mode=add(buttons,icon("repeat","列表循环",gold,20,()->{
            int next=(app.mode()+1)%3;app.prefs.edit().putInt("mode",next).apply();
            app.say(new String[]{"列表循环","单曲循环","随机播放"}[next]);refresh();
        }),44,44,0);
        add(buttons,icon("prev","上一首",white,22,()->app.step(-1)),0,54,1);
        play=add(buttons,icon("play","播放",bg,26,app::toggle),56,56,0);
        play.setBackground(glass(0xfffff8ee,0xffd3e6ff,30));
        add(buttons,icon("next","下一首",white,22,()->app.step(1)),0,54,1);
        add(buttons,icon("lyrics","同步歌词",gold,20,this::allLyrics),44,44,0);
    }
    void buildBrowse(){
        browse=add(root,stack(true),-1,0,1);pad(browse,16,0);
        localTitle=add(browse,text("",25,white,true),-1,50,0);
        librarySeg=add(browse,stack(false),-1,46,0);librarySeg.setBackground(glass(0xff20232d,0xff14161e,20));pad(librarySeg,4,4);
        segLocal=add(librarySeg,button("本地音乐",muted,()->setLibMode(0)),0,38,1);segLocal.setGravity(Gravity.CENTER);
        segPlaylist=add(librarySeg,button("我的歌单",muted,()->setLibMode(1)),0,38,1);segPlaylist.setGravity(Gravity.CENTER);
        detailBar=add(browse,stack(false),-1,50,0);detailBar.setBackground(glass(0xff292a33,0xff151822,24));pad(detailBar,6,3);
        add(detailBar,icon("prev","返回歌单",white,19,()->setLibMode(1)),34,44,0);
        detailTitle=add(detailBar,text("",16,white,true),0,44,1);pad(detailTitle,8,0);
        add(detailBar,icon("play","播放全部",gold,19,()->playPlaylist(libPlaylist)),38,44,0);
        add(detailBar,icon("edit","重命名",white,18,()->{if(libPlaylist!=null)renamePlaylist(libPlaylist);}),38,44,0);
        add(detailBar,icon("trash","删除歌单",0xffffb4b4,18,()->{if(libPlaylist!=null)confirmDeletePlaylist(libPlaylist);}),40,44,0);
        searchBox=add(browse,stack(true),-1,-2,0);
        LinearLayout search=add(searchBox,stack(false),-1,58,0);pad(search,8,4);
        search.setBackground(glass(0xff222936,0xff191920,21));
        add(search,icon("search","搜索",ice,21,this::search),32,42,0);
        query=add(search,input("歌曲、歌手或歌单链接"),0,48,1);
        query.setOnEditorActionListener((v,action,event)->{search();return true;});
        TextView submit=add(search,button("搜索",bg,this::search),64,42,0);submit.setBackground(glass(0xfff4e7d6,0xffefbd86,15));
        LinearLayout opts=add(searchBox,stack(false),-1,54,0);
        filter=add(opts,button("",ice,this::choose),-2,38,0);filter.setBackground(shape(panel,line,18));space(opts,8,0);
        quality=add(opts,button("",gold,()->{app.prefs.edit().putBoolean("lossless",!app.high()).apply();refresh();}),-2,38,0);
        quality.setBackground(shape(panel,line,18));
        add(opts,new Space(this),0,1,1);add(opts,button("我的歌单",muted,this::playlist),-2,42,0);
        libraryQuery=add(browse,input("筛选曲库"),-1,46,0);libraryQuery.setBackground(shape(panel,line,16));
        libraryQuery.addTextChangedListener(new TextWatcher(){
            public void beforeTextChanged(CharSequence s,int a,int b,int c){}
            public void onTextChanged(CharSequence s,int a,int b,int c){}
            public void afterTextChanged(Editable e){if(tab==2)refresh();}
        });
        LinearLayout headline=add(browse,stack(false),-1,50,0);
        summary=add(headline,text("",13,muted,false),0,-1,1);
        importBtn=add(headline,button("导入",ice,this::importPlaylist),-2,38,0);importBtn.setBackground(shape(panel,line,18));importBtn.setVisibility(GONE);space(headline,6,0);
        extras=add(headline,button("",gold,this::extra),-2,44,0);
        list=add(browse,new ListView(this),-1,0,1);
        list.setDivider(new ColorDrawable(0x17ffffff));list.setDividerHeight(1);list.setAdapter(adapter);
    }
    void hideKeyboard(){
        getSystemService(InputMethodManager.class).hideSoftInputFromWindow(root.getWindowToken(),0);root.requestFocus();
    }
    void show(int value){
        tab=value;hideKeyboard();selecting=false;selected.clear();
        page.setVisibility(tab==0?VISIBLE:GONE);browse.setVisibility(tab!=0?VISIBLE:GONE);
        mini.setVisibility(tab!=0?VISIBLE:GONE);searchBox.setVisibility(tab==1?VISIBLE:GONE);
        localTitle.setText(new String[]{"","搜索音乐","曲库","下载队列"}[tab]);
        updateLibraryChrome();
        for(int i=0;i<3;i++){
            LinearLayout item=(LinearLayout)nav.getChildAt(i);
            item.setBackground(i==tab?glass(0xff525159,0xff2c303b,25):null);
            labels[i].setTextColor(i==tab?white:muted);
            Icons glyph=(Icons)item.getChildAt(0);glyph.tint=i==tab?gold:muted;glyph.invalidate();
        }
        refresh();list.setSelection(0);
    }
    void updateLibraryChrome(){
        boolean inLibrary=tab==2;
        librarySeg.setVisibility(inLibrary&&libMode!=2?VISIBLE:GONE);
        detailBar.setVisibility(inLibrary&&libMode==2?VISIBLE:GONE);
        libraryQuery.setVisibility(inLibrary&&libMode==0?VISIBLE:GONE);
        importBtn.setVisibility(inLibrary&&libMode==1?VISIBLE:GONE);
        extras.setVisibility(inLibrary&&libMode==2?GONE:VISIBLE);
        segStyle(segLocal,libMode==0);segStyle(segPlaylist,libMode!=0);
        BaseAdapter target=inLibrary&&libMode==1?playlistAdapter:adapter;
        if(list.getAdapter()!=target)list.setAdapter(target);
    }
    void segStyle(TextView v,boolean active){
        v.setBackground(active?glass(0xff525159,0xff2c303b,18):null);
        v.setTextColor(active?white:muted);
    }
    void setLibMode(int mode){
        libMode=mode;selecting=false;selected.clear();
        updateLibraryChrome();
        refresh();list.setSelection(0);
    }
    void extra(){
        if(tab==2){
            if(libMode==1){createPlaylist();return;}
            if(libMode!=0)return;
            Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*")
                .putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true).putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"audio/*","application/lrc","application/x-lrc","text/lrc","text/plain","application/octet-stream","application/x-subrip"});
            startActivityForResult(i,10);
        }else if(tab==3){
            app.jobs.values().removeIf(j->j.done);refresh();
        }else if(app.results.isEmpty())choose();
        else{
            if(selecting)for(Track t:rows)if(selected.contains(t.key()))app.enqueue(t);
            selecting=!selecting;selected.clear();refresh();
        }
    }
    void search(){
        String q=query.getText().toString().trim();
        if(q.isEmpty()){app.say("输入歌曲或歌手");return;}
        boolean url=q.matches("(?i)https?://.*");hideKeyboard();
        for(Future<?> f:tasks)f.cancel(true);
        tasks.clear();searches.purge();term=q;app.results.clear();selected.clear();selecting=false;
        sourceFilter=-1;
        int id=++gen,mask=app.prefs.getInt("sources",255);boolean high=app.high();
        pending=url?1:Integer.bitCount(mask);errors=0;refresh();list.setSelection(0);
        for(int i=0;i<(url?1:9);i++){
            int src=i;if(!url&&(mask&(1<<src))==0)continue;
            tasks.add(searches.submit(()->{
                List<Track> batch=new ArrayList<>();boolean fail=false;
                try{batch.addAll(url?Sources.playlist(q):Sources.search(src,q,high));}
                catch(Exception e){fail=true;android.util.Log.i("MusicDock","source "+src+" "+e.getClass().getSimpleName());}
                boolean error=fail;
                app.ui.post(()->{
                    if(gen!=id)return;
                    if(error)errors++;pending--;app.results.addAll(batch);refresh();
                });
            }));
        }
    }
    void resultSource(){
        if(app.results.isEmpty()||selecting)return;
        int[] counts=new int[10];
        for(Track t:app.results)counts[t.source]++;
        ArrayList<Integer> keys=new ArrayList<>();
        ArrayList<String> options=new ArrayList<>();
        keys.add(-1);options.add("全部  ·  "+app.results.size());
        for(int i=0;i<counts.length;i++)if(counts[i]>0){keys.add(i);options.add(Sources.names[i]+"  ·  "+counts[i]);}
        new AlertDialog.Builder(this).setTitle("按来源筛选").setSingleChoiceItems(options.toArray(new String[0]),keys.indexOf(sourceFilter),(d,i)->{
            sourceFilter=keys.get(i);d.dismiss();refresh();list.setSelection(0);
        }).show();
    }
    void choose(){
        boolean[] enabled=new boolean[9];int current=app.prefs.getInt("sources",255);
        for(int i=0;i<9;i++)enabled[i]=(current&(1<<i))!=0;
        new AlertDialog.Builder(this).setTitle("选择搜索音源").setMultiChoiceItems(Arrays.copyOf(Sources.names,9),enabled,(d,i,b)->enabled[i]=b)
            .setNegativeButton("取消",null).setPositiveButton("使用所选",(d,w)->{
                int bits=0;for(int i=0;i<9;i++)if(enabled[i])bits|=1<<i;
                if(bits==0){app.say("至少保留一个音源");return;}
                app.prefs.edit().putInt("sources",bits).apply();refresh();
                if(tab==1&&!query.getText().toString().trim().isEmpty())search();
            }).show();
    }
    void playlist(){libMode=1;show(2);}
    void playPlaylist(String name){
        List<Track> tracks=name==null?null:app.playlists.get(name);
        if(tracks==null||tracks.isEmpty()){app.say("歌单为空");return;}
        app.play(new ArrayList<>(tracks),0);show(0);
    }
    void importPlaylist(){
        LinearLayout card=sheetCard();
        add(card,text("导入公开歌单",18,white,true),-1,34,0);
        add(card,note("支持网易云、酷我、QQ 音乐的公开歌单，最多 300 首。",12,muted),-1,-2,0);
        space(card,0,12);
        EditText e=field("粘贴公开歌单链接");
        add(card,e,-1,50,0);
        space(card,0,14);
        Dialog d=dialog(card);
        LinearLayout actions=actionRow();
        add(actions,sheetButton("取消",false,d,()->{}),0,44,1);space(actions,10,0);
        add(actions,sheetButton("导入",true,d,()->{
            String s=e.getText().toString().trim();if(!s.matches("(?i)https?://.*")){app.say("请输入完整链接");return;}
            show(1);query.setText(s);search();
        }),0,44,1);
        add(card,actions,-1,44,0);
        reveal(d);
    }
    interface Named{void run(String name);}
    void promptName(String title,String hint,Named ok){
        LinearLayout card=sheetCard();
        add(card,text(title,18,white,true),-1,34,0);
        space(card,0,12);
        EditText e=field(hint);
        add(card,e,-1,50,0);
        space(card,0,14);
        Dialog d=dialog(card);
        LinearLayout actions=actionRow();
        add(actions,sheetButton("取消",false,d,()->{}),0,44,1);space(actions,10,0);
        add(actions,sheetButton("确定",true,d,()->{
            String s=e.getText().toString().trim();
            if(s.isEmpty()){app.say("请输入名称");return;}
            ok.run(s);
        }),0,44,1);
        add(card,actions,-1,44,0);
        reveal(d);
    }
    void createPlaylist(){
        promptName("新建歌单","歌单名称",name->{
            if(app.playlists.containsKey(name)){app.say("已有同名歌单");return;}
            app.addPlaylist(name,new ArrayList<>());
            app.say("已创建「"+name+"」，长按歌曲可加入");
        });
    }
    void renamePlaylist(String old){
        promptName("重命名歌单","新的名称",name->{
            if(!name.equals(old)&&app.playlists.containsKey(name)){app.say("已有同名歌单");return;}
            if(old.equals(libPlaylist))libPlaylist=name;
            app.renamePlaylist(old,name);
            app.say("已重命名");
        });
    }
    void confirmDeletePlaylist(String name){
        LinearLayout card=sheetCard();
        add(card,text("删除歌单",18,white,true),-1,34,0);
        space(card,0,8);
        add(card,note("删除歌单「"+name+"」？不会删除曲库中的歌曲。",13,muted),-1,-2,0);
        space(card,0,16);
        Dialog d=dialog(card);
        LinearLayout actions=actionRow();
        add(actions,sheetButton("取消",false,d,()->{}),0,44,1);space(actions,10,0);
        TextView delete=sheetButton("删除",false,d,()->{
            app.deletePlaylist(name);app.say("已删除歌单");
            if(name.equals(libPlaylist)){libPlaylist=null;libMode=1;}
            refresh();
        });
        delete.setTextColor(0xffff9b9b);
        add(actions,delete,0,44,1);
        add(card,actions,-1,44,0);
        reveal(d);
    }
    void playlistOptions(String name){
        if(!app.playlists.containsKey(name))return;
        LinearLayout card=sheetCard();
        add(card,text(name,18,white,true),-1,34,0);
        add(card,note(app.playlists.get(name).size()+" 首  ·  本地歌单",12,muted),-1,-2,0);
        space(card,0,12);
        final Dialog[] ref=new Dialog[1];
        sheetRow(card,"打开歌单","",white,()->{ref[0].dismiss();libPlaylist=name;libMode=2;refresh();list.setSelection(0);});
        sheetRow(card,"重命名","",white,()->{ref[0].dismiss();renamePlaylist(name);});
        sheetRow(card,"删除歌单","不会删除曲库中的歌曲",0xffff9b9b,()->{ref[0].dismiss();confirmDeletePlaylist(name);});
        Dialog d=dialog(card);ref[0]=d;reveal(d);
    }
    void addToPlaylist(Track t){
        ArrayList<String> names=new ArrayList<>(app.playlists.keySet());
        LinearLayout card=sheetCard();
        add(card,text("加入歌单",18,white,true),-1,34,0);
        add(card,note(t.title+" · "+t.artist,12,muted),-1,-2,0);
        space(card,0,12);
        final Dialog[] ref=new Dialog[1];
        sheetRow(card,"＋ 新建歌单","创建并加入新歌单",gold,()->{ref[0].dismiss();promptNewForTrack(t);});
        for(String name:names){
            int count=app.playlists.get(name).size();
            sheetRow(card,name,count+" 首",white,()->{
                ref[0].dismiss();
                if(containsTrack(app.playlists.get(name),t)){app.say("已在「"+name+"」中");return;}
                app.addToPlaylist(name,t);app.say("已加入「"+name+"」");
            });
        }
        Dialog d=dialog(card);ref[0]=d;reveal(d);
    }
    void promptNewForTrack(Track t){
        promptName("新建歌单","歌单名称",name->{
            if(app.playlists.containsKey(name)){app.addToPlaylist(name,t);app.say("已加入「"+name+"」");return;}
            List<Track> list=new ArrayList<>();list.add(t);
            app.addPlaylist(name,list);app.say("已创建并加入「"+name+"」");
        });
    }
    void removeFromPlaylistPrompt(Track t){
        String name=libPlaylist;if(name==null)return;
        LinearLayout card=sheetCard();
        add(card,text("从歌单移除",18,white,true),-1,34,0);
        space(card,0,8);
        add(card,note("将《"+t.title+"》从「"+name+"」移除？曲库文件不受影响。",13,muted),-1,-2,0);
        space(card,0,16);
        Dialog d=dialog(card);
        LinearLayout actions=actionRow();
        add(actions,sheetButton("取消",false,d,()->{}),0,44,1);space(actions,10,0);
        TextView remove=sheetButton("移除",false,d,()->{app.removeFromPlaylist(name,t);app.say("已移除");refresh();});
        remove.setTextColor(0xffff9b9b);
        add(actions,remove,0,44,1);
        add(card,actions,-1,44,0);
        reveal(d);
    }
    boolean containsTrack(List<Track> tracks,Track t){
        if(tracks==null)return false;
        for(Track x:tracks)if(x.key().equals(t.key()))return true;
        return false;
    }
    LinearLayout sheetCard(){
        LinearLayout card=new LinearLayout(this);card.setOrientation(LinearLayout.VERTICAL);card.setBackground(glass(0xff2e303b,0xff151a24,24));pad(card,18,18);return card;
    }
    TextView note(String s,int size,int color){
        TextView v=text(s,size,color,false);v.setSingleLine(false);v.setEllipsize(null);return v;
    }
    EditText field(String hint){
        EditText e=new EditText(this);e.setTextColor(white);e.setHint(hint);e.setHintTextColor(muted);
        e.setSingleLine();e.setTextSize(15);e.setBackground(shape(0xff12151e,line,14));pad(e,14,12);
        e.setImeOptions(EditorInfo.IME_ACTION_DONE);
        return e;
    }
    LinearLayout actionRow(){LinearLayout row=stack(false);row.setGravity(Gravity.END);return row;}
    Dialog dialog(LinearLayout card){
        Dialog d=new Dialog(this);
        d.requestWindowFeature(Window.FEATURE_NO_TITLE);
        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(false);scroll.setVerticalScrollBarEnabled(false);
        scroll.addView(card,new ScrollView.LayoutParams(ScrollView.LayoutParams.MATCH_PARENT,ScrollView.LayoutParams.WRAP_CONTENT));
        FrameLayout wrap=new FrameLayout(this);wrap.setPadding(dp(18),dp(18),dp(18),dp(18));
        wrap.addView(scroll,new FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT,FrameLayout.LayoutParams.WRAP_CONTENT));
        d.setContentView(wrap);
        return d;
    }
    void reveal(Dialog d){
        Window w=d.getWindow();
        if(w!=null){
            w.setBackgroundDrawable(new ColorDrawable(0));
            w.addFlags(WindowManager.LayoutParams.FLAG_DIM_BEHIND);
            w.setDimAmount(.6f);
            w.setGravity(Gravity.CENTER);
            w.setLayout(WindowManager.LayoutParams.MATCH_PARENT,WindowManager.LayoutParams.WRAP_CONTENT);
        }
        d.show();
        if(w!=null)w.setLayout(WindowManager.LayoutParams.MATCH_PARENT,WindowManager.LayoutParams.WRAP_CONTENT);
    }
    TextView sheetButton(String label,boolean primary,Dialog d,Runnable run){
        TextView v=text(label,14,primary?bg:white,true);v.setGravity(Gravity.CENTER);pad(v,14,0);
        GradientDrawable base=primary?glass(0xfffff8ee,0xffd3e6ff,23):shape(0xff232733,line,23);
        v.setBackground(new android.graphics.drawable.RippleDrawable(ColorStateList.valueOf(0x40ffffff),base,null));
        v.setOnClickListener(x->{d.dismiss();run.run();});
        return v;
    }
    void sheetRow(LinearLayout card,String label,String sub,int color,Runnable run){
        LinearLayout row=new LinearLayout(this);row.setOrientation(LinearLayout.VERTICAL);row.setGravity(Gravity.CENTER_VERTICAL);pad(row,14,12);
        row.setBackground(new android.graphics.drawable.RippleDrawable(ColorStateList.valueOf(0x33ffffff),shape(0x1affffff,0x1affffff,14),null));
        row.setOnClickListener(x->run.run());
        add(row,text(label,15,color,true),-1,-2,0);
        if(sub!=null&&!sub.isEmpty())add(row,text(sub,12,muted,false),-1,-2,0);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(LinearLayout.LayoutParams.MATCH_PARENT,LinearLayout.LayoutParams.WRAP_CONTENT);
        lp.bottomMargin=dp(8);card.addView(row,lp);
    }
    void settings(){
        Accounts.display(this,new AlertDialog.Builder(this).setTitle("音乐坞  2.1.1").setItems(new String[]{"搜索音源",app.high()?"音质  ·  无损优先":"音质  ·  标准",app.prefs.getBoolean("motion",true)?"液态球  ·  播放时流动":"液态球  ·  静态","账号与登录","关于本地存储"},(d,w)->{
            if(w==0)choose();
            if(w==1)app.prefs.edit().putBoolean("lossless",!app.high()).apply();
            if(w==2)app.prefs.edit().putBoolean("motion",!app.prefs.getBoolean("motion",true)).apply();
            if(w==3)Accounts.show(this);
            if(w==4)new AlertDialog.Builder(this).setTitle("本地优先").setMessage("示例曲目首次播放从项目仓库读取。歌曲下载或导入后保存在应用内，卸载前请通过曲库导出。仅保存有权下载的内容。5sing 的检索和解析使用 HTTP，可在音源设置关闭。").setPositiveButton("知道了",null).show();
            refresh();
        }).create());
    }

    void refresh(){schedule();
        Player p=app.player;boolean playing=p!=null&&p.playing;
        Track t=app.current;boolean saved=app.files.containsKey(t.key());
        orb.show(tab==0?app.image(t):null,visible&&tab==0&&playing&&app.prefs.getBoolean("motion",true));
        title.setText(t.title);artist.setText(t.artist+"  ·  "+(saved?"已下载":t.source==11?"听海手记":Sources.names[t.source]));
        miniTitle.setText(t.title+"  ·  "+t.artist);
        String action=p!=null&&!p.ready?"stop":playing?"pause":"play",caption=action.equals("stop")?"取消加载":playing?"暂停":"播放";
        mode.set(new String[]{"repeat","one","shuffle"}[app.mode()],new String[]{"列表循环","单曲循环","随机播放"}[app.mode()],gold);
        play.set(action,caption,bg);miniPlay.set(action,caption,white);
        save.set(saved?"check":"download",saved?"已下载":"下载",gold);
        updateTime();
        if(tab==0)return;
        rows.clear();
        if(tab==1){
            for(Track item:app.results)if(sourceFilter<0||item.source==sourceFilter)rows.add(item);
            summary.setOnClickListener(v->resultSource());
            summary.setContentDescription("按音源筛选搜索结果");
            filter.setText("音源 "+Integer.bitCount(app.prefs.getInt("sources",255))+"  ▾");quality.setText(app.high()?"无损优先":"标准音质");
            String detail=pending>0?"  ·  "+pending+" 个源搜索中":errors>0?"  ·  "+errors+" 个源未响应":"";
            summary.setText(selecting?"已选 "+selected.size()+" 首":term.isEmpty()&&rows.isEmpty()?"搜索后点歌曲试听":(sourceFilter<0?"全部":Sources.names[sourceFilter])+" ▾  "+rows.size()+" 首"+detail);
            extras.setText(rows.isEmpty()?"音源设置":selecting?selected.isEmpty()?"取消":"下载所选":"多选");
        }else if(tab==2){
            summary.setOnClickListener(null);summary.setContentDescription(null);
            if(libMode==2&&!app.playlists.containsKey(libPlaylist)){libMode=1;libPlaylist=null;}
            if(libMode==1){
                playlistNames.clear();playlistNames.addAll(app.playlists.keySet());
                summary.setText("我的歌单  ·  "+playlistNames.size()+" 个");
                extras.setText("＋ 新建歌单");
                playlistAdapter.notifyDataSetChanged();
            }else if(libMode==2){
                detailTitle.setText(libPlaylist==null?"":libPlaylist);
                List<Track> tracks=libPlaylist==null?null:app.playlists.get(libPlaylist);
                if(tracks!=null)rows.addAll(tracks);
                summary.setText(rows.size()+" 首  ·  本地歌单");
                extras.setText("");
            }else{
                String f=libraryQuery.getText().toString().trim().toLowerCase(Locale.ROOT);
                for(Track song:app.library)if((song.title+" "+song.artist).toLowerCase(Locale.ROOT).contains(f))rows.add(song);
                summary.setText(rows.size()+" 首  ·  离线可听");
                extras.setText("＋ 导入音频");
            }
        }else{
            summary.setOnClickListener(null);summary.setContentDescription(null);
            for(Dock.Job j:app.jobs.values())rows.add(j.t);
            summary.setText(rows.size()+" 个任务");extras.setText("清除已结束");
        }
        adapter.notifyDataSetChanged();
    }
    void updateTime(){
        if(tab!=0)return;
        Player p=app.player;int ms=p==null?0:p.position(),duration=p==null?app.current.duration*1000:p.duration();
        if(!drag){elapsed.setText(Track.clock(ms/1000));seek.setMax(Math.max(1,duration));seek.setProgress(ms);}
        length.setText(Track.clock(duration/1000));seek.setEnabled(p!=null&&p.ready);
        TreeMap<Integer,String> words=app.words;
        Integer key=words.floorKey(ms+45);if(key==null&&!words.isEmpty())key=words.firstKey();
        Integer[] keys={key==null?null:words.lowerKey(key),key,key==null?null:words.higherKey(key)};
        for(int i=0;i<3;i++){
            String s=keys[i]==null?"":words.get(keys[i]);
            if(i==1&&p!=null&&!p.ready)s="正在加载…";
            else if(i==1&&key==null)s="暂无同步歌词";
            if(!s.contentEquals(lyric[i].getText()))lyric[i].setText(s);
            lyric[i].setTag(keys[i]);
        }
    }
    void queue(){
        List<Track> items=new ArrayList<>(app.queue);
        LinearLayout card=sheetCard();
        add(card,text("播放列表",18,white,true),-1,34,0);
        add(card,note("当前队列 · "+items.size()+" 首",12,muted),-1,-2,0);
        space(card,0,12);
        Dialog d=dialog(card);
        for(int i=0;i<items.size();i++){
            final int idx=i;Track t=items.get(i);boolean now=i==app.index;
            sheetRow(card,(now?"▶  ":"")+t.title,t.artist+"  ·  "+Sources.names[t.source]+(now?"  ·  正在播放":""),now?gold:white,()->{d.dismiss();app.play(items,idx);});
        }
        if(items.isEmpty())add(card,note("队列为空",13,muted),-1,-2,0);
        space(card,0,8);
        LinearLayout actions=actionRow();
        add(actions,sheetButton("关闭",false,d,()->{}),0,44,1);space(actions,10,0);
        add(actions,sheetButton("保存为歌单",true,d,()->promptName("保存为歌单","歌单名称",name->{
            if(app.playlists.containsKey(name)){app.say("已有同名歌单");return;}
            app.addPlaylist(name,new ArrayList<>(items));
            app.say("已保存到歌单「"+name+"」");
        })),0,44,1);
        add(card,actions,-1,44,0);
        reveal(d);
    }
    void allLyrics(){
        if(app.words.isEmpty()){app.say("暂无同步歌词");return;}
        Integer[] stamps=app.words.keySet().toArray(new Integer[0]);
        String[] items=new String[stamps.length];
        for(int i=0;i<items.length;i++)items[i]=Track.clock(stamps[i]/1000)+"    "+app.words.get(stamps[i]);
        new AlertDialog.Builder(this).setTitle("歌词").setItems(items,(d,i)->{
            if(app.player!=null)app.player.seek(stamps[i]);else app.say("请先播放歌曲");
        }).show();
    }
    void download(Track t){
        if(app.files.containsKey(t.key())){options(t);return;}
        Dock.Job j=app.jobs.get(t.key());
        if(j!=null&&!j.done){show(3);return;}
        app.enqueue(t);refresh();app.say("已加入下载队列");
    }
    void options(Track t){
        File audio=app.files.get(t.key());if(audio==null)return;
        ArrayList<String> choices=new ArrayList<>();choices.add("导出音频");
        if(app.part(t,".lrc").isFile())choices.add("导出歌词");
        if(app.part(t,".jpg").isFile())choices.add("导出封面");
        choices.add("从曲库删除");
        new AlertDialog.Builder(this).setTitle(t.title).setItems(choices.toArray(new String[0]),(d,n)->{
            String choice=choices.get(n);
            if(n==choices.size()-1){
                new AlertDialog.Builder(this).setMessage("删除应用内的《"+t.title+"》和关联文件？").setPositiveButton("删除",(x,w)->app.delete(t)).setNegativeButton("取消",null).show();return;
            }
            File f=n==0?audio:app.part(t,choice.endsWith("歌词")?".lrc":".jpg");
            exportPath=f.getPath();
            String name=(t.artist+" - "+t.title).replaceAll("[\\\\/:*?\"<>|]","_")+f.getName().substring(f.getName().lastIndexOf('.'));
            startActivityForResult(new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType(n==0?"audio/*":choice.endsWith("歌词")?"text/plain":"image/jpeg").putExtra(Intent.EXTRA_TITLE,name),11);
        }).show();
    }
    @Override protected void onActivityResult(int request,int result,Intent data){
        super.onActivityResult(request,result,data);
        if(request==Accounts.WEB){Accounts.show(this);return;}
        if(result!=RESULT_OK||data==null)return;
        if(request==10){
            ArrayList<Uri> items=new ArrayList<>();
            if(data.getClipData()!=null)for(int i=0;i<data.getClipData().getItemCount();i++)items.add(data.getClipData().getItemAt(i).getUri());
            else if(data.getData()!=null)items.add(data.getData());
            app.importFiles(items);show(3);
        }else if(request==11&&exportPath!=null){
            File src=new File(exportPath);
            app.workers.execute(()->{
                try(OutputStream out=getContentResolver().openOutputStream(data.getData())){java.nio.file.Files.copy(src.toPath(),out);app.say("已导出");}
                catch(Exception e){app.say("导出失败");}
            });
        }
    }
    class Rows extends BaseAdapter{
        public int getCount(){return rows.size();}
        public Track getItem(int i){return rows.get(i);}
        public long getItemId(int i){return i;}
        public View getView(int i,View old,ViewGroup parent){
            LinearLayout row=(LinearLayout)old;
            if(row==null){
                row=stack(false);pad(row,2,10);
                ImageView pic=add(row,new ImageView(Main.this),46,46,0);
                pic.setBackground(shape(panel,line,11));pic.setClipToOutline(true);pic.setScaleType(ImageView.ScaleType.CENTER_CROP);
                LinearLayout names=add(row,stack(true),0,54,1);pad(names,12,0);
                add(names,text("",16,white,true),-1,27,0);add(names,text("",12,muted,false),-1,23,0);
                add(row,new Icons(Main.this,"download","下载",gold,21),46,46,0);
            }
            Track t=getItem(i);String key=t.key();boolean saved=app.files.containsKey(key);
            Dock.Job j=app.jobs.get(key);
            ImageView pic=(ImageView)row.getChildAt(0);
            Bitmap cover=app.image(t);
            if(cover==null)pic.setImageResource(R.drawable.logo);else pic.setImageBitmap(cover);
            LinearLayout names=(LinearLayout)row.getChildAt(1);
            TextView top=(TextView)names.getChildAt(0),bottom=(TextView)names.getChildAt(1);
            top.setText(t.title);top.setTextColor(key.equals(app.current.key())||selecting&&selected.contains(key)?gold:white);
            String info=t.label()+(t.quality.isEmpty()?"":"  ·  "+t.quality)+"  ·  "+t.artist;
            bottom.setText(tab==3&&j!=null?j.status+"  ·  "+t.artist:info);
            Icons a=(Icons)row.getChildAt(2);
            if(tab==2&&libMode==2)a.set("trash","从歌单移除",muted);
            else if(selecting)a.set(selected.contains(key)?"check":"more","选择",gold);
            else if(saved)a.set(tab==1?"check":"more","导出或删除",ice);
            else if(j!=null&&!j.done)a.set("stop","取消下载",gold);
            else a.set("download",tab==3?"重试":"下载",gold);
            a.setOnClickListener(v->{
                if(tab==2&&libMode==2){removeFromPlaylistPrompt(t);return;}
                if(selecting){if(!selected.add(key))selected.remove(key);refresh();}
                else if(saved)options(t);
                else if(j!=null&&!j.done){j.cancelDownload();j.status="正在取消";refresh();}
                else if(tab==3&&j!=null&&j.t.source==10){app.jobs.remove(key);show(2);extra();}
                else download(t);
            });
            row.setOnClickListener(v->{
                if(selecting||tab==3&&!saved){a.performClick();return;}
                if(tab==3)app.play(Collections.singletonList(t),0);else app.play(rows,i);
                show(0);
            });
            row.setOnLongClickListener(v->{
                if(selecting)return true;
                if(tab==2&&libMode==2)removeFromPlaylistPrompt(t);else addToPlaylist(t);
                return true;
            });
            return row;
        }
    }
    class PlaylistRows extends BaseAdapter{
        public int getCount(){return playlistNames.size();}
        public String getItem(int i){return playlistNames.get(i);}
        public long getItemId(int i){return i;}
        public View getView(int i,View old,ViewGroup parent){
            LinearLayout row=(LinearLayout)old;
            if(row==null){
                row=stack(false);pad(row,10,8);row.setMinimumHeight(dp(60));
                row.setBackground(glass(0xff232630,0xff1a1d26,16));
                Icons art=add(row,new Icons(Main.this,"music","歌单",bg,22),42,42,0);
                art.setBackground(glass(0xffebf5ff,0xffffc785,14));
                LinearLayout names=add(row,stack(true),0,46,1);pad(names,12,0);
                add(names,text("",16,white,true),-1,24,0);add(names,text("",12,muted,false),-1,20,0);
                add(row,new Icons(Main.this,"chevron","打开",muted,20),32,42,0);
            }
            String name=getItem(i);List<Track> tracks=app.playlists.get(name);
            LinearLayout names=(LinearLayout)row.getChildAt(1);
            ((TextView)names.getChildAt(0)).setText(name);
            ((TextView)names.getChildAt(1)).setText((tracks==null?0:tracks.size())+" 首  ·  本地歌单");
            row.setOnClickListener(v->{libPlaylist=name;libMode=2;updateLibraryChrome();refresh();list.setSelection(0);});
            row.setOnLongClickListener(v->{playlistOptions(name);return true;});
            return row;
        }
    }
    final Runnable timer=new Runnable(){public void run(){updateTime();if(visible&&tab==0&&app.player!=null&&app.player.playing)app.ui.postDelayed(this,350);}};
    void schedule(){app.ui.removeCallbacks(timer);if(visible&&tab==0&&app.player!=null&&app.player.playing)app.ui.postDelayed(timer,350);}
    @Override protected void onSaveInstanceState(Bundle out){super.onSaveInstanceState(out);out.putInt("tab",tab);out.putString("export",exportPath);out.putInt("libMode",libMode);out.putString("libPlaylist",libPlaylist);}
    @Override protected void onResume(){super.onResume();visible=true;orb.onResume();app.listener=listener;refresh();}
    @Override protected void onPause(){visible=false;app.ui.removeCallbacks(timer);if(app.listener==listener)app.listener=null;orb.show(null,false);orb.onPause();super.onPause();}
    @Override protected void onDestroy(){gen++;searches.shutdownNow();super.onDestroy();}
    @Override public void onBackPressed(){if(selecting){selecting=false;selected.clear();refresh();}else if(tab==2&&libMode==2){setLibMode(1);}else if(tab!=0)show(0);else moveTaskToBack(true);}
}
