package dev.k770.nativeui.security;

import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.os.Bundle;
import android.provider.Settings;
import dev.k770.nativeui.SonyApp;
import dev.k770.nativeui.SonyUi;
import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.List;

/** Informational records from default.xml. No certificates are installed or used for trust decisions. */
public final class SonyCertificatesApp implements SonyApp {
    private static final String[] GROUPS={"Trusted certificates","Java certificates","Client certificates"};
    private static final String[] HELP={
            "View a list of trusted certificates that provide you with a secure Internet connection.",
            "View a list of Java certificates installed in your phone. The certificates are used to verify the application publisher.",
            "View a list of client certificates installed on your SWIM card. Contact your operator for more information."};
    private enum Page{GROUPS,INFO,LIST,DETAIL,CLIENT}
    private final SonyUi ui;
    private final List<JSONObject> trusted=new ArrayList<>(),publishersList=new ArrayList<>();
    private final Paint ink=new Paint();
    private Page page=Page.GROUPS;
    private int group,index,scroll,limit;
    private String problem="";
    public SonyCertificatesApp(SonyUi ui){this.ui=ui;}
    @Override public String appId(){return "certificates";}
    @Override public boolean open(String id,Bundle args){
        if(!"UISecurity_Certificates_Id".equals(id))return false;
        page=Page.GROUPS;group=index=scroll=limit=0;problem="";
        return true;
    }
    private void load()throws IOException{
        if(!trusted.isEmpty())return;
        try(InputStream input=ui.activity.getAssets().open("sony/factory-ca.json")){
            ByteArrayOutputStream data=new ByteArrayOutputStream();
            byte[] buf=new byte[4096];int n;
            while((n=input.read(buf))!=-1)data.write(buf,0,n);
            JSONArray records=new JSONArray(data.toString("UTF-8"));
            List<JSONObject> roots=new ArrayList<>(),publishers=new ArrayList<>();
            for(int i=0;i<records.length();i++){
                JSONObject row=records.getJSONObject(i);
                ("trusted".equals(row.getString("storage"))?roots:publishers).add(row);
            }
            if(roots.size()!=8||publishers.size()!=4)throw new IOException("Incomplete factory catalog");
            trusted.addAll(roots);publishersList.addAll(publishers);
        }catch(JSONException invalid){throw new IOException("Factory catalog",invalid);}
    }
    private List<JSONObject> records(){return group==0?trusted:publishersList;}
    private static String grouped(String s,int width){
        StringBuilder text=new StringBuilder();
        for(int i=0;i<s.length();i++){if(i>0&&i%width==0)text.append(' ');text.append(s.charAt(i));}
        return text.toString();
    }
    private static String date(String iso){
        return java.time.OffsetDateTime.parse(iso).format(java.time.format.DateTimeFormatter.ofPattern("dd-MMM-yy HH:mm:ss",java.util.Locale.ENGLISH));
    }
    private static String detail(JSONObject r){
        return "Subject:\n"+r.optString("subject")+"\nIssuer:\n"+r.optString("issuer")
                +"\nValid from (UTC):\n"+date(r.optString("start"))+"\nValid to (UTC):\n"+date(r.optString("end"))
                +"\nCertificate type:\nX.509\nLocation:\nK770 factory catalog\nVersion:\nV"+r.optInt("version")
                +"\nSerial number:\n"+grouped(r.optString("serial"),2)
                +"\nFingerprint (SHA-1):\n"+grouped(r.optString("sha1"),4)
                +"\nSHA-256:\n"+grouped(r.optString("sha256"),4);
    }
    @Override public void draw(Canvas c)throws IOException{
        load();
        String heading=ui.text(GROUPS[group]);
        if(page==Page.GROUPS){
            ui.securityRows(c,ui.text("Certificates"),new String[]{ui.text(GROUPS[0]),ui.text(GROUPS[1]),ui.text(GROUPS[2])},
                    null,group,ui.text("Select"),ui.text("Info"));
        }else if(page==Page.LIST){
            String[] labels=new String[records().size()];
            for(int i=0;i<labels.length;i++)labels[i]=records().get(i).optString("name");
            ui.securityRows(c,heading,labels,null,index,ui.text("View"),"");
        }else if(page==Page.DETAIL){
            JSONObject r=records().get(index);
            List<String> lines=ui.wrap(detail(r),22,211);
            limit=Math.max(0,lines.size()-9);scroll=Math.min(limit,scroll);
            ui.title(c,r.optString("name"));
            ink.setColor(0xff333333);
            c.drawRect(6,69,232,70,ink);c.drawRect(6,70,7,284,ink);
            c.drawRect(230,70,232,284,ink);c.drawRect(7,283,230,284,ink);
            ink.setColor(0xcfeeeeee);c.drawRect(7,70,230,283,ink);
            int save=c.save();c.clipRect(8,70,221,282);
            for(int i=0;i<9&&scroll+i<lines.size();i++)ui.text(c,lines.get(scroll+i),9,90+24*i,22,0xff000000);
            c.restoreToCount(save);
            int h=Math.max(12,212*9/lines.size()),y=70+(212-h)*scroll/Math.max(1,limit);
            ink.setColor(ui.artwork.color("Scrollbar_background"));c.drawRect(221,70,230,283,ink);
            ink.setColor(ui.artwork.color("Scrollbar_slider"));c.drawRect(222,y,229,y+h,ink);
            ui.softkeys(c,ui.text("OK"),"");
        }else{
            String body=page==Page.INFO?ui.text(HELP[group])+"\n\nK770 factory records only. Android manages device trust separately.":
                    problem.isEmpty()?"Android manages your client certificates. Open Android security settings?":problem;
            limit=Math.max(0,ui.wrap(body,20,230).size()-9);
            ui.message(c,heading,body,scroll,page==Page.CLIENT&&problem.isEmpty()?ui.text("Open"):ui.text("OK"),ui.text("Back"));
        }
    }
    private void back(){
        if(page==Page.GROUPS){ui.exit();return;}
        page=page==Page.DETAIL?Page.LIST:Page.GROUPS;scroll=limit=0;
    }
    @Override public boolean key(int key,int unicode,int repeat){
        if(key==BACK||key==END){back();}
        else if(key==UP||key==DOWN||key==LEFT||key==RIGHT){
            int d=key==UP?-1:key==DOWN?1:key==LEFT?-8:8;
            if(page==Page.GROUPS)group=Math.floorMod(group+d,GROUPS.length);
            else if(page==Page.LIST)index=Math.floorMod(index+d,group==0?8:4);
            else scroll=Math.max(0,Math.min(limit,scroll+d));
        }else if(repeat==0&&key==RSK){
            if(page==Page.GROUPS)page=Page.INFO;
            else if(page==Page.INFO||page==Page.CLIENT)back();
        }else if(repeat==0&&(key==LSK||key==SELECT)){
            if(page==Page.GROUPS){page=group==2?Page.CLIENT:Page.LIST;index=0;problem="";}
            else if(page==Page.LIST)page=Page.DETAIL;
            else if(page==Page.CLIENT&&problem.isEmpty()){
                try{ui.activity.startActivity(new Intent(Settings.ACTION_SECURITY_SETTINGS));}
                catch(ActivityNotFoundException|SecurityException e){problem="Android security settings unavailable.";}
            }else back();
        }
        ui.invalidate();return true;
    }
    @Override public Bundle save(){
        Bundle b=new Bundle();b.putString("page",page.name());b.putInt("group",group);
        b.putInt("index",index);b.putInt("scroll",scroll);return b;
    }
    @Override public void restore(Bundle b){
        open("UISecurity_Certificates_Id",null);
        if(b==null)return;
        group=Math.min(2,Math.max(0,b.getInt("group")));
        if(group==2)return;
        index=Math.min(group==0?7:3,Math.max(0,b.getInt("index")));
        if("LIST".equals(b.getString("page")))page=Page.LIST;
        if("DETAIL".equals(b.getString("page"))){page=Page.DETAIL;scroll=Math.max(0,b.getInt("scroll"));}
    }
}
