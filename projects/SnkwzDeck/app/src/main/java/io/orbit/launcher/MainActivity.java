package io.orbit.launcher;

import android.app.*;
import android.os.*;
import android.content.*;
import android.net.Uri;
import android.database.Cursor;
import android.provider.DocumentsContract;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.view.*;
import android.widget.*;
import org.json.*;
import java.util.*;
import java.util.concurrent.*;

public class MainActivity extends Activity {
    final String[] platforms=PlatformCatalog.platforms();
    final String[] libraryPlatforms=LibraryPlatforms.visible();
    int BG=Color.rgb(12,18,27), PANEL=Color.rgb(24,34,47), ACCENT=Color.rgb(105,219,255), MUTED=Color.rgb(145,160,178),TEXT=0xffdbe6f0;
    SkinTheme skin=SkinTheme.builtin("dark");SkinSettings skinSettings;android.graphics.Bitmap skinBackground;Typeface skinTypeface;boolean skinImporting;
    void setSkin(SkinTheme theme,android.graphics.Bitmap bg,Typeface font){skin=theme;BG=skin.bg;PANEL=skin.panel;ACCENT=skin.accent;MUTED=skin.muted;TEXT=skin.text;skinBackground=bg;skinTypeface=font;}
    final ArrayList<Game> games=new ArrayList<>();
    final ExecutorService worker=Executors.newSingleThreadExecutor();
    final ExecutorService libraryWorker=Executors.newSingleThreadExecutor(); Future<?> libraryFilter; int libraryGeneration; Object pendingLibraryFocus; LibraryGrid.Viewport pendingViewport; String libraryScope="";
    LinearLayout root, tabs; FrameLayout body; LibraryGrid libraryGrid; TextView status; int platform=0; boolean favorites=false, scanning=false,preparingRom=false; int libraryPage; String query="";
    RomScanEngine.Control scanControl;Thread scanThread;AlertDialog scanDialog;Runnable scanTick;
    RomPreparation preparationTask; Thread preparationThread; Runnable preparationTick;
    AlertDialog preparationDialog; android.content.SharedPreferences prefs; boolean showingStartup; final Handler startupHandler=new Handler(Looper.getMainLooper()); final Runnable finishStartup=()->dismissStartup();
    CoverLoader coverLoader; SmartImport smartImport;
    final GamepadMotion controllerMotion=new GamepadMotion(this::navigateLibrary);
    static final Set<Thread> ioThreads=Collections.synchronizedSet(new HashSet<>());
    boolean resetting;static volatile boolean resetCleanupRunning;RomPreparation resetTask;AppPathReset resetJob;AlertDialog resetDialog;Runnable resetTick;
    Thread trackedThread(Runnable action,String name){Thread thread=new Thread(()->{try{action.run();}finally{ioThreads.remove(Thread.currentThread());}},name);ioThreads.add(thread);return thread;}

