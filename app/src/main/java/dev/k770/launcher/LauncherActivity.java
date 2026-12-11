package dev.k770.launcher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.Drawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.text.Editable;
import android.text.TextWatcher;
import android.text.InputType;
import android.view.Gravity;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.view.WindowInsets;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import java.text.SimpleDateFormat;
import java.util.*;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** A native HOME shell: every primary action is reachable with physical keys. */
public final class LauncherActivity extends Activity {
    private SharedPreferences prefs;
    private LinearLayout root, body;
    private TextView status, heading, clock, date, softLeft;
    private GridView grid;
    private ListView list;
    private EditText search;
    private String screen = "home";
    private String query = "";
    private int selection;
    private boolean green;
    private boolean large;
    private boolean resumed;
    private int captureKey;
    private AlertDialog keyDialog;
    private AlertDialog activeDialog;
    private String editorType;
    private EditText editorFirst, editorSecond;
    private final Deque<String> history = new ArrayDeque<>();
    private final List<Row> rows = new ArrayList<>();
    private List<AppCatalog.Entry> apps = new ArrayList<>();
    private List<AppCatalog.Entry> shownApps = new ArrayList<>();
    private final ExecutorService worker = Executors.newSingleThreadExecutor();
    private final Handler handler = new Handler(Looper.getMainLooper());
    private int loadGeneration;
    private static final String[] MENU_IDS = {"entertainment","internet","camera","messaging","media","files","organizer","contacts","radio","calls","apps","settings"};
    private static final String[] MENU_NAMES = {"Entertainment","Internet","Camera","Messaging","Media player","File manager","Organizer","Contacts","Radio & audio","Calls","Applications","Settings"};
    private final Runnable ticker = new Runnable() { public void run() { updateStatus(); if(resumed) handler.postDelayed(this, 1000); } };

