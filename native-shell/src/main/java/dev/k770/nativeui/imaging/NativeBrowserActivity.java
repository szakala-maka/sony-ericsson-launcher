package dev.k770.nativeui.imaging;

import android.graphics.Canvas;
import android.net.Uri;
import android.net.http.SslError;
import android.os.Bundle;
import android.webkit.*;
import dev.k770.nativeui.*;
import org.json.*;
import java.io.IOException;
import java.util.*;

/** Local Sony browser chrome with an embedded, restricted WebView rendering engine. */
public final class NativeBrowserActivity extends ImagingActivity {
    private enum Page{HOME,WEB,MENU,ADDRESS,BOOKMARKS,HISTORY,SERVICE,UNAVAILABLE}
    private Page page=Page.HOME;
    private WebView web;
    private final SonyEditor address=new SonyEditor();
    private final ArrayList<String> bookmarks=new ArrayList<>(),history=new ArrayList<>();
    private int selected,scroll;
    private boolean search;
    private String entry="InternetServices",status="",current="";
    private static final String[] OPTIONS={"Enter address","Back","Forward","Stop","Reload","Add bookmark","Bookmarks","History","JavaScript: off","Home"};
    @Override public void onCreate(Bundle state){
        super.onCreate(state);if(ui==null)return;entry=getIntent().getStringExtra("entry");if(entry==null)entry="InternetServices";
        readList("bookmarks",bookmarks);readList("history",history);
        // Some keypad ROMs and minimal AVDs ship without a WebView provider.
        // Provider startup failures must leave a usable native Back screen.
        try{web=new WebView(this);}catch(RuntimeException unavailable){page=Page.UNAVAILABLE;refresh();return;}
        WebSettings settings=web.getSettings();
        settings.setJavaScriptEnabled(false);settings.setAllowFileAccess(false);settings.setAllowContentAccess(false);
        settings.setAllowFileAccessFromFileURLs(false);settings.setAllowUniversalAccessFromFileURLs(false);
        settings.setMixedContentMode(WebSettings.MIXED_CONTENT_NEVER_ALLOW);settings.setSafeBrowsingEnabled(true);
        settings.setSupportMultipleWindows(false);settings.setJavaScriptCanOpenWindowsAutomatically(false);
        settings.setMediaPlaybackRequiresUserGesture(true);settings.setGeolocationEnabled(false);
        settings.setBuiltInZoomControls(false);settings.setDomStorageEnabled(true);settings.setLoadWithOverviewMode(true);settings.setUseWideViewPort(true);
        CookieManager.getInstance().setAcceptThirdPartyCookies(web,false);
        web.setWebViewClient(new WebViewClient(){
            @Override public boolean shouldOverrideUrlLoading(WebView view,WebResourceRequest request){
                if(ImagingAlgorithms.webUrl(request.getUrl().toString())==null){status="Unsupported address";refresh();return true;}return false;
            }
            @Override public boolean shouldOverrideUrlLoading(WebView view,String url){return ImagingAlgorithms.webUrl(url)==null;}
            @Override public void onPageStarted(WebView view,String url,android.graphics.Bitmap icon){current=url;status="Loading";refresh();}
            @Override public void onPageFinished(WebView view,String url){current=url;status="";if(ImagingAlgorithms.webUrl(url)!=null){history.remove(url);history.add(0,url);trim(history,100);writeList("history",history);}refresh();}
            @Override public void onReceivedError(WebView view,WebResourceRequest request,WebResourceError error){if(request.isForMainFrame()){status="Page unavailable";refresh();}}
            @Override public void onReceivedSslError(WebView view,SslErrorHandler handler,SslError error){handler.cancel();status="Secure connection failed";refresh();}
        });
        web.setWebChromeClient(new WebChromeClient(){
            @Override public void onPermissionRequest(PermissionRequest request){request.deny();}
            @Override public void onGeolocationPermissionsShowPrompt(String origin,GeolocationPermissions.Callback callback){callback.invoke(origin,false,false);}
        });
        web.setDownloadListener((url,userAgent,disposition,mime,length)->{status="Download unavailable";refresh();});
        setEngine(web);
        page=("PlayNow".equals(entry)||"TrackID".equals(entry)||"MusicRecognition".equals(entry))?Page.SERVICE:Page.HOME;
        if(state==null&&"InternetServices".equals(entry)){
            String section=getIntent().getStringExtra("section");
            if("address".equals(section)||"search".equals(section)){
                search="search".equals(section);page=Page.ADDRESS;
            }
            if("bookmarks".equals(section))page=Page.BOOKMARKS;
            if("history".equals(section))page=Page.HISTORY;
        }
        if(state!=null){
            address.restore(state.getBundle("editor"));
            String saved=state.getString("page","");
            if("ADDRESS".equals(saved)){page=Page.ADDRESS;search=state.getBoolean("search");}
            else if("BOOKMARKS".equals(saved))page=Page.BOOKMARKS;
            else if("HISTORY".equals(saved))page=Page.HISTORY;
            else if("WEB".equals(saved)||"MENU".equals(saved)){
                String url=state.getString("url");
                if(url!=null&&ImagingAlgorithms.webUrl(url)!=null){address.set(url);page=Page.ADDRESS;}
            }
        }
        else {String url=getIntent().getStringExtra("url");if(url!=null&&ImagingAlgorithms.webUrl(url)!=null)navigate(url);}
        refresh();
    }
    private String title(){if("PlayNow".equals(entry))return symbol("DIL_PRE_PLAY_LINK_TXT","PlayNow");if("TrackID".equals(entry)||"MusicRecognition".equals(entry))return "TrackID";if("RSS_Reader".equals(entry))return symbol("RSS_READER_MENU_TXT","RSS reader");return symbol("OLP_TITLE_TXT","Internet");}
    @Override void drawLcd(Canvas c)throws IOException{
        showEngine=page==Page.WEB;
        switch(page){
            case UNAVAILABLE:ui.message(c,title(),"Android WebView is unavailable on this device. Enable or install a compatible WebView provider to browse. Cached RSS articles remain available in RSS reader.",scroll,"",label("Back"));break;
            case WEB:ui.title(c,title());ui.softkeys(c,label("More"),label("Back"));if(!status.isEmpty())ui.text(c,status,4,58,14,ui.artwork.color("Text"));break;
            case MENU:ArrayList<String> options=new ArrayList<>();for(String value:OPTIONS)options.add(label(value));options.set(8,"JavaScript: "+(web.getSettings().getJavaScriptEnabled()?"on":"off"));ui.list(c,title(),options,selected,label("Select"),label("Back"));break;
            case ADDRESS:ui.editor(c,label(search?"Search Internet":"Enter address"),address,label(search?"Search":"Go to"),label("Back"));break;
            case BOOKMARKS:case HISTORY:
                List<String> rows=page==Page.BOOKMARKS?bookmarks:history;
                if(rows.isEmpty())ui.message(c,label(page==Page.BOOKMARKS?"Bookmarks":"History"),label("Empty"),0,"",label("Back"));
                else ui.list(c,label(page==Page.BOOKMARKS?"Bookmarks":"History"),rows,selected,label("Open"),label("Back"));break;
            case SERVICE:ui.message(c,title(),title()+" online service is unavailable. You can enter a web address to browse. No service endpoint has been verified.",scroll,label("Enter address"),label("Back"));break;
            default:
                ui.list(c,title(),Arrays.asList(label("Enter address"),label("Bookmarks"),label("History")),selected,label("Select"),label("Back"));
                if(!status.isEmpty())ui.text(c,status,4,281,16,ui.artwork.color("Text"));break;
        }
    }
    private void update(){showEngine=page==Page.WEB;refresh();}
    private void navigate(String value){
        String url=ImagingAlgorithms.webUrl(value);if(url==null){status="Enter an http or https address";return;}
        current=url;page=Page.WEB;showEngine=true;web.loadUrl(url);update();
    }
    @Override boolean key(int key,int unicode,int repeat){
        if(key==SonyApp.END){finish();return true;}
        if(page==Page.UNAVAILABLE){if(key==SonyApp.BACK||key==SonyApp.RSK)finish();else if(key==SonyApp.UP)scroll=Math.max(0,scroll-1);else if(key==SonyApp.DOWN)scroll=Math.min(8,scroll+1);update();return true;}
        if(key==SonyApp.BACK||key==SonyApp.RSK){
            if(page==Page.WEB){if(key==SonyApp.RSK&&web.canGoBack())web.goBack();else{web.stopLoading();page=Page.HOME;selected=0;}}
            else if(page==Page.HOME||page==Page.SERVICE)finish();else{page=current.isEmpty()?Page.HOME:Page.WEB;selected=0;}update();return true;
        }
        if(page==Page.ADDRESS){if(key==SonyApp.SELECT||key==SonyApp.LSK){
            if(repeat!=0)return true;
            if(search&&!address.text.trim().isEmpty())navigate("https://www.google.com/search?q="+Uri.encode(address.text.trim()));
            else if(!search)navigate(address.text);
        }else address.key(key,unicode,repeat);update();return true;}
        if(page==Page.WEB){
            if(key==SonyApp.LSK){page=Page.MENU;selected=0;}
            else if(key==SonyApp.UP)web.scrollBy(0,-100);else if(key==SonyApp.DOWN)web.scrollBy(0,100);
            else if(key==SonyApp.LEFT)web.scrollBy(-80,0);else if(key==SonyApp.RIGHT)web.scrollBy(80,0);
            else if(key==SonyApp.SELECT){web.setFocusableInTouchMode(true);web.requestFocus();web.dispatchKeyEvent(new android.view.KeyEvent(0,android.view.KeyEvent.KEYCODE_DPAD_CENTER));web.dispatchKeyEvent(new android.view.KeyEvent(1,android.view.KeyEvent.KEYCODE_DPAD_CENTER));}
            update();return true;
        }
        int count=page==Page.HOME?3:page==Page.MENU?OPTIONS.length:page==Page.BOOKMARKS?bookmarks.size():page==Page.HISTORY?history.size():0;
        if(key==SonyApp.UP){if(page==Page.SERVICE)scroll=Math.max(0,scroll-1);else if(count>0)selected=(selected+count-1)%count;}
        else if(key==SonyApp.DOWN){if(page==Page.SERVICE)scroll++;else if(count>0)selected=(selected+1)%count;}
        else if(key==SonyApp.SELECT||key==SonyApp.LSK){
            if(page==Page.SERVICE){address.set("");page=Page.ADDRESS;}
            else if(page==Page.HOME){search=false;page=selected==0?Page.ADDRESS:selected==1?Page.BOOKMARKS:Page.HISTORY;selected=0;}
            else if(page==Page.BOOKMARKS||page==Page.HISTORY){List<String> rows=page==Page.BOOKMARKS?bookmarks:history;if(!rows.isEmpty())navigate(rows.get(selected));}
            else if(page==Page.MENU)option(selected);
        }else if(key==SonyApp.CLEAR&&(page==Page.BOOKMARKS||page==Page.HISTORY)){
            List<String> rows=page==Page.BOOKMARKS?bookmarks:history;if(!rows.isEmpty()){rows.remove(selected);selected=Math.max(0,Math.min(selected,rows.size()-1));writeList(page==Page.BOOKMARKS?"bookmarks":"history",rows);}
        }
        update();return true;
    }
    private void option(int option){
        page=Page.WEB;switch(option){
            case 0:search=false;address.set(current);page=Page.ADDRESS;break;
            case 1:if(web.canGoBack())web.goBack();break;case 2:if(web.canGoForward())web.goForward();break;
            case 3:web.stopLoading();status=label("Stopped");break;case 4:if(!current.isEmpty())web.reload();break;
            case 5:if(ImagingAlgorithms.webUrl(current)!=null){bookmarks.remove(current);bookmarks.add(0,current);trim(bookmarks,100);writeList("bookmarks",bookmarks);status=label("Saved");}break;
            case 6:page=Page.BOOKMARKS;break;case 7:page=Page.HISTORY;break;
            case 8:web.getSettings().setJavaScriptEnabled(!web.getSettings().getJavaScriptEnabled());web.reload();break;
            case 9:web.stopLoading();page=Page.HOME;break;
        }selected=0;
    }
    private static void trim(List<String> rows,int maximum){while(rows.size()>maximum)rows.remove(rows.size()-1);}
    private void readList(String name,List<String> rows){try{JSONArray values=new JSONArray(getSharedPreferences("sony-browser",0).getString(name,"[]"));for(int i=0;i<Math.min(100,values.length());i++){String value=ImagingAlgorithms.webUrl(values.optString(i));if(value!=null)rows.add(value);}}catch(JSONException bad){rows.clear();}}
    private void writeList(String name,List<String> rows){getSharedPreferences("sony-browser",0).edit().putString(name,new JSONArray(rows).toString()).apply();}
    @Override protected void onSaveInstanceState(Bundle state){super.onSaveInstanceState(state);state.putString("page",page.name());state.putBoolean("search",search);state.putString("url",current);state.putBundle("editor",address.save());}
    @Override protected void onPause(){if(web!=null)web.onPause();super.onPause();}
    @Override protected void onResume(){super.onResume();if(web!=null)web.onResume();}
    @Override protected void onDestroy(){if(web!=null){web.stopLoading();stage.removeView(web);web.destroy();}super.onDestroy();}
}