    static class Game { String name,romFilename,metadataTitle,metadataEnglishTitle,cnName,enName,system,uri,parentId,evidence,coverUri,coverStamp;boolean companion,manual,metadata,supportOnly; Game(String n,String s,String u){name=n;system=s;uri=u;metadata=ScanFilePolicy.ignored(n)||ScanFilePolicy.ignoredPath(Uri.parse(u).getPath())||ScanFilePolicy.ignoredPath(Uri.parse(u).getLastPathSegment());} }
    public void onCreate(Bundle state){ super.onCreate(state); prefs=getSharedPreferences("orbit",0); coverLoader=new CoverLoader(this);smartImport=new SmartImport(this);skinSettings=new SkinSettings(this);skinSettings.load();load();if(state!=null){platform=Math.max(0,Math.min(libraryPlatforms.length-1,state.getInt("platform")));query=state.getString("query","");favorites=state.getBoolean("favorites");pendingLibraryFocus=state.getString("gridFocus");libraryScope=state.getString("gridScope","");if(state.getParcelable("gridState")!=null)pendingViewport=new LibraryGrid.Viewport(state.getParcelable("gridState"),state.getInt("gridCursor"));}refreshArcadeCategories();refreshChineseNames(); render();if(state==null)root.post(()->smartImport.wizard()); }
    void dismissStartup(){if(!showingStartup||isFinishing()||isDestroyed())return;startupHandler.removeCallbacks(finishStartup);showingStartup=false;render();}
    String appVersion(){try{return getPackageManager().getPackageInfo(getPackageName(),0).versionName;}catch(android.content.pm.PackageManager.NameNotFoundException e){return "未知";}}
    int dp(float v){return (int)(v*getResources().getDisplayMetrics().density+.5f);}
    GradientDrawable shape(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
    TextView label(String s,int size,int color){TextView t=new TextView(this);t.setText(s);t.setTextSize(size*skin.scale);t.setTextColor(color);if(skinTypeface!=null)t.setTypeface(skinTypeface);return t;}
    android.content.res.ColorStateList buttonColors(){return new android.content.res.ColorStateList(new int[][]{new int[]{android.R.attr.state_selected},new int[]{android.R.attr.state_focused},new int[]{}},new int[]{SkinTheme.bright(skin.focus)>160?0xff17202b:0xfff5f7fa,SkinTheme.bright(skin.focus)>160?0xff17202b:0xfff5f7fa,TEXT});}
    ChromeSurface chrome(){return new ChromeSurface(getResources().getDisplayMetrics().density,PANEL,skin.focus);}
    void styleControl(TextView control){
        int mint=skin.focus;
        android.graphics.drawable.StateListDrawable states=new android.graphics.drawable.StateListDrawable();
        states.addState(new int[]{android.R.attr.state_focused},buttonSurface(mint,TEXT));
        states.addState(new int[]{android.R.attr.state_selected},buttonSurface(mint,mint));
        states.addState(new int[]{},buttonSurface(PANEL,Color.rgb(48,64,80)));
        control.setBackground(new android.graphics.drawable.RippleDrawable(android.content.res.ColorStateList.valueOf(Color.argb(65,110,237,202)),states,shape(TEXT,12)));
        control.setTextColor(buttonColors());control.setTypeface(skinTypeface,Typeface.BOLD);control.setShadowLayer(0,0,0,Color.TRANSPARENT);
    }
    void skinDialogText(View v){if(v instanceof TextView)((TextView)v).setTextColor(TEXT);if(v instanceof ViewGroup)for(int i=0;i<((ViewGroup)v).getChildCount();i++)skinDialogText(((ViewGroup)v).getChildAt(i));}
    class DeckDialogBuilder extends AlertDialog.Builder {
        DeckDialogBuilder(Context context){super(new android.view.ContextThemeWrapper(context,SkinTheme.bright(PANEL)>128?android.R.style.Theme_Material_Light_Dialog_Alert:android.R.style.Theme_Material_Dialog_Alert));}
        @Override public AlertDialog show(){AlertDialog dialog=super.show();if(dialog.getWindow()!=null){dialog.getWindow().setBackgroundDrawable(shape(PANEL,14));skinDialogText(dialog.getWindow().getDecorView());}for(int which:new int[]{DialogInterface.BUTTON_POSITIVE,DialogInterface.BUTTON_NEGATIVE,DialogInterface.BUTTON_NEUTRAL}){Button b=dialog.getButton(which);if(b!=null){b.setFocusableInTouchMode(true);styleControl(b);b.setAllCaps(false);b.setPadding(dp(14),dp(6),dp(14),dp(6));ViewGroup.LayoutParams params=b.getLayoutParams();if(params instanceof ViewGroup.MarginLayoutParams)((ViewGroup.MarginLayoutParams)params).setMargins(dp(4),dp(4),dp(4),dp(4));}}controllerMotion.stop();DialogGamepad.attach(dialog);return dialog;}
    }
    GradientDrawable buttonSurface(int fill,int border){GradientDrawable d=shape(fill,12);d.setStroke(dp(1),border);return d;}
    Button button(String s,Runnable r){
        Button b=new Button(this);b.setFocusableInTouchMode(true);b.setTag("control:"+s);b.setText(s);b.setTextSize(12*skin.scale);b.setTypeface(null,Typeface.BOLD);b.setTextColor(buttonColors());b.setAllCaps(false);
        b.setMinWidth(0);b.setMinimumWidth(0);b.setMinHeight(0);b.setMinimumHeight(0);b.setPadding(dp(15),0,dp(15),0);b.setStateListAnimator(null);
        styleControl(b);
        LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(-2,dp(36*skin.scale));lp.setMargins(dp(4),dp(3),dp(4),dp(3));b.setLayoutParams(lp);
        b.setOnClickListener(v->r.run());return b;
    }
    void keyHint(LinearLayout bar,String key,String action){TextView badge=label(key,10,ACCENT);badge.setTypeface(null,Typeface.BOLD);badge.setGravity(Gravity.CENTER);badge.setPadding(dp(7),dp(4),dp(7),dp(4));styleControl(badge);bar.addView(badge);TextView text=label(action,10,MUTED);text.setPadding(dp(6),0,dp(16),0);bar.addView(text);}
    String platformLabel(String system){switch(system){case "街机":return "ARCADE";case "GC":return "NGC";case "SS":return "Saturn";case "DC":return "Dreamcast";default:return system;}}
    void render(){
        Object restoreFocus=pendingLibraryFocus!=null?pendingLibraryFocus:focusTag();if(libraryGrid!=null&&!libraryGrid.data.isEmpty())pendingViewport=libraryGrid.viewport();
        getWindow().getDecorView().setSystemUiVisibility(5894);
        root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setPadding(dp(12),dp(10),dp(12),dp(8));root.setBackgroundColor(BG);if(skinBackground!=null&&prefs.getBoolean("skin:background",true))root.setBackground(new android.graphics.drawable.BitmapDrawable(getResources(),skinBackground));setContentView(root);
        LinearLayout header=new LinearLayout(this);header.setGravity(Gravity.CENTER_VERTICAL);
        LinearLayout branding=new LinearLayout(this);branding.setOrientation(LinearLayout.VERTICAL);branding.setGravity(Gravity.CENTER_VERTICAL);
        TextView brand=label("◉  SnkwzDeck",20,ACCENT);brand.setTypeface(null,Typeface.BOLD);brand.setSingleLine();branding.addView(brand);
        TextView version=label("版本 v"+appVersion(),10,MUTED);version.setSingleLine();branding.addView(version);
        boolean compact=getResources().getConfiguration().screenWidthDp<840*skin.scale;
        if(compact){branding.setOrientation(LinearLayout.HORIZONTAL);brand.setLayoutParams(new LinearLayout.LayoutParams(0,-2,1));version.setGravity(Gravity.END|Gravity.CENTER_VERTICAL);root.addView(branding,new LinearLayout.LayoutParams(-1,dp(32*skin.scale)));}
        else header.addView(branding,new LinearLayout.LayoutParams(0,dp(52*skin.scale),1));
        Button smartButton=button("智能导入",()->smartImport.options());
        Button turboButton=button("手柄连发",()->new RootInputSettings(this).show());
        Button favoriteButton=button(favorites?"♥ 收藏":"♡ 收藏",()->{favorites=!favorites;render();});favoriteButton.setSelected(favorites);
        Button skinsButton=button("皮肤 ▾",()->skinSettings.show());Button settingsButton=button("模拟器设置",this::settings);Button generalButton=button("通用设置",this::generalSettings);
        Button[] mainMenu={smartButton,turboButton,favoriteButton,skinsButton,settingsButton,generalButton};
        for(Button control:mainMenu){control.setId(View.generateViewId());header.addView(control);}
        for(int i=0;i<mainMenu.length;i++){mainMenu[i].setNextFocusLeftId(mainMenu[Math.max(0,i-1)].getId());mainMenu[i].setNextFocusRightId(mainMenu[Math.min(mainMenu.length-1,i+1)].getId());}
        if(compact){HorizontalScrollView controls=new HorizontalScrollView(this);controls.setHorizontalScrollBarEnabled(false);controls.setFillViewport(true);controls.addView(header);root.addView(controls,new LinearLayout.LayoutParams(-1,dp(36*skin.scale+6)));}else root.addView(header);
        HorizontalScrollView strip=new HorizontalScrollView(this);strip.setHorizontalScrollBarEnabled(false);tabs=new LinearLayout(this);
        for(int i=0;i<libraryPlatforms.length;i++){final int p=i;Button tab=button(platformLabel(libraryPlatforms[i]),()->{platform=p;libraryPage=0;render();});tab.setTag("platform:"+libraryPlatforms[i]);tab.setSelected(i==platform);tabs.addView(tab);}strip.addView(tabs);root.addView(strip,new LinearLayout.LayoutParams(-1,dp(46)));strip.post(()->{View active=tabs.getChildAt(platform);strip.smoothScrollTo(Math.max(0,active.getLeft()-(strip.getWidth()-active.getWidth())/2),0);});
        LinearLayout info=new LinearLayout(this);info.setGravity(Gravity.CENTER_VERTICAL);
        status=label(scanning?"正在扫描游戏目录…":games.isEmpty()?(prefs.getBoolean("scan:recoverGrants",true)?"开始你的下一场冒险  ·  演示模式":"游戏库已清空  ·  请重新导入目录"):"你的游戏库  ·  "+visibleGameCount()+" 款游戏",15,MUTED); status.setSingleLine();status.setEllipsize(android.text.TextUtils.TruncateAt.END);info.addView(status,new LinearLayout.LayoutParams(0,dp(38),1));
        EditText search=new EditText(this);search.setTag("search");search.setSingleLine();search.setTextColor(TEXT);search.setTextSize(12);search.setHintTextColor(MUTED);search.setHint("搜索游戏");search.setText(query);info.addView(search,new LinearLayout.LayoutParams(dp(160),dp(38)));root.addView(info);
        body=new FrameLayout(this);libraryGrid=new LibraryGrid(this);body.addView(libraryGrid,new FrameLayout.LayoutParams(-1,-1));TextView empty=label("这里还没有游戏。导入目录，或切换筛选条件。",16,MUTED);empty.setGravity(Gravity.CENTER);body.addView(empty,new FrameLayout.LayoutParams(-1,-1));libraryGrid.setEmptyView(empty);root.addView(body,new LinearLayout.LayoutParams(-1,0,1));
        search.addTextChangedListener(new android.text.TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int a){} public void onTextChanged(CharSequence s,int st,int b,int c){query=s.toString();libraryPage=0;populate();}public void afterTextChanged(android.text.Editable e){}});
        pendingLibraryFocus=restoreFocus;populate();HorizontalScrollView hints=new HorizontalScrollView(this);hints.setHorizontalScrollBarEnabled(false);LinearLayout bar=new LinearLayout(this);bar.setGravity(Gravity.CENTER_VERTICAL);bar.setPadding(dp(4),dp(6),0,dp(2));keyHint(bar,"＋","移动");keyHint(bar,"A","确认");keyHint(bar,"B","返回");keyHint(bar,"L / R","切换平台");keyHint(bar,"X","收藏");keyHint(bar,"Y","管理");hints.addView(bar);root.addView(hints,new LinearLayout.LayoutParams(-1,dp(36)));
    }
    String gameTitle(Game g){String override=prefs.getString("title:"+g.uri,"");if(!override.isEmpty())return override;String english=g.metadataEnglishTitle!=null&&!g.metadataEnglishTitle.isEmpty()?g.metadataEnglishTitle:g.enName;return CoverGridPolicy.titleFallback(ChineseNames.display(g.name,chineseTitle(g),english,prefs.getString("nameLanguage","cn"),getResources().getConfiguration().getLocales().get(0)),english);}
    String chineseTitle(Game g){return ChineseNames.preferredChinese(g.system,g.cnName,g.metadataTitle);}
    int visibleGameCount(){int count=0;for(Game g:games)if(!g.companion&&!g.metadata&&!g.supportOnly)count++;return count;}
    void populate(){
        Object restoreFocus=pendingLibraryFocus!=null?pendingLibraryFocus:focusTag();pendingLibraryFocus=restoreFocus;
        if(libraryFilter!=null)libraryFilter.cancel(true);int generation=++libraryGeneration;LibraryGrid target=libraryGrid;
        ArrayList<Game> list=new ArrayList<>(games);
        if(list.isEmpty()&&prefs.getBoolean("scan:recoverGrants",true)){list.add(new Game("星际远征","PS2",""));list.add(new Game("像素冒险","GBA",""));list.add(new Game("极速地平线","PSP",""));list.add(new Game("街机时刻","街机",""));}
        LibraryGrid.Viewport viewport=pendingViewport!=null?pendingViewport:target.viewport();pendingViewport=viewport;String scope=platform+"|"+favorites+"|"+query;boolean keepViewport=scope.equals(libraryScope);
        String selectedPlatform=platform==0?null:libraryPlatforms[platform],search=query.toLowerCase(Locale.ROOT);boolean onlyFavorites=favorites,mainOnly=prefs.getBoolean("library:mainRomOnly",false);RomDatabase cloneDatabase=arcadeCategories;
        libraryFilter=libraryWorker.submit(()->{ArrayList<Game> filtered=new ArrayList<>();for(Game g:list){if(Thread.currentThread().isInterrupted())return;if(g.metadata||g.supportOnly||g.companion)continue;if(mainOnly&&cloneDatabase!=null&&cloneDatabase.clones.isClone(g.romFilename!=null?g.romFilename:RomNameFile.fromUri(g.uri),g.system))continue;if(selectedPlatform!=null&&!librarySystem(g).equals(selectedPlatform))continue;
            if(!search.isEmpty()&&!(gameTitle(g)+" "+g.name+" "+g.cnName+" "+g.enName+" "+g.metadataTitle+" "+Uri.parse(g.uri).getLastPathSegment()).toLowerCase(Locale.ROOT).contains(search))continue;
            if(onlyFavorites&&!prefs.getBoolean("fav:"+g.uri+g.name,false))continue;filtered.add(g);
        }runOnUiThread(()->{if(isDestroyed()||generation!=libraryGeneration||target!=libraryGrid)return;Object current=focusTag();Object identity=current!=null?current:restoreFocus;pendingLibraryFocus=null;pendingViewport=null;libraryScope=scope;coverLoader.reset();target.submit(filtered);if(keepViewport)target.restoreViewport(viewport);if(!scanning&&!search.isEmpty())status.setText("找到 "+filtered.size()+" 款游戏");root.post(()->focusLibrary(identity,false));});});
    }
    void detail(Game g){
        String message=librarySystem(g)+" · "+(g.uri.isEmpty()?"这是一张演示卡片，不包含游戏文件。请导入自己的游戏目录。":"识别："+(g.evidence==null?"历史导入记录":g.evidence)+"\n模拟器启动：未经本设备验证；核心、BIOS 和文件格式需匹配。");
        DeckDialogBuilder dialog=new DeckDialogBuilder(this);dialog.setTitle(gameTitle(g));
        if(!prefs.getBoolean("skin:textOnly",false)&&!skin.list&&g.coverUri!=null&&!g.coverUri.isEmpty()){ScrollView scroll=new ScrollView(this);LinearLayout content=new LinearLayout(this);content.setOrientation(LinearLayout.VERTICAL);content.setPadding(dp(20),dp(10),dp(20),dp(10));ImageView cover=new ImageView(this);cover.setScaleType(ImageView.ScaleType.FIT_CENTER);cover.setContentDescription(gameTitle(g)+" 封面");content.addView(cover,new LinearLayout.LayoutParams(-1,dp(220)));TextView text=label(message,14,MUTED);content.addView(text);coverLoader.load(cover,g.coverUri,g.coverStamp,()->{},error->{cover.setVisibility(View.GONE);text.setText(message+"\n\n封面读取失败："+error+"\n可重新授权封面目录，然后在导入菜单刷新封面缓存。");});scroll.addView(content);dialog.setView(scroll);}else dialog.setMessage(message);
        dialog.setPositiveButton(g.uri.isEmpty()?"导入游戏":"启动",(d,w)->{if(g.uri.isEmpty())importFolder();else launch(g);}).setNeutralButton("管理",(d,w)->manageGame(g)).setNegativeButton("返回",null).show();
    }
    void manageGame(Game g){new DeckDialogBuilder(this).setTitle(gameTitle(g)).setItems(new String[]{"收藏 / 取消收藏","更改游戏平台","修改显示名称","重新选择模拟器","高级启动设置"},(d,n)->{
        if(n==0){String k="fav:"+g.uri+g.name;prefs.edit().putBoolean(k,!prefs.getBoolean(k,false)).apply();populate();}
        else if(n==2){EditText name=new EditText(this);name.setText(gameTitle(g));new DeckDialogBuilder(this).setTitle("修改显示名称").setMessage("仅修改显示名称，不改 ROM、收藏和存档。留空恢复自动名称。").setView(name).setPositiveButton("保存",(x,w)->{prefs.edit().putString("title:"+g.uri,name.getText().toString().trim()).apply();populate();}).setNegativeButton("返回",null).show();}
        else if(n==3)smartImport.choose(librarySystem(g),g);else if(n==4)new LaunchAdvanced(this).show(librarySystem(g));
        else new DeckDialogBuilder(this).setTitle("更改游戏平台").setItems(Arrays.copyOfRange(platforms,1,platforms.length-1),(x,i)->{g.system=platforms[i+1];g.manual=true;g.companion=false;g.evidence="手动指定";g.cnName=g.enName=null;save();refreshChineseNames();populate();toast("已改为 "+g.system);}).setNegativeButton("取消",null).show();
    }).setNegativeButton("返回",null).show();}
    void importFolder(){if(!smartImport.advanced()){if(scanning||preparingRom||resetting||smartImport.busy){toast("请先完成当前任务");return;}chooseFolder("AUTO");return;}advancedImport();}
    void advancedImport(){if(scanning||preparingRom||resetting||resetCleanupRunning){toast("请先完成或取消当前任务");return;}
        new DeckDialogBuilder(this).setTitle("导入与扫描").setItems(new String[]{"文件夹导入（不分平台）","按平台导入","增量扫描全部已授权目录","导入游戏平台 XML DAT 数据库","刷新封面缓存（重扫已授权目录）"},(d,n)->{
            if(n==0)chooseFolder("AUTO");
            else if(n==1)new DeckDialogBuilder(this).setTitle("这个目录属于哪个平台？").setItems(Arrays.copyOfRange(platforms,1,platforms.length-1),(x,i)->chooseFolder(platforms[i+1])).setNegativeButton("取消",null).show();
            else if(n==2)rescanRoots();else if(n==3)chooseDatabase();else{coverLoader.close();coverLoader=new CoverLoader(this);rescanRoots();}
        }).setNegativeButton("取消",null).show();
    }
    void chooseFolder(String sys){prefs.edit().putString("pending",sys).apply();Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);i.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION|Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);startActivityForResult(i,10);}
    void chooseDatabase(){new DeckDialogBuilder(this).setTitle("DAT 所属平台（XML 格式）").setItems(Arrays.copyOfRange(platforms,1,platforms.length-1),(d,n)->{prefs.edit().putString("pending:dat",platforms[n+1]).apply();Intent intent=new Intent(Intent.ACTION_OPEN_DOCUMENT).setType("*/*").addCategory(Intent.CATEGORY_OPENABLE).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);startActivityForResult(intent,11);}).setNegativeButton("取消",null).show();}
    protected void onActivityResult(int req,int result,Intent data){super.onActivityResult(req,result,data);if(result!=RESULT_OK||data==null||data.getData()==null)return;
        if(req==14){new LaunchAdvanced(this).granted(data);return;}if(req==12||req==13){skinSettings.importUri(data.getData(),req==13);return;}if(req==11){importDatabase(data.getData(),prefs.getString("pending:dat","MAME"));return;}if(req!=10)return;
        Uri tree=data.getData();try{if((data.getFlags()&Intent.FLAG_GRANT_READ_URI_PERMISSION)==0)throw new SecurityException("目录未授予读取权限");getContentResolver().takePersistableUriPermission(tree,Intent.FLAG_GRANT_READ_URI_PERMISSION);}catch(SecurityException e){toast("无法保存目录访问权限");return;}
        String sys=prefs.getString("pending","AUTO");try{JSONArray roots=new JSONArray(prefs.getString("scan:roots","[]"));boolean found=false;for(int i=0;i<roots.length();i++)if(roots.getJSONObject(i).getString("uri").equals(tree.toString())){roots.getJSONObject(i).put("system",sys);found=true;}if(!found){JSONObject root=new JSONObject();root.put("uri",tree.toString());root.put("system",sys);roots.put(root);}prefs.edit().putString("scan:roots",roots.toString()).apply();}catch(JSONException e){toast("保存扫描目录失败："+e.getMessage());}
        rescanRoots();
    }
    boolean auxiliaryGrant(String uri){for(Map.Entry<String,?> e:prefs.getAll().entrySet())if(e.getKey().startsWith("bios:tree:")&&uri.equals(e.getValue()))return true;return false;}
    void rescanRoots(){try{JSONArray roots=new JSONArray(prefs.getString("scan:roots","[]"));Set<String> knownRoots=new HashSet<>();for(int n=0;n<roots.length();n++)knownRoots.add(roots.getJSONObject(n).getString("uri"));if(prefs.getBoolean("scan:recoverGrants",true))for(android.content.UriPermission permission:getContentResolver().getPersistedUriPermissions())if(permission.isReadPermission()&&!auxiliaryGrant(permission.getUri().toString())&&DocumentsContract.isTreeUri(permission.getUri())&&knownRoots.add(permission.getUri().toString())){JSONObject root=new JSONObject();root.put("uri",permission.getUri().toString());root.put("system","AUTO");roots.put(root);}prefs.edit().putString("scan:roots",roots.toString()).apply();List<String> uris=new ArrayList<>(),systems=new ArrayList<>();for(int i=0;i<roots.length();i++){JSONObject root=roots.getJSONObject(i);uris.add(root.getString("uri"));systems.add(root.optString("system","AUTO"));}if(uris.isEmpty()){chooseFolder("AUTO");return;}startScan(uris,systems);}catch(JSONException e){toast("扫描目录记录损坏，请重新选择目录");}}
    RomDatabase loadDatabases(RomScanEngine.Control control)throws java.io.IOException{RomDatabase database=new RomDatabase();database.checkpoint=control::checkpoint;database.support.load(control.io.input(getAssets().open("databases/arcade-support.tsv")),control::checkpoint);database.tsv(control.io.input(getAssets().open("databases/fbneo.tsv")),"FBNeo 1.0.0.03 · 2026-10-08");database.tsv(control.io.input(getAssets().open("databases/mame2003-plus.tsv")),"MAME 2003-Plus · 2026-10-08");java.io.File directory=new java.io.File(getFilesDir(),"rom-dat");java.io.File[] files=directory.listFiles();if(files!=null)for(java.io.File file:files)if(file.getName().endsWith(".xml"))try(java.io.InputStream input=control.io.input(new java.io.FileInputStream(file))){database.xml(input,file.getName().substring(0,file.getName().length()-4),"用户 DAT · "+file.lastModified());}return database;}
    String databaseVersion(){long version=0;java.io.File[] files=new java.io.File(getFilesDir(),"rom-dat").listFiles();if(files!=null)for(java.io.File file:files)version+=file.lastModified()+file.length();return "bundled-20261008:"+version;}
    void showScanProgress(RomScanEngine.Control control,String title){scanning=true;scanControl=control;render();TextView detail=label("读取目录…",14,MUTED);detail.setPadding(dp(20),dp(12),dp(20),dp(12));detail.setMaxLines(6);LinearLayout form=new LinearLayout(this);form.setOrientation(LinearLayout.VERTICAL);form.addView(detail);ProgressBar bar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);bar.setIndeterminate(true);form.addView(bar,new LinearLayout.LayoutParams(-1,dp(12)));
        scanDialog=new DeckDialogBuilder(this).setTitle(title).setView(form).setCancelable(false).setPositiveButton("暂停",null).setNegativeButton("取消",(d,w)->stopScan(control,"扫描已取消",false)).show();scanDialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(v->{control.pause(!control.paused);scanDialog.getButton(DialogInterface.BUTTON_POSITIVE).setText(control.paused?"继续":"暂停");});
        scanTick=new Runnable(){public void run(){if(scanControl!=control)return;String timeout=control.paused?null:control.io.timeout();if(timeout!=null){stopScan(control,timeout,true);return;}detail.setText((control.paused?"已暂停\n":"")+control.io.stage+"\n已检查 "+control.examined+" · 已识别 "+control.identified+" · 图片 "+control.images+" · 缓存复用 "+control.reused+"\n已读取 "+String.format(Locale.ROOT,"%.1f",control.io.bytes/1048576.0)+" MB · 警告 "+control.warnings+" · "+control.io.elapsed()/1000+" 秒");bar.setIndeterminate(control.io.expected<=0);if(control.io.expected>0){bar.setMax(1000);bar.setProgress((int)Math.min(1000,control.io.bytes*1000/control.io.expected));}startupHandler.postDelayed(this,500);}};startupHandler.post(scanTick);
    }
    void finishScan(){if(scanTick!=null)startupHandler.removeCallbacks(scanTick);scanTick=null;scanControl=null;scanThread=null;scanning=false;if(scanDialog!=null)scanDialog.dismiss();scanDialog=null;}
    void stopScan(RomScanEngine.Control control,String reason,boolean error){if(scanControl!=control)return;control.cancel();if(scanThread!=null)scanThread.interrupt();new RomAccess(this).diagnostic("scan_stopped reason="+reason+" stage="+control.io.stage+" examined="+control.examined+" bytes="+control.io.bytes);finishScan();if(!isFinishing()&&!isDestroyed()){render();if(error)new DeckDialogBuilder(this).setTitle("扫描未完成").setMessage(reason+"\n原游戏库已保留，可重新授权或重试。").setPositiveButton("关闭",null).show();}}
    void startScan(List<String> uris,List<String> systems){if(scanning||preparingRom||resetting||resetCleanupRunning){toast("请先完成或取消当前任务");return;}Map<String,String> displayTitles=new HashMap<>(),titlePlatforms=new HashMap<>();for(Game game:games){displayTitles.put(game.uri,gameTitle(game));if(game.manual)titlePlatforms.put(game.uri,game.system);}RomScanEngine.Control control=new RomScanEngine.Control();control.covers.defer=true;showScanProgress(control,"正在扫描 ROM");
        scanThread=trackedThread(()->{ArrayList<RomScanEngine.Result> found=new ArrayList<>();String failure=null;try(ScanIndex index=new ScanIndex(this)){control.io.stage("加载识别数据库");RomDatabase database=loadDatabases(control);String version=databaseVersion();int completed=0;List<String> issues=new ArrayList<>();for(int i=0;i<uris.size();i++){control.checkpoint();try{SafScanSource source=new SafScanSource(this,Uri.parse(uris.get(i)),control);found.addAll(new RomScanEngine(source,index,database,control,version).scan(source.root(),systems.get(i)));completed++;}catch(java.io.InterruptedIOException e){throw e;}catch(Exception e){control.io.check();control.warnings++;issues.add(uris.get(i)+"："+e.getMessage());new RomAccess(this).diagnostic("scan_root_failed root="+uris.get(i)+"\n"+android.util.Log.getStackTraceString(e));}}if(completed==0)throw new java.io.IOException("所有授权目录访问失败："+String.join("\n",issues));control.checkpoint();control.io.stage("跨目录关联街机封面");for(RomScanEngine.Result item:found)item.displayTitle=displayTitles.get(item.entry.uri);try(CoverScanReport report=new CoverScanReport(this,control,uris)){List<RomScanEngine.Entry> images=new ArrayList<>(control.covers.images.values());Map<String,RomScanEngine.Entry> configured=PegasusMedia.bind(found,images,control.covers.titleDocuments(),control,report);try(ChineseNameStore titles=new ChineseNameStore(this)){for(RomScanEngine.Result item:found){control.checkpoint();ChineseNames.Match title=ChineseNames.match(titles,titlePlatforms.getOrDefault(item.entry.uri,item.platform),item.entry.name,item.title,item.metadataEnglishTitle!=null?item.metadataEnglishTitle:item.metadataTitle);if(title!=null){item.databaseTitle=title.cn;item.databaseEnglish=title.en;}}}catch(java.io.InterruptedIOException cancelled){throw cancelled;}catch(Exception titleError){control.io.check();control.warnings++;new RomAccess(this).diagnostic("chinese_scan_names_failed\n"+android.util.Log.getStackTraceString(titleError));}CoverMatcher.assign(found,images,control.covers.explicit,control,new ArcadeCoverAliases(database,control),report,configured);}control.checkpoint();}catch(Exception e){new RomAccess(this).diagnostic("scan_failed stage="+control.io.stage+"\n"+android.util.Log.getStackTraceString(e));failure=e.getClass().getSimpleName()+"："+e.getMessage();}
            final String error=failure;runOnUiThread(()->{if(scanControl!=control||control.io.reason!=null||isDestroyed())return;finishScan();if(error!=null)new DeckDialogBuilder(this).setTitle("扫描未完成").setMessage(error+"\n原游戏库已保留。").setPositiveButton("关闭",null).show();else{android.content.SharedPreferences.Editor sourceUpdates=prefs.edit();Map<String,Game> known=new HashMap<>();for(Game g:games)known.putIfAbsent(RomIdentity.key(g.uri),g);int added=0,hidden=0,covers=0,support=0;Map<String,RomScanEngine.Result> unique=new LinkedHashMap<>();for(RomScanEngine.Result r:found){RomScanEngine.Result prior=unique.get(RomIdentity.key(r.entry.uri));if(prior!=null){r.hidden|=prior.hidden;if(r.coverUri==null){r.coverUri=prior.coverUri;r.coverStamp=prior.coverStamp;}}unique.put(RomIdentity.key(r.entry.uri),r);}for(RomScanEngine.Result r:unique.values()){Game g=known.get(RomIdentity.key(r.entry.uri));boolean blocked=ArcadeSupport.blocked(r.supportOnly,g!=null&&g.manual,g==null?r.platform:g.system);boolean hiddenRecord=blocked||(r.hidden&&(g==null||!g.manual));if(hiddenRecord){support++;if(g==null)continue;}if(g==null){g=new Game(r.title,r.platform,r.entry.uri);games.add(g);known.put(RomIdentity.key(g.uri),g);added++;}else if(!g.manual&&!hiddenRecord)g.system=r.platform;if(r.coverUri!=null&&!hiddenRecord){g.coverUri=r.coverUri;g.coverStamp=r.coverStamp;covers++;}if(r.metadataTitle!=null&&!hiddenRecord)g.metadataTitle=r.metadataTitle;if(r.metadataEnglishTitle!=null&&!hiddenRecord)g.metadataEnglishTitle=r.metadataEnglishTitle;if(!hiddenRecord){g.cnName=r.databaseTitle;g.enName=r.databaseEnglish;if(PegasusMedia.chineseTitle(chineseTitle(g)))control.titleMatches++;}if(!r.entry.uri.equals(g.uri)||prefs.contains("source:"+g.uri))sourceUpdates.putString("source:"+g.uri,r.entry.uri);g.romFilename=r.entry.name;g.supportOnly=blocked;g.parentId=r.entry.parent;if(r.evidence.startsWith("手动指定"))g.manual=true;g.evidence=g.manual?"手动指定":r.evidence;g.companion=r.hidden&&!g.manual;if(g.companion)hidden++;}sourceUpdates.apply();control.supportFiles=support;control.coverMatches=covers;coverLoader.retry();save();new RomAccess(this).diagnostic("scan_complete examined="+control.examined+" reused="+control.reused+" added="+added+" companions="+hidden+" images="+control.images+" covers="+covers+" sample_images="+control.imageSamples+" ignored_metadata="+control.skipped+" chinese_titles="+control.titleMatches+" pegasus_metadata_files="+control.covers.metadata.size()+" support_files="+support+" warnings="+control.warnings);toast("新增 "+added+" 条记录 · 图片 "+control.images+" · 匹配封面 "+covers+" · 警告 "+control.warnings);}render();if(error==null){smartImport.scanSummary=smartImport.advanced()?"已发现图片 "+control.covers.images.size()+" 张，匹配封面 "+control.coverMatches+" 款。\n已忽略 "+control.skipped+" 项系统附属文件。\n屏蔽 BIOS/配套记录 "+control.supportFiles+" 项；地区/改版保留。\n天马配置 "+control.covers.metadata.size()+" 份，ES 名称清单 "+control.covers.gamelists.size()+" 份。\n"+nameStats()+"。\n"+(control.coverMatches==0?(control.covers.images.isEmpty()?"授权范围内未发现图片，请授权包含游戏和 imgs/media 的父目录。\n":"有图片但未关联成功，请核对 ROM 短名称；失败原因可在日志查看。\n"):"")+"封面匹配明细可在“设置 → 启动日志”查看。\nCPS1、CPS2、CPS3、Neo Geo 独立显示；其他街机保留 FBNeo / MAME 分类。":"游戏库已创建 · "+visibleGameCount()+" 款游戏\n匹配本地封面 "+control.coverMatches+" 款\n"+nameStats()+"\n原游戏文件保持不变。";smartImport.configureAll(true);}});
        },"rom-scan");scanThread.setDaemon(true);scanThread.start();
    }
    void importDatabase(Uri uri,String system){if(scanning||preparingRom||resetting||resetCleanupRunning){toast("请先完成或取消当前任务");return;}RomScanEngine.Control control=new RomScanEngine.Control();showScanProgress(control,"导入 XML DAT");scanThread=trackedThread(()->{String failure=null;java.io.File temp=null;try{java.io.File directory=new java.io.File(getFilesDir(),"rom-dat");directory.mkdirs();temp=java.io.File.createTempFile("dat-",".part",directory);RomAccess access=new RomAccess(this,control.io);try(java.io.InputStream input=access.open(uri);java.io.OutputStream output=control.io.output(new java.io.FileOutputStream(temp))){byte[] buffer=new byte[32768];long bytes=0;int n;while((n=input.read(buffer))!=-1){control.checkpoint();if((bytes+=n)>64L*1024*1024)throw new java.io.IOException("DAT 超过 64 MiB");output.write(buffer,0,n);}}control.io.stage("验证 DAT 数据库");try(java.io.InputStream input=control.io.input(new java.io.FileInputStream(temp))){RomDatabase database=new RomDatabase();database.checkpoint=control::checkpoint;database.xml(input,system,"用户 DAT");if(database.names.isEmpty()&&database.support.names.isEmpty())throw new java.io.IOException("DAT 没有可识别的游戏条目");}control.checkpoint();java.nio.file.Files.move(temp.toPath(),new java.io.File(directory,system+".xml").toPath(),java.nio.file.StandardCopyOption.REPLACE_EXISTING);}catch(Exception e){failure=e.getMessage();}finally{if(temp!=null)temp.delete();}final String error=failure;runOnUiThread(()->{if(scanControl!=control||control.io.reason!=null||isDestroyed())return;finishScan();render();if(error==null)refreshArcadeCategories();toast(error==null?"DAT 已导入，可增量扫描更新识别":"DAT 导入失败："+error);});},"dat-import");scanThread.setDaemon(true);scanThread.start();}
    boolean accept(String name,String sys){return PlatformCatalog.accepts(name,sys);}
    volatile RomDatabase arcadeCategories;
    String librarySystem(Game g){String filename=g.romFilename;if(filename==null)filename=RomNameFile.fromUri(g.uri);return LibraryPlatforms.category(g.system,filename==null?g.name:filename,Uri.decode(g.uri),g.manual,arcadeCategories);}
    String launchConfig(Game g){return LibraryPlatforms.launchConfig(g.system,librarySystem(g),id->prefs.contains("ra:"+id)||prefs.contains("pkg:"+id));}
    void refreshArcadeCategories(){worker.execute(()->{try{RomDatabase index=new RomDatabase();index.tsv(getAssets().open("databases/fbneo.tsv"),"FBNeo 平台索引");index.clones.load(getAssets().open("databases/arcade-clones.tsv"));java.io.File[] dats=new java.io.File(getFilesDir(),"rom-dat").listFiles();if(dats!=null)for(java.io.File dat:dats)if(dat.getName().endsWith(".xml"))try(java.io.InputStream in=new java.io.FileInputStream(dat)){RomDatabase custom=new RomDatabase();custom.xml(in,dat.getName().substring(0,dat.getName().length()-4),"用户 DAT");index.clones.parents.putAll(custom.clones.parents);}catch(Exception invalid){new RomAccess(this).diagnostic("clone_dat_failed file="+dat.getName()+" reason="+invalid.getMessage());}arcadeCategories=index;runOnUiThread(()->{if(!isDestroyed()&&!showingStartup&&!scanning&&!preparingRom)render();});}catch(Exception e){new RomAccess(this).diagnostic("arcade_categories_failed\n"+android.util.Log.getStackTraceString(e));}});}
    void openGame(Game g){if(g.uri.isEmpty()||smartImport.advanced())detail(g);else launch(g);}
    void launch(Game g){if(scanning||preparingRom||resetting||resetCleanupRunning){toast("请先完成当前任务");return;}smartImport.launch(g);}
    String sourceUri(Game g){return prefs.getString("source:"+g.uri,g.uri);}
    void launchConfigured(Game g){
        if(preparingRom||scanning||resetting||resetCleanupRunning){toast("请先完成或取消当前任务");return;}
        if(g.system.equals("待分类")){toast("请先通过 管理 → 更改游戏平台 设置平台");manageGame(g);return;}
        String config=launchConfig(g);boolean retro=prefs.getBoolean("ra:"+config,false);
        String pkg=prefs.getString((retro?"ra:pkg:":"pkg:")+config,"");
        if(pkg.isEmpty()){toast("请先配置 "+librarySystem(g)+" 模拟器");platformSettings(librarySystem(g));return;}
        if(!installed(pkg)){smartImport.missing(librarySystem(g),g,"所选模拟器未安装："+pkg);return;}
        prepareAndLaunch(g,pkg,retro,config);
    }
    void prepareAndLaunch(Game g,String pkg,boolean retro,String config){
        preparingRom=true;
        final RomPreparation task=new RomPreparation();preparationTask=task;
        LinearLayout content=new LinearLayout(this);content.setOrientation(LinearLayout.VERTICAL);content.setPadding(dp(20),dp(12),dp(20),dp(12));
        TextView detail=label("读取 ROM 信息…",14,MUTED);detail.setMaxLines(5);detail.setEllipsize(android.text.TextUtils.TruncateAt.MIDDLE);content.addView(detail);
        ProgressBar bar=new ProgressBar(this,null,android.R.attr.progressBarStyleHorizontal);bar.setIndeterminate(true);content.addView(bar,new LinearLayout.LayoutParams(-1,dp(12)));
        AlertDialog progress=new DeckDialogBuilder(this).setTitle("正在准备游戏").setView(content).setCancelable(false).setNegativeButton("取消",(d,w)->cancelPreparation(task,"准备已取消",false)).show();
        preparationDialog=progress;
        preparationTick=new Runnable(){public void run(){if(preparationTask!=task)return;String timeout=task.timeout();if(timeout!=null){cancelPreparation(task,timeout,true);return;}detail.setText(task.stage+"\n已处理 "+String.format(Locale.ROOT,"%.1f",task.bytes/1048576.0)+(task.expected>0?" / "+String.format(Locale.ROOT,"%.1f",task.expected/1048576.0):"")+" MB · "+task.elapsed()/1000+" 秒");bar.setIndeterminate(task.expected<=0);if(task.expected>0){bar.setMax(1000);bar.setProgress((int)Math.min(1000,task.bytes*1000/task.expected));}startupHandler.postDelayed(this,500);}};
        startupHandler.post(preparationTick);
        boolean force=prefs.getBoolean("ra:copy:"+config,Build.VERSION.SDK_INT>=29);
        String core=prefs.getString("ra:customCore:"+config,"");if(retro&&core.isEmpty())core=prefs.getString("ra:core:"+config,RetroArchCores.file(RetroArchCores.forPlatform(g.system)[0][1]));
        final String selectedCore=core;
        preparationThread=trackedThread(()->{
            RomAccess.Prepared prepared=null;String error=null;LaunchCheck.Code failureCode=LaunchCheck.Code.ROM_UNREADABLE;
            try{RomAccess access=new RomAccess(this,task);if(retro){CoreCompatibility compatible=new CoreCompatibility();compatible.load(getAssets().open("databases/core-formats.tsv"));RomAccess.Node metadata=access.node(Uri.parse(sourceUri(g)),g.parentId,null);String problem=compatible.problem(metadata.name,selectedCore);if(problem!=null)throw new LaunchCheck.Failure(LaunchCheck.Code.ROM_INCOMPATIBLE,problem);task.stage("检查模拟器核心");EmulatorCatalog.Availability coreState=new AndroidEmulators(this).core(pkg,selectedCore);access.diagnostic("core_check "+coreState+" path="+new AndroidEmulators(this).corePath(pkg,selectedCore));if(coreState==EmulatorCatalog.Availability.MISSING)throw new LaunchCheck.Failure(LaunchCheck.Code.CORE_MISSING,"所选核心文件未安装："+selectedCore+"。请在 RetroArch 下载此核心，或重新选择模拟器。");task.stage("检查 BIOS 配置");new LaunchAdvanced(this).checkBios(g.system,selectedCore,task);}prepared=access.prepare(Uri.parse(sourceUri(g)),g.parentId,retro,force,g.system);}
            catch(Exception e){android.util.Log.e("SnkwzDeck","ROM preparation failed",e);new RomAccess(this).diagnostic("prepare_failed source="+g.uri+"\n"+android.util.Log.getStackTraceString(e));if(e instanceof LaunchCheck.Failure)failureCode=((LaunchCheck.Failure)e).code;error=e instanceof SecurityException?"目录读取权限已失效，请重新导入原目录授权。":e.getMessage();}
            final RomAccess.Prepared rom=prepared;final String failure=error;final LaunchCheck.Code code=failureCode;
            runOnUiThread(()->{
                if(preparationTask!=task||task.reason!=null)return;if(isFinishing()||isDestroyed()){finishPreparation();return;}
                if(rom==null){finishPreparation();new DeckDialogBuilder(this).setTitle(LaunchCheck.title(code)).setMessage(failure==null?"无法读取游戏文件":failure).setPositiveButton("重新授权目录",(d,w)->importFolder()).setNeutralButton("重新选择模拟器",(d,w)->smartImport.choose(librarySystem(g),g)).setNegativeButton("返回",null).show();return;}
                final Intent intent;try{intent=new AndroidEmulators(this).intent(pkg,retro,selectedCore,rom,prefs.getString("emu:extras:"+config,""));}catch(Exception invalid){finishPreparation();new DeckDialogBuilder(this).setTitle("启动参数无效").setMessage(invalid.getMessage()).setPositiveButton("修改",(d,w)->new LaunchAdvanced(this).extras(config)).setNegativeButton("返回",null).show();return;}
                new RomAccess(this).diagnostic("intent package="+pkg+" platform="+g.system+" category="+librarySystem(g)+" config="+config+" ROM="+rom.path+" uri="+rom.uri+" core="+selectedCore+" grants="+rom.grants.size());
                Runnable dispatch=()->{if(preparationTask!=task||task.reason!=null)return;finishPreparation();if(isFinishing()||isDestroyed()){RootInputService.stop(this);return;}
                try{inputEmulatorLaunched=true;startActivity(intent);new RomAccess(this).diagnostic("intent_dispatched package="+pkg+" ROM="+rom.path);}catch(ActivityNotFoundException|SecurityException e){inputEmulatorLaunched=false;
                    RootInputService.stop(this);new RomAccess(this).diagnostic("intent_failed package="+pkg+" exception="+android.util.Log.getStackTraceString(e));
                    new DeckDialogBuilder(this).setTitle("模拟器启动失败").setMessage("启动失败："+e.getClass().getSimpleName()+" · "+e.getMessage()+"\n所选模拟器的启动 Activity 不可用或读取授权被拒绝。可以重新选择模拟器；核心/BIOS 是否可用请查看模拟器内的错误与启动日志。")
                        .setPositiveButton("重新选择",(d,w)->smartImport.choose(librarySystem(g),g)).setNeutralButton("打开模拟器",(d,w)->{Intent open=getPackageManager().getLaunchIntentForPackage(pkg);if(open!=null)startActivity(open);else toast("找不到模拟器");}).setNegativeButton("返回",null).show();
                }};
                if(!prefs.getBoolean("rootinput:enabled",false)){dispatch.run();return;}
                try{task.stage("建立游戏连发手柄");}catch(java.io.IOException e){cancelPreparation(task,e.getMessage(),true);return;}
                android.os.ResultReceiver ready=new android.os.ResultReceiver(startupHandler){protected void onReceiveResult(int code,Bundle result){if(preparationTask!=task||task.reason!=null)return;if(code==1)dispatch.run();else{RootInputService.stop(MainActivity.this);finishPreparation();new DeckDialogBuilder(MainActivity.this).setTitle("游戏连发未启动").setMessage(result.getString("detail","输入服务启动失败")+"\n可查看 Root 输入日志定位原因，或使用普通手柄进入游戏。").setPositiveButton("输入日志",(d,w)->new RootInputSettings(MainActivity.this).logs()).setNegativeButton("返回",null).setNeutralButton("普通手柄进入",(d,w)->{if(isDestroyed()||isFinishing()||preparingRom||scanning)return;preparationTask=task;dispatch.run();}).show();}}};
                try{RootInputService.start(this,pkg,ready);}catch(Exception e){Bundle detailError=new Bundle();detailError.putString("detail",e.getMessage());ready.send(0,detailError);}
                startupHandler.postDelayed(()->{if(preparationTask==task&&task.reason==null){RootInputService.stop(this);Bundle timeout=new Bundle();timeout.putString("detail","建立连发手柄超过 20 秒，请检查 Root 授权和输入日志");ready.send(0,timeout);}},20000);
            });
        },"rom-prepare");preparationThread.setDaemon(true);preparationThread.start();
    }
    void finishPreparation(){if(preparationTick!=null)startupHandler.removeCallbacks(preparationTick);preparationTick=null;preparingRom=false;preparationTask=null;preparationThread=null;if(preparationDialog!=null)preparationDialog.dismiss();preparationDialog=null;}
    void cancelPreparation(RomPreparation task,String reason,boolean error){if(preparationTask!=task)return;task.cancel(reason);RootInputService.stop(this);if(preparationThread!=null)preparationThread.interrupt();new RomAccess(this).diagnostic("prepare_stopped reason="+reason+" stage="+task.stage+" bytes="+task.bytes+" elapsed_ms="+task.elapsed());finishPreparation();if(error&&!isFinishing()&&!isDestroyed())new DeckDialogBuilder(this).setTitle("无法准备 ROM").setMessage(reason+"\n请检查 SD 卡是否可读，必要时重新授权游戏目录。详细阶段已记录到“启动日志”。").setPositiveButton("启动日志",(d,w)->showRomLogs()).setNegativeButton("返回",null).show();}
    String nameStats(){int total=0,matched=0;for(Game g:games){if(g.metadata||g.companion||g.supportOnly)continue;total++;if(PegasusMedia.chineseTitle(chineseTitle(g)))matched++;}return "总游戏数 "+total+" · 中文已匹配 "+matched+" · 未匹配 "+(total-matched);}
    void nameLanguage(){String[] labels={"简体中文","英文","自动（跟随系统语言）"};String[] values={"cn","en","auto"};int selected=Arrays.asList(values).indexOf(prefs.getString("nameLanguage","cn"));new DeckDialogBuilder(this).setTitle("游戏名称显示语言").setSingleChoiceItems(labels,Math.max(0,selected),(d,n)->{prefs.edit().putString("nameLanguage",values[n]).apply();d.dismiss();render();}).setNegativeButton("返回",null).show();}
    void showNameNotice(){worker.execute(()->{String notice;try(java.io.InputStream in=getAssets().open("databases/rom-name-cn-NOTICE.txt")){java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream();byte[] bytes=new byte[8192];int n;while((n=in.read(bytes))!=-1)out.write(bytes,0,n);notice=out.toString("UTF-8");}catch(Exception e){notice="数据声明读取失败："+e.getMessage();}final String text=notice;runOnUiThread(()->{if(!isDestroyed())new DeckDialogBuilder(this).setTitle("ROM Name CN 数据来源与声明").setMessage(text).setPositiveButton("关闭",null).show();});});}
    boolean matchingNames;
    String resolveNameFilename(Game g)throws Exception{
        if(g.romFilename!=null&&!g.romFilename.isEmpty())return g.romFilename;
        String known=RomNameFile.fromUri(g.uri);if(known!=null)return known;
        RomPreparation task=new RomPreparation(3000,3000);RomAccess access=new RomAccess(this,task);
        FutureTask<String> query=new FutureTask<>(()->{try(Cursor cursor=access.query(Uri.parse(sourceUri(g)),new String[]{android.provider.OpenableColumns.DISPLAY_NAME},null,null,null)){if(cursor!=null&&cursor.moveToFirst())return cursor.getString(0);return null;}});
        Thread thread=trackedThread(query,"rom-name-metadata");thread.setDaemon(true);thread.start();
        try{return query.get(3,TimeUnit.SECONDS);}finally{task.cancel("ROM 名称元数据查询已结束");query.cancel(true);}
    }
    void refreshChineseNames(){
        if(matchingNames){toast("正在匹配中文名称");return;}matchingNames=true;
        ArrayList<Game> snapshot=new ArrayList<>();for(Game g:games){if(g.metadata||g.companion||g.supportOnly)continue;Game copy=new Game(g.name,g.system,g.uri);copy.romFilename=g.romFilename;copy.metadataTitle=g.metadataTitle;copy.metadataEnglishTitle=g.metadataEnglishTitle;snapshot.add(copy);}
        String language=prefs.getString("nameLanguage","cn");Locale locale=getResources().getConfiguration().getLocales().get(0);
        worker.execute(()->{try(ChineseNameStore store=new ChineseNameStore(this);ChineseNameLog report=new ChineseNameLog(this,"existing_library_no_rom_scan")){
            for(Game g:snapshot){String reason="精确键未命中";try{g.romFilename=resolveNameFilename(g);}catch(Exception e){reason="无法读取真实文件名："+e.getClass().getSimpleName()+"："+e.getMessage();}
                ChineseNames.Match m=ChineseNames.match(store,g.system,g.romFilename,g.name,g.metadataEnglishTitle!=null?g.metadataEnglishTitle:g.metadataTitle);if(m!=null){g.cnName=m.cn;g.enName=m.en;reason="MAME Name/平台精确索引命中";}
                report.item(g.uri,g.system,g.romFilename,g.name,m,ChineseNames.display(g.name,ChineseNames.preferredChinese(g.system,g.cnName,g.metadataTitle),g.metadataEnglishTitle!=null?g.metadataEnglishTitle:g.enName,language,locale),reason);
            }
            final int success=report.success,failed=report.failed;runOnUiThread(()->{matchingNames=false;if(isDestroyed()||resetting||resetCleanupRunning)return;Map<String,Game> matches=new HashMap<>();for(Game g:snapshot)matches.put(g.uri,g);for(Game g:games){Game copy=matches.get(g.uri);if(copy!=null&&g.name.equals(copy.name)&&g.system.equals(copy.system)){g.romFilename=copy.romFilename;g.cnName=copy.cnName;g.enName=copy.enName;}}save();if(!showingStartup&&!scanning)populate();toast("名称重新匹配：成功 "+success+" · 失败 "+failed+"（未扫描 ROM）");});
        }catch(Exception e){new RomAccess(this).diagnostic("chinese_names_failed\n"+android.util.Log.getStackTraceString(e));runOnUiThread(()->{matchingNames=false;if(!isDestroyed())toast("中文名称加载失败："+e.getMessage());});}});
    }
    void settings(){
        if(resetting||resetCleanupRunning){toast("路径清理任务尚未结束");return;}
        String[] systems=Arrays.copyOfRange(platforms,1,platforms.length-1);
        new DeckDialogBuilder(this).setTitle("模拟器设置").setItems(systems,(d,n)->{
            if(smartImport.advanced())new LaunchAdvanced(this).show(systems[n]);else smartImport.choose(systems[n],null);
        }).setNegativeButton("返回",null).show();
    }
    void generalSettings(){
        if(resetting||resetCleanupRunning){toast("路径清理任务尚未结束");return;}
        String[] items={"游戏库 → 封面显示设置","游戏名称显示语言","中文名称匹配统计","重新匹配中文名称（不扫描 ROM）","中文数据来源与声明","前端皮肤与文字显示","启动日志","重置路径","只显示主 ROM："+(prefs.getBoolean("library:mainRomOnly",false)?"开":"关")};
        new DeckDialogBuilder(this).setTitle("通用设置").setItems(items,(d,n)->{
            if(n==0)new CoverGridSettings(this).show();else if(n==1)nameLanguage();
            else if(n==2)new DeckDialogBuilder(this).setTitle("中文名称匹配统计").setMessage(nameStats()+"\n统计包含本地数据库、天马和 EmulationStation 中文标签；不计 BIOS/配套文件。").setPositiveButton("关闭",null).show();
            else if(n==3)refreshChineseNames();else if(n==4)showNameNotice();else if(n==5)skinSettings.show();
            else if(n==6)showRomLogs();else if(n==7)confirmPathReset();else mainRomSetting();
        }).setNegativeButton("返回",null).show();
    }
    void mainRomSetting(){
        boolean enabled=prefs.getBoolean("library:mainRomOnly",false);
        new DeckDialogBuilder(this).setTitle("只显示主 ROM").setMessage("开启后隐藏数据库确认的街机克隆版、地区版和改版，即使未导入主 ROM 也会隐藏副 ROM。无法确认主副关系的游戏保留。仅影响列表、搜索和收藏页显示，不删除文件、游戏记录或收藏；关闭立即恢复。")
            .setSingleChoiceItems(new String[]{"关 · 显示全部可玩版本","开 · 只显示主 ROM"},enabled?1:0,(d,n)->{prefs.edit().putBoolean("library:mainRomOnly",n==1).apply();d.dismiss();populate();})
            .setNegativeButton("返回",null).show();
    }
    void confirmPathReset(){
        if(scanning||preparingRom||resetting||resetCleanupRunning||!ioThreads.isEmpty()){toast("扫描或启动任务尚未退出，请完成或取消后再清理；若存储设备无响应，请重启软件后重试。");return;}
        new DeckDialogBuilder(this).setTitle("一键重置路径")
            .setMessage("将清空游戏列表与收藏、ROM/封面目录记录和授权、各平台模拟器及核心路径配置，删除应用生成的 ROM 启动副本和扫描缓存。\n\nSD 卡和内部存储的原游戏、imgs/media 封面、RetroArch 核心及存档会保留。导入的 DAT 数据库和界面样式也会保留。\n\n清理后需要重新导入目录、配置模拟器。请先退出正在运行的游戏。")
            .setPositiveButton("确认重置",(d,w)->resetPaths()).setNegativeButton("取消",null).show();
    }
    void resetPaths(){
        if(scanning||preparingRom||resetting||resetCleanupRunning||!ioThreads.isEmpty()){toast("还有任务未退出，请稍后重试");return;}
        resetting=true;resetCleanupRunning=true;coverLoader.close();coverLoader=new CoverLoader(this);
        RomPreparation task=new RomPreparation(30_000,60_000);AppPathReset job=new AppPathReset(this,prefs,task);resetTask=task;resetJob=job;
        TextView detail=label("正在清理路径配置…",14,MUTED);detail.setPadding(dp(20),dp(15),dp(20),dp(15));
        resetDialog=new DeckDialogBuilder(this).setTitle("正在重置路径").setView(detail).setCancelable(false).setNegativeButton("停止清理",(d,w)->{task.cancel("用户停止清理");finishPathReset(task,job,"清理已停止，已完成的重置不会回滚。");}).show();
        resetTick=new Runnable(){public void run(){if(resetTask!=task)return;long now=System.nanoTime();if(task.elapsed()>=60_000||(now-task.activity)/1_000_000>=30_000){String error="路径清理超时："+task.stage;task.cancel(error);finishPathReset(task,job,error);return;}detail.setText(task.stage+"\n已清理 "+job.files+" 个文件 · "+task.elapsed()/1000+" 秒");startupHandler.postDelayed(this,500);}};startupHandler.post(resetTick);
        // Serialize behind pending game saves so an older snapshot cannot resurrect the library.
        worker.execute(()->{String failure=null;try{job.run();}catch(Exception e){failure=task.reason==null?e.getMessage():task.reason;}String error=failure;new RomAccess(this).diagnostic("path_reset committed="+job.committed+" files="+job.files+" grants="+job.grants+" errors="+job.errors+" failure="+error);runOnUiThread(()->{resetCleanupRunning=false;if(isDestroyed())return;if(resetTask==task)finishPathReset(task,job,error);else if(job.committed){games.clear();platform=0;favorites=false;query="";libraryPage=0;render();}});});
    }
    void finishPathReset(RomPreparation task,AppPathReset job,String error){
        if(resetTask!=task)return;if(resetTick!=null)startupHandler.removeCallbacks(resetTick);resetTick=null;resetTask=null;resetJob=null;resetting=false;if(resetDialog!=null)resetDialog.dismiss();resetDialog=null;
        if(job.committed){games.clear();platform=0;favorites=false;query="";libraryPage=0;}if(isDestroyed()||isFinishing())return;render();
        String message=error==null?job.summary():error+(job.committed?"\n路径和游戏列表已经重置。部分缓存或授权可能尚未清理，请待后台任务退出后再次清理。":"\n请等待后台任务退出，查看是否已完成设置保存，再重试清理。");
        new DeckDialogBuilder(this).setTitle(error==null?(job.errors.isEmpty()?"路径重置完成":"路径已重置，部分清理失败"):"清理未全部完成").setMessage(message).setPositiveButton("关闭",null).show();
    }
    String logTail(String name,int limit,boolean header)throws java.io.IOException{
        java.io.File file=new java.io.File(getFilesDir(),name);if(!file.isFile())return "尚无日志。";try(java.io.RandomAccessFile input=new java.io.RandomAccessFile(file,"r")){long length=input.length();String prefix="";if(header&&length>limit){byte[] start=new byte[(int)Math.min(2000,length)];input.readFully(start);prefix=new String(start,java.nio.charset.StandardCharsets.UTF_8)+"\n…（以下为末尾记录）…\n";}input.seek(Math.max(0,length-limit));byte[] end=new byte[(int)Math.min(length,limit)];input.readFully(end);return prefix+new String(end,java.nio.charset.StandardCharsets.UTF_8);}
    }
    void showRomLogs(){
        TextView text=label("正在读取诊断日志…",11,MUTED);text.setTextIsSelectable(true);text.setPadding(dp(16),dp(8),dp(16),dp(8));ScrollView scroll=new ScrollView(this);scroll.addView(text);
        AlertDialog dialog=new DeckDialogBuilder(this).setTitle("启动与封面日志").setView(scroll).setPositiveButton("关闭",null).show();
        worker.execute(()->{String content;try{content="中文名称匹配日志\n"+logTail("rom-names.log",22000,true)+"\n\n封面匹配日志\n"+logTail("rom-cover.log",20000,true)+"\n\n启动/扫描日志\n"+logTail("rom-launch.log",24000,false);}catch(Exception e){content="日志读取失败："+e.getMessage();}String result=content;runOnUiThread(()->{if(!isDestroyed()&&dialog.isShowing())text.setText(result);});});
    }
    final String[] retroPackages={"com.retroarch", "com.retroarch.aarch64", "com.retroarch.ra32"};
    boolean installed(String pkg){try{getPackageManager().getApplicationInfo(pkg,0);return true;}catch(android.content.pm.PackageManager.NameNotFoundException e){return false;}}
    void platformSettings(String sys){
        new DeckDialogBuilder(this).setTitle(sys+" · 选择模拟器")
            .setItems(new String[]{"RetroArch（直接启动游戏）", "其他模拟器（通用启动）"},(d,n)->{
                if(n==0)retroArchSettings(sys);
                else {EditText input=new EditText(this);input.setSingleLine();input.setText(prefs.getString("pkg:"+sys,""));input.setHint("模拟器包名");
                    new DeckDialogBuilder(this).setTitle(sys+" · 模拟器包名").setView(input)
                        .setPositiveButton("保存",(x,w)->prefs.edit().putBoolean("emu:auto:"+sys,false).putBoolean("ra:"+sys,false).putString("pkg:"+sys,input.getText().toString().trim()).apply()).setNegativeButton("取消",null).show();}
            }).setNegativeButton("返回",null).show();
    }
    void retroArchSettings(String sys){
        String[][] options=RetroArchCores.forPlatform(sys);
        String[] coreNames=new String[options.length+1],coreFiles=new String[options.length];
        for(int i=0;i<options.length;i++){coreNames[i]=options[i][0];coreFiles[i]=RetroArchCores.file(options[i][1]);}
        coreNames[options.length]="其他核心（填写完整路径）";
        LinearLayout form=new LinearLayout(this);form.setOrientation(LinearLayout.VERTICAL);form.setPadding(dp(20),dp(8),dp(20),dp(8));
        String[] versions=new String[retroPackages.length];int[] selected={0};
        String saved=prefs.getString("ra:pkg:"+sys,"");
        for(int i=0;i<retroPackages.length;i++){versions[i]=retroPackages[i]+(installed(retroPackages[i])?" · 已安装":" · 未安装");if(saved.equals(retroPackages[i])||(saved.isEmpty()&&installed(retroPackages[i])))selected[0]=i;}
        form.addView(label("RetroArch 版本",14,MUTED));
        Button packages=button(versions[selected[0]],()->{});form.addView(packages);
        packages.setOnClickListener(v->new DeckDialogBuilder(this).setTitle("选择 RetroArch 版本").setSingleChoiceItems(versions,selected[0],(d,n)->{selected[0]=n;packages.setText(versions[n]);d.dismiss();}).setNegativeButton("取消",null).show());
        int[] chosen={0};String savedCore=prefs.getString("ra:core:"+sys,coreFiles[0]);for(int i=0;i<coreFiles.length;i++)if(savedCore.equals(coreFiles[i]))chosen[0]=i;
        EditText custom=new EditText(this);custom.setSingleLine();custom.setText(prefs.getString("ra:customCore:"+sys,""));custom.setHint("自定义核心完整路径（通常留空）");
        if(!custom.getText().toString().isEmpty())chosen[0]=options.length;
        form.addView(label("核心预设（请先在 RetroArch 安装）",14,MUTED));
        Button cores=button(coreNames[chosen[0]],()->{});form.addView(cores);
        cores.setOnClickListener(v->new DeckDialogBuilder(this).setTitle(sys+" · 选择核心").setSingleChoiceItems(coreNames,chosen[0],(d,n)->{chosen[0]=n;cores.setText(coreNames[n]);if(n<options.length)custom.setText("");d.dismiss();}).setNegativeButton("取消",null).show());
        form.addView(custom);
        CheckBox copy=new CheckBox(this);copy.setText("兼容模式：使用 ROM 启动副本（推荐）");copy.setChecked(prefs.getBoolean("ra:copy:"+sys,Build.VERSION.SDK_INT>=29));form.addView(copy);
        form.addView(label("请先在 RetroArch 中安装并验证所选核心。各平台分别配置；光盘平台可能需要 BIOS。"+(LibraryPlatforms.fbneo(sys)?"\n街机子分类未单独配置时沿用原分类或 FBNeo 配置，保存后独立生效。":""),12,MUTED));
        ScrollView content=new ScrollView(this);content.addView(form);
        AlertDialog dialog=new DeckDialogBuilder(this).setTitle(sys+" · RetroArch 设置").setView(content)
            .setPositiveButton("保存",null).setNegativeButton("取消",null).show();
        dialog.getButton(DialogInterface.BUTTON_POSITIVE).setOnClickListener(v->{
            String pkg=retroPackages[selected[0]],path=custom.getText().toString().trim();
            if((chosen[0]==options.length&&path.isEmpty())||(!path.isEmpty()&&!path.startsWith("/"))){custom.setError("请填写核心完整路径，如 /data/data/包名/cores/核心.so");custom.requestFocus();return;}
            if(!installed(pkg)){toast("所选 RetroArch 未安装，请点版本按钮选择标注“已安装”的版本");return;}
            prefs.edit().putBoolean("emu:auto:"+sys,false).putBoolean("ra:"+sys,true).putString("ra:pkg:"+sys,pkg).putString("ra:core:"+sys,coreFiles[Math.min(chosen[0],coreFiles.length-1)]).putString("ra:customCore:"+sys,path).putBoolean("ra:copy:"+sys,copy.isChecked()).apply();
            dialog.dismiss();toast(sys+" 已连接 RetroArch");
        });
    }
    void toast(String s){Toast.makeText(this,s,Toast.LENGTH_LONG).show();}
    void save(){ArrayList<Game> snapshot=new ArrayList<>(games.size());for(Game g:games){Game copy=new Game(g.name,g.system,g.uri);copy.romFilename=g.romFilename;copy.metadataTitle=g.metadataTitle;copy.metadataEnglishTitle=g.metadataEnglishTitle;copy.cnName=g.cnName;copy.enName=g.enName;copy.coverUri=g.coverUri;copy.coverStamp=g.coverStamp;copy.parentId=g.parentId;copy.evidence=g.evidence;copy.supportOnly=g.supportOnly;copy.companion=g.companion;copy.manual=g.manual;snapshot.add(copy);}worker.execute(()->{JSONArray a=new JSONArray();for(Game g:snapshot){JSONObject o=new JSONObject();try{o.put("name",g.name);o.put("romFilename",g.romFilename);o.put("metadataTitle",g.metadataTitle);o.put("metadataEnglishTitle",g.metadataEnglishTitle);o.put("cnName",g.cnName);o.put("enName",g.enName);o.put("system",g.system);o.put("uri",g.uri);o.put("coverUri",g.coverUri);o.put("coverStamp",g.coverStamp);o.put("parentId",g.parentId);o.put("evidence",g.evidence);o.put("supportOnly",g.supportOnly);o.put("companion",g.companion);o.put("manual",g.manual);a.put(o);}catch(JSONException ignored){}}prefs.edit().putString("games",a.toString()).apply();});}
    void load(){try{JSONArray a=new JSONArray(prefs.getString("games","[]"));for(int i=0;i<a.length();i++){JSONObject o=a.getJSONObject(i);Game g=new Game(o.getString("name"),o.getString("system"),o.getString("uri"));g.romFilename=o.optString("romFilename",null);g.metadataTitle=o.optString("metadataTitle",null);g.metadataEnglishTitle=o.optString("metadataEnglishTitle",null);g.cnName=o.optString("cnName",null);g.enName=o.optString("enName",null);g.coverUri=o.optString("coverUri",null);g.coverStamp=o.optString("coverStamp",null);g.parentId=o.optString("parentId",null);g.evidence=o.optString("evidence",null);g.supportOnly=o.optBoolean("supportOnly",false);g.companion=o.optBoolean("companion",false);g.manual=o.optBoolean("manual",false);games.add(g);}}catch(JSONException e){toast("游戏库读取失败");}}
    Object focusTag(){View focus=root==null?null:root.findFocus();return focus==libraryGrid&&libraryGrid!=null?libraryGrid.focusIdentity():focus==null?null:focus.getTag();}
    boolean belongsToLibrary(View view){while(view!=null){if(view==root)return true;android.view.ViewParent parent=view.getParent();view=parent instanceof View?(View)parent:null;}return false;}
    View firstControl(View view){if(view.isFocusable()&&view.isEnabled()&&view.getVisibility()==View.VISIBLE)return view;if(view instanceof ViewGroup)for(int i=0;i<((ViewGroup)view).getChildCount();i++){View found=firstControl(((ViewGroup)view).getChildAt(i));if(found!=null)return found;}return null;}
    void focusLibrary(Object preferred,boolean force){if(root==null||showingStartup||!hasWindowFocus())return;View current=root.findFocus();if(libraryGrid!=null&&libraryGrid.restore(preferred))return;View next=preferred==null?null:root.findViewWithTag(preferred);if(next!=null&&next.isFocusable()){next.requestFocus();return;}if(!force&&current!=null&&belongsToLibrary(current))return;if(next==null||!next.isFocusable())next=body==null?null:firstControl(body);if(next==null)next=firstControl(root);if(next!=null)next.requestFocus();}
    void navigateLibrary(int key){if(root==null||showingStartup||!hasWindowFocus())return;View current=root.findFocus();if(current==null){focusLibrary(null,true);return;}if(current==libraryGrid&&libraryGrid.move(key))return;int direction=key==GamepadInput.UP?View.FOCUS_UP:key==GamepadInput.DOWN?View.FOCUS_DOWN:key==GamepadInput.LEFT?View.FOCUS_LEFT:View.FOCUS_RIGHT;View next=FocusFinder.getInstance().findNextFocus(root,current,direction);if(next!=null)next.requestFocus();}
    public boolean dispatchKeyEvent(KeyEvent e){if(e.getRepeatCount()==0&&(KeyEvent.isGamepadButton(e.getKeyCode())||e.isFromSource(InputDevice.SOURCE_DPAD)))android.util.Log.d("SnkwzGamepad","library key="+e.getKeyCode()+" action="+e.getAction()+" device="+e.getDeviceId());int action=GamepadInput.action(e.getKeyCode());if(showingStartup){if(action!=0&&e.getAction()==KeyEvent.ACTION_DOWN&&e.getRepeatCount()==0)dismissStartup();return action!=0||super.dispatchKeyEvent(e);}
        if(e.getKeyCode()==KeyEvent.KEYCODE_BUTTON_Y&&root!=null&&root.findFocus()==libraryGrid){if(e.getAction()==KeyEvent.ACTION_DOWN&&e.getRepeatCount()==0)libraryGrid.manage();return true;}
        if(action==0)return super.dispatchKeyEvent(e);if(e.getAction()!=KeyEvent.ACTION_DOWN)return true;
        if(action>=GamepadInput.UP&&action<=GamepadInput.RIGHT){navigateLibrary(action);return true;}if(e.getRepeatCount()>0)return true;
        if(action==GamepadInput.LEFT_TAB||action==GamepadInput.RIGHT_TAB){controllerMotion.stop();platform=(platform+(action==GamepadInput.LEFT_TAB?-1:1)+libraryPlatforms.length)%libraryPlatforms.length;libraryPage=0;render();return true;}
        if(action==GamepadInput.BACK){View current=root==null?null:root.findFocus();if(current instanceof EditText){((android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).hideSoftInputFromWindow(current.getWindowToken(),0);current.clearFocus();focusLibrary(null,true);return true;}new DeckDialogBuilder(this).setTitle("退出 SnkwzDeck？").setPositiveButton("退出",(d,w)->finish()).setNegativeButton("继续",null).show();return true;}
        if(root!=null&&root.findFocus()==null)focusLibrary(null,true);View current=root==null?null:root.findFocus();
        if(action==GamepadInput.CONFIRM&&current==libraryGrid){libraryGrid.confirm();return true;}if(action==GamepadInput.FAVORITE&&current==libraryGrid){libraryGrid.favorite();return true;}
        if(action==GamepadInput.CONFIRM&&current!=null){if(current instanceof EditText){current.performClick();((android.view.inputmethod.InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).showSoftInput(current,0);}else current.performClick();return true;}
        if(action==GamepadInput.FAVORITE&&current!=null){current.performLongClick();return true;}return super.dispatchKeyEvent(e);
    }
    public boolean dispatchGenericMotionEvent(MotionEvent event){if(!showingStartup&&controllerMotion.handle(event))return true;return super.dispatchGenericMotionEvent(event);}
    public void onWindowFocusChanged(boolean focused){super.onWindowFocusChanged(focused);if(!focused)controllerMotion.stop();else if(root!=null&&!showingStartup)root.post(()->focusLibrary(null,false));}
    public void onRequestPermissionsResult(int code,String[] permissions,int[] results){super.onRequestPermissionsResult(code,permissions,results);if(code==737)new RootInputSettings(this).permissionResult(results.length>0&&results[0]==android.content.pm.PackageManager.PERMISSION_GRANTED);}
    boolean inputEmulatorLaunched;
    protected void onResume(){super.onResume();if(inputEmulatorLaunched){inputEmulatorLaunched=false;RootInputService.stop(this);}}
    protected void onPause(){controllerMotion.stop();super.onPause();}
    @Override protected void onSaveInstanceState(Bundle out){super.onSaveInstanceState(out);out.putInt("platform",platform);out.putString("query",query);out.putBoolean("favorites",favorites);out.putString("gridScope",libraryScope);Object focus=focusTag();if(focus instanceof String)out.putString("gridFocus",(String)focus);if(libraryGrid!=null){LibraryGrid.Viewport viewport=libraryGrid.viewport();out.putParcelable("gridState",viewport.state);out.putInt("gridCursor",viewport.cursor);}}
    protected void onDestroy(){controllerMotion.stop();if(smartImport!=null)smartImport.close();if(skinSettings!=null)skinSettings.close();if(resetTask!=null)resetTask.cancel("页面已关闭，清理停止");if(resetTick!=null)startupHandler.removeCallbacks(resetTick);if(resetDialog!=null)resetDialog.dismiss();if(scanControl!=null){scanControl.cancel();if(scanThread!=null)scanThread.interrupt();finishScan();}if(preparationTask!=null)cancelPreparation(preparationTask,"页面已关闭，准备已取消",false);startupHandler.removeCallbacks(finishStartup);if(libraryFilter!=null)libraryFilter.cancel(true);libraryWorker.shutdownNow();worker.shutdown();if(coverLoader!=null)coverLoader.close();super.onDestroy();}
}