    @Override public void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("launcher", MODE_PRIVATE);
        green = prefs.getBoolean("green",false); large = prefs.getBoolean("large",false);
        if(state != null) {
            screen = state.getString("screen","home"); selection = state.getInt("selection",0); query=state.getString("query","");
            String[] stack=state.getStringArray("history"); if(stack!=null) Collections.addAll(history,stack);
        }
        render();
        if(state!=null && state.getString("editor")!=null) openEditor(state.getString("editor"),state.getString("first",""),state.getString("second",""));
    }
    @Override protected void onResume() { super.onResume(); resumed=true; handler.removeCallbacks(ticker); ticker.run(); loadApps(); }
    @Override protected void onPause() { resumed=false; handler.removeCallbacks(ticker); super.onPause(); }
    @Override protected void onDestroy() { dismissDialogs(); handler.removeCallbacksAndMessages(null); worker.shutdownNow(); super.onDestroy(); }
    @Override protected void onNewIntent(Intent intent) { super.onNewIntent(intent); setIntent(intent); home(); }
    @Override protected void onActivityResult(int request,int result,Intent data) {
        super.onActivityResult(request,result,data); PhoneBridge.handleActivityResult(this,request,result,data);
    }
    @Override protected void onSaveInstanceState(Bundle out) {
        super.onSaveInstanceState(out); rememberSelection(); out.putString("screen",screen); out.putInt("selection",selection);
        out.putString("query",query); out.putStringArray("history",history.toArray(new String[0]));
        if(editorType!=null && editorFirst!=null){out.putString("editor",editorType);out.putString("first",editorFirst.getText().toString());if(editorSecond!=null)out.putString("second",editorSecond.getText().toString());}
    }
    private void loadApps() {
        final int generation=++loadGeneration;
        worker.execute(() -> {
            List<AppCatalog.Entry> loaded=AppCatalog.load(this);
            handler.post(() -> { if(isDestroyed() || generation!=loadGeneration) return; apps=loaded; if(screen.equals("apps") || screen.equals("favourites")) refreshApps(); });
        });
    }
    private int dp(float v) { return Math.round(v*getResources().getDisplayMetrics().density); }
    private int textSize(int base) { return large ? base+2 : base; }
    private TextView text(String value,int sp) {
        TextView t=new TextView(this); t.setText(value); t.setTextColor(RetroTheme.TEXT); t.setTextSize(textSize(sp)); t.setGravity(Gravity.CENTER_VERTICAL); return t;
    }
    private void rememberSelection() {
        if(grid!=null && grid.getSelectedItemPosition()>=0) selection=grid.getSelectedItemPosition();
        if(list!=null && list.getSelectedItemPosition()>=0) selection=list.getSelectedItemPosition();
    }
    private void go(String next) { rememberSelection(); history.push(screen+":"+selection); screen=next; selection=0; query=""; render(); }
    private void home() { history.clear(); screen="home"; selection=0; query=""; render(); }
    @Override public void onBackPressed() {
        if(search!=null && !query.isEmpty()) {search.setText(""); return;}
        if(history.isEmpty()) {home(); return;}
        String old=history.pop(); int split=old.lastIndexOf(':'); screen=old.substring(0,split); selection=Integer.parseInt(old.substring(split+1)); query=""; render();
    }
    private void render() {
        dismissDialogs();
        grid=null; list=null; search=null; clock=null; date=null; heading=null;
        root=new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL); root.setBackground(RetroTheme.wallpaper(green));
        root.setPadding(dp(6),0,dp(6),0); root.setFitsSystemWindows(true);
        setContentView(root);
        // API 26-29 use decor insets. Target 35 uses edge-to-edge on newer Android.
        if(android.os.Build.VERSION.SDK_INT >= 30) root.setOnApplyWindowInsetsListener((v,insets) -> { android.graphics.Insets bars=insets.getInsets(WindowInsets.Type.systemBars() | WindowInsets.Type.displayCutout()); v.setPadding(dp(6)+bars.left,bars.top,dp(6)+bars.right,bars.bottom); return insets; });
        status=text("",11); status.setGravity(Gravity.CENTER); status.setPadding(0,dp(3),0,dp(3)); root.addView(status,new LinearLayout.LayoutParams(-1,dp(24)));
        if(!screen.equals("home")) {
            heading=text(title(),20); heading.setTypeface(null,Typeface.BOLD); heading.setGravity(Gravity.CENTER); heading.setPadding(0,dp(2),0,dp(5)); root.addView(heading);
        }
        body=new LinearLayout(this); body.setOrientation(LinearLayout.VERTICAL); root.addView(body,new LinearLayout.LayoutParams(-1,0,1));
        if(screen.equals("home")) buildHome();
        else if(screen.equals("menu")) buildMenu();
        else if(screen.equals("apps") || screen.equals("favourites")) buildApps();
        else {buildRows(); buildList();}
        LinearLayout keys=new LinearLayout(this); keys.setGravity(Gravity.CENTER); keys.setPadding(0,dp(3),0,dp(3));
        softLeft=soft(screen.equals("home")?"Calls":screen.equals("apps")||screen.equals("favourites")?"Options":"Home",()->leftAction());
        keys.addView(softLeft,new LinearLayout.LayoutParams(0,dp(34),1));
        keys.addView(soft(screen.equals("home")?"Menu":"Select",()->activate()),new LinearLayout.LayoutParams(0,dp(34),1));
        keys.addView(soft(screen.equals("home")?"Contacts":"Back",()->{if(screen.equals("home"))go("contacts");else onBackPressed();}),new LinearLayout.LayoutParams(0,dp(34),1)); root.addView(keys);
        updateStatus();
    }
    private TextView soft(String label,Runnable action) {
        TextView v=text(label,13); v.setTypeface(null,Typeface.BOLD); v.setGravity(Gravity.CENTER); v.setBackground(focusBackground()); v.setOnClickListener(w->action.run()); v.setFocusable(!screen.equals("menu")&&!screen.equals("home")); return v;
    }
    private Drawable focusBackground() {
        android.graphics.drawable.StateListDrawable d=new android.graphics.drawable.StateListDrawable();
        d.addState(new int[]{android.R.attr.state_pressed},RetroTheme.selection(true,green));
        d.addState(new int[]{android.R.attr.state_focused},RetroTheme.selection(true,green));
        d.addState(new int[]{android.R.attr.state_selected},RetroTheme.selection(true,green));
        d.addState(new int[]{},RetroTheme.selection(false,green)); return d;
    }
    private String title() {
        if(screen.equals("menu"))return "Main menu";
        if(screen.equals("favourites"))return "Favourites";
        for(int i=0;i<MENU_IDS.length;i++) if(MENU_IDS[i].equals(screen))return MENU_NAMES[i];
        if(screen.equals("connectivity"))return "Connectivity";
        if(screen.equals("appearance"))return "Appearance";
        return "K770 Launcher";
    }
    private void buildHome() {
        boolean compact=getResources().getConfiguration().screenHeightDp<400;
        TextView brand=text("K770",compact?15:18); brand.setTypeface(null,Typeface.BOLD); brand.setGravity(Gravity.CENTER); brand.setPadding(0,dp(compact?3:12),0,0); body.addView(brand);
        TextView owner=text(prefs.getString("banner","Sony Ericsson inspired"),13); owner.setGravity(Gravity.CENTER); owner.setTextColor(RetroTheme.MUTED); body.addView(owner);
        LinearLayout timeBox=new LinearLayout(this); timeBox.setOrientation(LinearLayout.VERTICAL); timeBox.setGravity(Gravity.CENTER); body.addView(timeBox,new LinearLayout.LayoutParams(-1,0,1));
        clock=text("",compact?36:54); clock.setGravity(Gravity.CENTER); clock.setTypeface(Typeface.create("sans-serif-light",Typeface.NORMAL)); timeBox.addView(clock);
        date=text("",compact?12:15); date.setGravity(Gravity.CENTER); timeBox.addView(date);
        LinearLayout shortcuts=new LinearLayout(this); shortcuts.setGravity(Gravity.CENTER);
        String[] ids={"messaging","media","apps","organizer"};
        for(String id:ids) {ImageView v=new ImageView(this); v.setImageDrawable(RetroTheme.icon(id)); v.setPadding(dp(6),dp(6),dp(6),dp(6)); v.setContentDescription(titleFor(id)); v.setBackground(focusBackground()); v.setFocusable(true); v.setOnClickListener(w->go(id)); shortcuts.addView(v,new LinearLayout.LayoutParams(dp(compact?36:48),dp(compact?36:48)));}
        body.addView(shortcuts);
        TextView hint=text("↑ Favourites    ↓ Contacts\n← Messaging    Apps →",11); hint.setGravity(Gravity.CENTER); hint.setTextColor(RetroTheme.MUTED); hint.setPadding(0,dp(4),0,dp(8)); body.addView(hint);
        body.setFocusableInTouchMode(true); body.requestFocus();
    }
    private String titleFor(String id) {for(int i=0;i<MENU_IDS.length;i++)if(id.equals(MENU_IDS[i]))return MENU_NAMES[i];return id;}
    private void buildMenu() {
        grid=new GridView(this); grid.setNumColumns(3); grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH); grid.setVerticalSpacing(dp(2)); grid.setHorizontalSpacing(dp(2)); grid.setSelector(android.R.color.transparent); grid.setPadding(0,0,0,0);
        grid.setAdapter(new BaseAdapter(){
            public int getCount(){return 12;} public Object getItem(int p){return MENU_IDS[p];} public long getItemId(int p){return p;}
            public View getView(int p,View old,ViewGroup parent){
                LinearLayout cell=new LinearLayout(LauncherActivity.this); cell.setOrientation(LinearLayout.VERTICAL); cell.setGravity(Gravity.CENTER); cell.setBackground(focusBackground());
                int available=body.getHeight()>0?body.getHeight():dp(304); int height=Math.max(dp(44),available/4-dp(2));
                cell.setLayoutParams(new AbsListView.LayoutParams(-1,height));
                ImageView icon=new ImageView(LauncherActivity.this); icon.setImageDrawable(RetroTheme.icon(MENU_IDS[p])); cell.addView(icon,new LinearLayout.LayoutParams(dp(38),0,1));
                TextView label=text(MENU_NAMES[p],10);label.setGravity(Gravity.CENTER);label.setMaxLines(2);cell.addView(label,new LinearLayout.LayoutParams(-1,dp(height<dp(60)?23:28)));cell.setContentDescription(MENU_NAMES[p]);return cell;
            }
        });
        grid.setOnItemClickListener((p,v,pos,id)->openMenu(pos)); grid.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onItemSelected(AdapterView<?>p,View v,int pos,long id){selection=pos;heading.setText(MENU_NAMES[pos]);}public void onNothingSelected(AdapterView<?>p){}});
        body.addView(grid,new LinearLayout.LayoutParams(-1,-1)); grid.requestFocus(); grid.setSelection(Math.min(selection,11));
        grid.post(()->{if(grid!=null)((BaseAdapter)grid.getAdapter()).notifyDataSetChanged();});
    }
    private void openMenu(int p) {
        String id=MENU_IDS[p]; if(id.equals("files"))startActivity(new Intent(this,FilesActivity.class)); else if(id.equals("camera"))PhoneBridge.open(this,"camera"); else go(id);
    }
    private void buildApps() {
        search=new EditText(this);search.setSingleLine(true);search.setTextColor(Color.WHITE);search.setHintTextColor(RetroTheme.MUTED);search.setHint("Find app · name or T9 digits");search.setTextSize(textSize(14));search.setInputType(InputType.TYPE_CLASS_TEXT);search.setShowSoftInputOnFocus(false);search.setText(query);body.addView(search,new LinearLayout.LayoutParams(-1,dp(42)));
        list=new ListView(this); list.setSelector(RetroTheme.selection(true,green)); list.setDividerHeight(dp(1));body.addView(list,new LinearLayout.LayoutParams(-1,0,1));
        TextView empty=text("No apps match. Clear search or use Options → Refresh.",14);empty.setGravity(Gravity.CENTER);body.addView(empty);list.setEmptyView(empty);
        search.addTextChangedListener(new TextWatcher(){public void beforeTextChanged(CharSequence s,int st,int c,int a){} public void onTextChanged(CharSequence s,int st,int before,int count){query=s.toString();selection=0;refreshApps();}public void afterTextChanged(Editable e){}});
        list.setOnItemClickListener((p,v,pos,id)->shownApps.get(pos).launch(this));list.setOnItemLongClickListener((p,v,pos,id)->{list.setSelection(pos);appOptions();return true;});
        list.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onItemSelected(AdapterView<?>p,View v,int pos,long id){selection=pos;}public void onNothingSelected(AdapterView<?>p){}});
        refreshApps(); list.requestFocus();
    }
    private Set<String> favourites() {return new HashSet<>(prefs.getStringSet("favourites",Collections.emptySet()));}
    private void refreshApps() {
        if(list==null || !(screen.equals("apps")||screen.equals("favourites")))return;
        final int keepSelection=selection;
        Set<String> pinned=favourites(); shownApps=new ArrayList<>();
        for(AppCatalog.Entry app:apps)if((!screen.equals("favourites")||pinned.contains(NavigationModel.componentId(app.packageName,app.className)))&&NavigationModel.matches(app.label,query))shownApps.add(app);
        final Set<String> marked=pinned;
        list.setAdapter(new BaseAdapter(){public int getCount(){return shownApps.size();} public Object getItem(int p){return shownApps.get(p);}public long getItemId(int p){return p;}
            public View getView(int p,View old,ViewGroup parent){AppCatalog.Entry app=shownApps.get(p);return rowView(app.label+(marked.contains(NavigationModel.componentId(app.packageName,app.className))?" ★":""),app.icon(LauncherActivity.this));}});
        if(!shownApps.isEmpty()) list.setSelection(Math.min(keepSelection,shownApps.size()-1));
    }
    private void appOptions() {
        int pos=list==null?-1:list.getSelectedItemPosition(); if(pos<0)pos=selection;
        final AppCatalog.Entry app=pos>=0&&pos<shownApps.size()?shownApps.get(pos):null;
        String[] choices=app==null?new String[]{"Search apps","Refresh apps","Show all applications"}:new String[]{favourites().contains(NavigationModel.componentId(app.packageName,app.className))?"Remove favourite":"Add favourite","App information","Search apps","Refresh apps","Show all applications"};
        managed(new AlertDialog.Builder(this).setTitle(app==null?"Applications":app.label).setItems(choices,(d,which)->{
            if(!(screen.equals("apps")||screen.equals("favourites"))||list==null)return;
            String choice=choices[which];
            if(choice.contains("favourite")){Set<String> set=favourites();String id=NavigationModel.componentId(app.packageName,app.className);if(!set.remove(id))set.add(id);prefs.edit().putStringSet("favourites",set).apply();refreshApps();}
            else if(choice.equals("App information")){try{startActivity(new Intent(android.provider.Settings.ACTION_APPLICATION_DETAILS_SETTINGS,android.net.Uri.parse("package:"+app.packageName)));}catch(RuntimeException e){Toast.makeText(this,"App information unavailable",Toast.LENGTH_SHORT).show();}}
            else if(choice.equals("Search apps")&&search!=null){search.requestFocus();search.setShowSoftInputOnFocus(true);((InputMethodManager)getSystemService(INPUT_METHOD_SERVICE)).showSoftInput(search,InputMethodManager.SHOW_IMPLICIT);}
            else if(choice.equals("Refresh apps"))loadApps();else go("apps");
        }).setNegativeButton("Back",null).create());
    }
    private View rowView(String label,Drawable icon) {
        LinearLayout row=new LinearLayout(this);row.setGravity(Gravity.CENTER_VERTICAL);row.setPadding(dp(9),dp(7),dp(7),dp(7));row.setMinimumHeight(dp(48));
        ImageView image=new ImageView(this);image.setImageDrawable(icon);row.addView(image,new LinearLayout.LayoutParams(dp(30),dp(30)));
        TextView t=text(label,16);t.setPadding(dp(12),0,0,0);row.addView(t,new LinearLayout.LayoutParams(0,-2,1));return row;
    }
    private void buildList() {
        list=new ListView(this);list.setSelector(RetroTheme.selection(true,green));list.setDividerHeight(dp(1));
        list.setAdapter(new BaseAdapter(){public int getCount(){return rows.size();}public Object getItem(int p){return rows.get(p);}public long getItemId(int p){return p;}public View getView(int p,View old,ViewGroup parent){Row r=rows.get(p);return rowView(r.label,RetroTheme.icon(r.icon));}});
        list.setOnItemClickListener((p,v,pos,id)->rows.get(pos).action.run());list.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener(){public void onItemSelected(AdapterView<?>p,View v,int pos,long id){selection=pos;}public void onNothingSelected(AdapterView<?>p){}});
        body.addView(list,new LinearLayout.LayoutParams(-1,-1));list.requestFocus();list.setSelection(Math.min(selection,Math.max(0,rows.size()-1)));
    }
    private static final class Row {String label,icon;Runnable action;Row(String l,String i,Runnable a){label=l;icon=i;action=a;}}
    private void add(String label,String icon,Runnable action){rows.add(new Row(label,icon,action));}
    private void bridge(String label,String id){add(label,id,()->PhoneBridge.open(this,id));}
    private void tool(String label,String id){add(label,id,()->startActivity(new Intent(this,ToolsActivity.class).putExtra("tool",id)));}
    private void buildRows() {
        rows.clear();
        switch(screen) {
            case "messaging": bridge("Inbox & conversations","messages");add("Write new message","messaging",()->compose());bridge("Email","email");break;
            case "contacts": bridge("Contact list","contacts");bridge("New contact","new_contact");add("Dial a number","calls",()->dial(""));break;
            case "calls": bridge("Call history","calls");add("Dial a number","calls",()->dial(""));bridge("Contacts","contacts");bridge("Mobile network","network");break;
            case "internet": add("Open browser","internet",()->PhoneBridge.open(this,"browser"));add("Enter web address","internet",()->webAddress());bridge("Wi-Fi","wifi");break;
            case "media": bridge("Music player","music");bridge("Pictures","gallery");bridge("Videos","video");bridge("Sound recorder","recorder");break;
            case "radio": bridge("Music & audio apps","music");bridge("Sound recorder","recorder");add("FM radio applications","radio",()->go("apps"));add("About FM radio","radio",()->info("FM radio","FM radio requires the handset's tuner and a compatible Android app. Open that app from Applications; this launcher cannot add radio hardware."));break;
            case "organizer": bridge("Alarms","alarms");bridge("Calendar","calendar");tool("Notes","notes");tool("Calculator","calculator");tool("Stopwatch","stopwatch");bridge("Timer","timer");tool("Unit converter","converter");add("File manager","files",()->startActivity(new Intent(this,FilesActivity.class)));break;
            case "entertainment": add("Applications & games","apps",()->go("apps"));bridge("Music player","music");bridge("Videos","video");bridge("Camera","camera");break;
            case "settings": add("Appearance","settings",()->go("appearance"));add("Connectivity","bluetooth",()->go("connectivity"));bridge("Sound & vibration","sound");bridge("Display","display");add("Hardware softkeys","settings",()->keySettings());bridge("Set as home launcher","home_settings");bridge("Android settings","settings");tool("Keypad guide","help");add("About K770 Launcher","settings",()->info("K770 Launcher 0.2.0","A native Android shell inspired by the Sony Ericsson K770. Original interface code and artwork. Calls, SMS, contacts, camera and media open Android apps. Physical D-pad, centre, back and keypad shortcuts supported. No telephony service or Sony firmware runs inside this app."));break;
            case "connectivity":bridge("Wi-Fi","wifi");bridge("Bluetooth","bluetooth");bridge("Mobile network","network");bridge("Storage","storage");break;
            case "appearance":add("Theme: "+(green?"Emerald":"Classic blue"),"settings",()->{green=!green;prefs.edit().putBoolean("green",green).apply();render();});add("Text: "+(large?"Large":"Standard"),"settings",()->{large=!large;prefs.edit().putBoolean("large",large).apply();render();});add("Standby greeting","notes",()->greeting());add("Clock: "+(prefs.getBoolean("clock24",true)?"24 hour":"12 hour"),"alarm",()->{prefs.edit().putBoolean("clock24",!prefs.getBoolean("clock24",true)).apply();render();});break;
        }
    }
    private void updateStatus() {
        if(status!=null)status.setText(DeviceStatus.label(this));
        Date now=new Date(); if(clock!=null)clock.setText(new SimpleDateFormat(prefs.getBoolean("clock24",true)?"HH:mm":"h:mm a",Locale.getDefault()).format(now));
        if(date!=null)date.setText(new SimpleDateFormat("EEE, d MMM yyyy",Locale.getDefault()).format(now));
    }
    private void dismissDialogs(){if(activeDialog!=null){activeDialog.dismiss();activeDialog=null;}if(keyDialog!=null){keyDialog.dismiss();keyDialog=null;}captureKey=0;editorType=null;editorFirst=null;editorSecond=null;}
    private void managed(AlertDialog dialog){if(activeDialog!=null)activeDialog.dismiss();activeDialog=dialog;dialog.setOnDismissListener(d->{if(activeDialog==dialog){activeDialog=null;editorType=null;editorFirst=null;editorSecond=null;}});dialog.show();}
    private void info(String title,String message){managed(new AlertDialog.Builder(this).setTitle(title).setMessage(message).setPositiveButton("OK",null).create());}
    private EditText input(String hint,int type,String initial){EditText e=new EditText(this);e.setSingleLine(true);e.setHint(hint);e.setInputType(type);e.setText(initial);e.setSelectAllOnFocus(false);e.setShowSoftInputOnFocus(false);return e;}
    private void dial(String initial) {openEditor("dial",initial,"");}
    private void compose(){openEditor("compose","","");}
    private void greeting(){openEditor("greeting",prefs.getString("banner","Sony Ericsson inspired"),"");}
    private void webAddress(){openEditor("web","","");}
    private void openEditor(String type,String first,String second){
        dismissDialogs();editorType=type;
        boolean phone=type.equals("dial")||type.equals("compose");
        final EditText a=input(phone?(type.equals("dial")?"Phone number":"Recipient"):type.equals("web")?"https://example.com":"Standby greeting",phone?InputType.TYPE_CLASS_PHONE:InputType.TYPE_CLASS_TEXT,first);
        editorFirst=a;a.setSelection(a.length());
        LinearLayout box=new LinearLayout(this);box.setOrientation(LinearLayout.VERTICAL);box.setPadding(dp(16),0,dp(16),0);box.addView(a);
        final EditText b=type.equals("compose")?input("Message",InputType.TYPE_CLASS_TEXT,second):null;
        if(b!=null){b.setSingleLine(false);b.setMinLines(3);box.addView(b);editorSecond=b;}
        String title=type.equals("dial")?"Dial number":type.equals("compose")?"Write message":type.equals("greeting")?"Standby greeting":"Web address";
        String positive=type.equals("dial")?"Open dialler":type.equals("compose")?"Open SMS app":type.equals("greeting")?"Save":"Open";
        managed(new AlertDialog.Builder(this).setTitle(title).setView(box).setPositiveButton(positive,(d,w)->{
            String value=a.getText().toString().trim();
            if(type.equals("dial"))PhoneBridge.dial(this,value);
            else if(type.equals("compose"))PhoneBridge.compose(this,value,b.getText().toString());
            else if(type.equals("greeting"))prefs.edit().putString("banner",value).apply();
            else {if(value.isEmpty())return;String url=value.contains(":")?value:"https://"+value;android.net.Uri uri=android.net.Uri.parse(url);if(!"https".equalsIgnoreCase(uri.getScheme())&&!"http".equalsIgnoreCase(uri.getScheme())){Toast.makeText(this,"Enter an http or https address",Toast.LENGTH_SHORT).show();return;}try{startActivity(new Intent(Intent.ACTION_VIEW,uri));}catch(RuntimeException ex){Toast.makeText(this,"No browser available",Toast.LENGTH_SHORT).show();}}
        }).setNegativeButton("Back",null).create());
    }
    private void keySettings(){
        managed(new AlertDialog.Builder(this).setTitle("Hardware softkeys")
                .setItems(new String[]{"Map left softkey","Map right softkey","Reset mappings"},(d,w)->{
            if(w==2){prefs.edit().remove("keyLeft").remove("keyRight").apply();return;}
            captureKey=w+1;
            keyDialog=new AlertDialog.Builder(this).setTitle(w==0?"Left softkey":"Right softkey")
                    .setMessage("Press the hardware key to assign. Back cancels. D-pad, digits and system keys stay reserved.")
                    .setNegativeButton("Cancel",(dlg,x)->captureKey=0).create();
            keyDialog.setOnCancelListener(dlg->captureKey=0);
            keyDialog.setOnKeyListener((dlg,key,event)->{
                if(event.getAction()==KeyEvent.ACTION_UP)return false;
                if(key==KeyEvent.KEYCODE_BACK){captureKey=0;return false;}
                if(reserved(key)){Toast.makeText(this,"This key is reserved",Toast.LENGTH_SHORT).show();return true;}
                String pref=captureKey==1?"keyLeft":"keyRight";
                String other=captureKey==1?"keyRight":"keyLeft";
                if(prefs.getInt(other,-1)==key)prefs.edit().remove(other).apply();
                prefs.edit().putInt(pref,key).apply();captureKey=0;keyDialog.dismiss();return true;
            });
            keyDialog.show();
        }).setNegativeButton("Back",null).create());
    }
    private boolean reserved(int key){return key==KeyEvent.KEYCODE_HOME||key==KeyEvent.KEYCODE_POWER||key==KeyEvent.KEYCODE_BACK||key==KeyEvent.KEYCODE_CALL||key==KeyEvent.KEYCODE_ENDCALL||key==KeyEvent.KEYCODE_ENTER||(key>=KeyEvent.KEYCODE_DPAD_UP&&key<=KeyEvent.KEYCODE_DPAD_CENTER)||(key>=KeyEvent.KEYCODE_0&&key<=KeyEvent.KEYCODE_9)||key==KeyEvent.KEYCODE_STAR||key==KeyEvent.KEYCODE_POUND||key==KeyEvent.KEYCODE_VOLUME_UP||key==KeyEvent.KEYCODE_VOLUME_DOWN;}
    private void leftAction(){if(screen.equals("home"))PhoneBridge.open(this,"calls");else if(screen.equals("apps")||screen.equals("favourites"))appOptions();else home();}
    private void activate(){if(screen.equals("home")){go("menu");return;}rememberSelection();if(grid!=null){openMenu(selection);return;}if(list!=null){if(screen.equals("apps")||screen.equals("favourites")){if(selection>=0&&selection<shownApps.size())shownApps.get(selection).launch(this);}else if(selection>=0&&selection<rows.size())rows.get(selection).action.run();}}
    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        int key=event.getKeyCode();
        if(getWindow().getDecorView().getWindowToken()==null)return super.dispatchKeyEvent(event);
        if(key==KeyEvent.KEYCODE_SOFT_LEFT||key==prefs.getInt("keyLeft",-100)){if(event.getAction()==KeyEvent.ACTION_DOWN&&event.getRepeatCount()==0)leftAction();return true;}
        if(key==KeyEvent.KEYCODE_SOFT_RIGHT||key==prefs.getInt("keyRight",-100)){if(event.getAction()==KeyEvent.ACTION_DOWN&&event.getRepeatCount()==0){if(screen.equals("home"))go("contacts");else onBackPressed();}return true;}
        if(key==KeyEvent.KEYCODE_MENU){if(event.getAction()==KeyEvent.ACTION_DOWN&&event.getRepeatCount()==0)leftAction();return true;}
        if(key==KeyEvent.KEYCODE_CALL){if(event.getAction()==KeyEvent.ACTION_DOWN&&event.getRepeatCount()==0)PhoneBridge.open(this,"dial");return true;}
        if(key==KeyEvent.KEYCODE_ENDCALL){if(event.getAction()==KeyEvent.ACTION_DOWN)home();return true;}
        if(screen.equals("home")) {
            if(key==KeyEvent.KEYCODE_DPAD_CENTER||key==KeyEvent.KEYCODE_ENTER){if(event.getAction()==KeyEvent.ACTION_DOWN&&event.getRepeatCount()==0)go("menu");return true;}
            String target=key==KeyEvent.KEYCODE_DPAD_UP?"favourites":key==KeyEvent.KEYCODE_DPAD_DOWN?"contacts":key==KeyEvent.KEYCODE_DPAD_LEFT?"messaging":key==KeyEvent.KEYCODE_DPAD_RIGHT?"apps":null;
            if(target!=null){if(event.getAction()==KeyEvent.ACTION_DOWN&&event.getRepeatCount()==0)go(target);return true;}
            if(key>=KeyEvent.KEYCODE_0&&key<=KeyEvent.KEYCODE_9||key==KeyEvent.KEYCODE_STAR||key==KeyEvent.KEYCODE_POUND){if(event.getAction()==KeyEvent.ACTION_DOWN&&event.getRepeatCount()==0)dial(key==KeyEvent.KEYCODE_STAR?"*":key==KeyEvent.KEYCODE_POUND?"#":String.valueOf(key-KeyEvent.KEYCODE_0));return true;}
        }
        if(screen.equals("menu")) {
            int shortcut=key>=KeyEvent.KEYCODE_1&&key<=KeyEvent.KEYCODE_9?key-KeyEvent.KEYCODE_1:key==KeyEvent.KEYCODE_STAR?9:key==KeyEvent.KEYCODE_0?10:key==KeyEvent.KEYCODE_POUND?11:-1;
            if(shortcut>=0){if(event.getAction()==KeyEvent.ACTION_DOWN&&event.getRepeatCount()==0)openMenu(shortcut);return true;}
            if(key>=KeyEvent.KEYCODE_DPAD_UP&&key<=KeyEvent.KEYCODE_DPAD_RIGHT){if(event.getAction()==KeyEvent.ACTION_DOWN){rememberSelection();selection=NavigationModel.gridMove(selection,key==KeyEvent.KEYCODE_DPAD_LEFT?-1:key==KeyEvent.KEYCODE_DPAD_RIGHT?1:0,key==KeyEvent.KEYCODE_DPAD_UP?-1:key==KeyEvent.KEYCODE_DPAD_DOWN?1:0,3,12);grid.requestFocus();grid.setSelection(selection);}return true;}
        }
        if((screen.equals("apps")||screen.equals("favourites"))&&search!=null&&!search.hasFocus()&&event.getAction()==KeyEvent.ACTION_DOWN&&event.getUnicodeChar()!=0&&!event.isCtrlPressed()) {
            char c=(char)event.getUnicodeChar();if(Character.isLetterOrDigit(c)){search.requestFocus();search.append(String.valueOf(c));return true;}
        }
        if((key==KeyEvent.KEYCODE_DPAD_CENTER||key==KeyEvent.KEYCODE_ENTER)&&!(getCurrentFocus() instanceof EditText)) {
            // Let focused softkey buttons receive their own click, and lists open their selected row.
            if(getCurrentFocus()==softLeft)return super.dispatchKeyEvent(event);
            if(getCurrentFocus()==list||getCurrentFocus()==grid){if(event.getAction()==KeyEvent.ACTION_DOWN&&event.getRepeatCount()==0)activate();return true;}
        }
        return super.dispatchKeyEvent(event);
    }
}
