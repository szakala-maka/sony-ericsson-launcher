package dev.k770.nativeui;

import android.app.Activity;
import android.app.Instrumentation;
import android.graphics.Bitmap;
import android.graphics.Typeface;
import android.os.Bundle;
import java.io.*;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.concurrent.FutureTask;
import org.json.*;

/** Proves native original-resource transport only; does not claim complete UI fidelity. */
public final class OriginalResourceDeviceTest extends Instrumentation {
    private int checks;
    private final StringBuilder log=new StringBuilder();
    @Override public void onCreate(Bundle args){super.onCreate(args);start();}
    private void pass(String message){checks++;log.append("PASS ").append(message).append('\n');}
    private void check(boolean yes,String message){if(!yes)throw new AssertionError(message);pass(message);}
    private static String hash(byte[] data)throws Exception{StringBuilder out=new StringBuilder();for(byte b:MessageDigest.getInstance("SHA-256").digest(data))out.append(String.format("%02x",b&255));return out.toString();}
    private static void collision(OriginalResources resources,String symbol,int expected)throws IOException{
        if(resources.textId(symbol)!=expected)throw new AssertionError("Wrong collision ID for "+symbol);
        String alias="0"+symbol;
        if(OriginalSymbolTable.nameHash(alias)!=OriginalSymbolTable.nameHash(symbol))
            throw new AssertionError("Expected identical hashes for "+symbol+" and "+alias);
        try{
            int resolved=resources.textId(alias);
            throw new AssertionError("Unknown collision alias "+alias+" resolved to "+resolved);
        }catch(IOException unresolved){ /* An ambiguous hash alone cannot identify a symbol. */ }
    }
    private void checkCollisions(OriginalResources resources)throws IOException{
        collision(resources,"CALE_RECUR_UNKNOWN_TXT",482);
        collision(resources,"RDJ_ERROR_CONNECT_3_TXT",6017);
        collision(resources,"GUI_MMDDYYYY_SLASH_TXT",2231);
        collision(resources,"GUI_YYYYMMDD_SLASH_TXT",2298);
        collision(resources,"GUI_DDMMYY_DASH_TXT",2185);
        collision(resources,"GUI_YYMMDD_DASH_TXT",2292);
        collision(resources,"DL_CANCEL_DOWNLOADQ_TXT",1546);
        collision(resources,"INPUT_LANGUAGE_MALAY_TXT",2886);
        collision(resources,"CALL_TXT",614);
        collision(resources,"TTY_TTY_CALL_TXT",7356);
        collision(resources,"DB_COUNTP_TXT",1124);
        collision(resources,"DB_SOUNDP_TXT",1425);
        pass("all 12 exact collision IDs resolve and zero-prefixed aliases fail");
    }
    private static void comparePixels(String name,Bitmap bitmap,int width,int height,int[] expected,int[] actual){
        if(bitmap.getWidth()!=width||bitmap.getHeight()!=height)throw new AssertionError(name+" dimensions");
        bitmap.getPixels(actual,0,width,0,0,width,height);
        if(!Arrays.equals(expected,actual))throw new AssertionError(name+" pixel mismatch");
    }
    private void checkArtwork()throws Exception{
        OriginalTheme factory;
        try(InputStream input=getTargetContext().getAssets().open(NativeArtwork.THEME_ASSET)){
            factory=OriginalTheme.read(input);
        }
        OriginalGif gif=OriginalGif.decode(factory.image("Standby_image"));
        FutureTask<Void> task=new FutureTask<>(()->{
            NativeArtwork artwork=new NativeArtwork(getTargetContext());
            artwork.install(null); // Ignore any restored skin on this test instance only.
            check(gif.frameCount()==51&&artwork.standbyFrameCount()==51,"51 original standby frames");
            int[] expected=new int[gif.width*gif.height],actual=new int[expected.length];
            for(int i=0;i<gif.frameCount();i++){
                gif.copyArgb(i,expected);
                comparePixels("Standby frame "+i,artwork.indexedFrame(i),gif.width,gif.height,expected,actual);
            }
            pass("all indexed standby frames match OriginalGif");
            for(String key:new String[]{"Background_image","Desktop_image","Desktop_higlight_image"}){
                OriginalPng png=OriginalPng.decode(factory.image(key));
                int[] pixels=png.copyArgb();
                // Round-trip translucent samples through Android's premultiplied storage.
                Bitmap reference=Bitmap.createBitmap(pixels,png.width,png.height,Bitmap.Config.ARGB_8888);
                try{reference.getPixels(pixels,0,png.width,0,0,png.width,png.height);}
                finally{reference.recycle();}
                comparePixels(key,artwork.themeImage(key),png.width,png.height,pixels,new int[pixels.length]);
                pass(key+" matches OriginalPng");
            }
            return null;
        });
        runOnMainSync(task);
        task.get();
    }
    @Override public void onStart(){
        Bundle result=new Bundle();Activity activity=null;
        try{
            try(InputStream input=getTargetContext().getAssets().open("sony/fs/tpa/user/theme/Clarity.thm")){
                OriginalTheme theme=OriginalTheme.read(input);
                check(theme.version.equals("4.5")&&theme.memberNames().size()==28,"native Android parses the original Clarity THM archive and theme XML");
                check(hash(theme.image("Standby_image")).equals("84d567cd9b3c2317a18289845d73cfefc867eb971b14a10c95e56c1aeee738c8"),"original standby encoded PNG bytes match source extraction");
            }
            try(InputStream input=getTargetContext().getAssets().open("sony/fs/tpa/preset/system/menu/menu.ml")){
                OriginalMenu menu=OriginalMenu.parse(input);
                check(menu.uniqueMenu("MainMenu").entries().size()==14,"native Android parses all original MainMenu declarations without collapsing replacement hooks");
            }
            Typeface regular=Typeface.createFromAsset(getTargetContext().getAssets(),"sony/fs/tpa/preset/system/fonts/Sans-Serif_Europe_Reg.ttf");
            Typeface bold=Typeface.createFromAsset(getTargetContext().getAssets(),"sony/fs/tpa/preset/system/fonts/Sans-Serif_Europe_Bd.ttf");
            check(regular!=null&&bold!=null,"Android loads both actual Sony TrueType font files");
            OriginalResources resources=new OriginalResources(getTargetContext().getAssets());
            checkCollisions(resources);
            JSONObject expected;
            try(InputStream input=getContext().getAssets().open("original-expectations.json")){
                ByteArrayOutputStream data=new ByteArrayOutputStream();byte[] buffer=new byte[4096];int n;
                while((n=input.read(buffer))!=-1)data.write(buffer,0,n);
                expected=new JSONObject(new String(data.toByteArray(),java.nio.charset.StandardCharsets.UTF_8));
            }
            JSONArray labels=expected.getJSONArray("labels");
            for(int i=0;i<labels.length();i++){
                JSONObject entry=labels.getJSONObject(i);
                check(resources.textId(entry.getString("symbol"))==entry.getInt("id")
                        &&resources.text(entry.getString("symbol")).equals(entry.getString("english")),
                        "native original compressed label lookup: "+entry.getString("symbol"));
            }
            JSONArray icons=expected.getJSONArray("icons");
            for(int i=0;i<icons.length();i++){
                JSONObject entry=icons.getJSONObject(i);OriginalIcon icon=resources.icon(entry.getString("symbol"));
                OriginalIcon bank=resources.icon(entry.getInt("id"));
                int[] pixels=icon.copyArgb();
                if(bank.width!=icon.width||bank.height!=icon.height||!Arrays.equals(bank.copyArgb(),pixels))
                    throw new AssertionError("Numeric bank mismatch for "+entry.getString("symbol"));
                ByteArrayOutputStream bytes=new ByteArrayOutputStream(icon.width*icon.height*4);
                for(int pixel:pixels){bytes.write(pixel>>>16);bytes.write(pixel>>>8);bytes.write(pixel);bytes.write(pixel>>>24);}
                check(resources.iconId(entry.getString("symbol"))==entry.getInt("id")&&icon.width==entry.getInt("width")
                        &&icon.height==entry.getInt("height")&&hash(bytes.toByteArray()).equals(entry.getString("rgba_sha256")),
                        "native original icon ID and all RGBA pixels: "+entry.getString("symbol"));
            }
            check(icons.length()>0,"numeric bank matches all "+icons.length()+" linked icons");
            checkArtwork();
            activity=startActivitySync(new android.content.Intent(getTargetContext(),ResourceValidationActivity.class).addFlags(android.content.Intent.FLAG_ACTIVITY_NEW_TASK));
            waitForIdleSync();final ResourceValidationActivity stage=(ResourceValidationActivity)activity;
            final Bitmap[] nativeFrame={null};runOnMainSync(()->nativeFrame[0]=stage.originalCanvas.copyNativeFrame());
            Bitmap bitmap=nativeFrame[0];check(bitmap.getWidth()==240&&bitmap.getHeight()==320,"native Canvas renders in original LCD coordinates");
            ByteArrayOutputStream rgba=new ByteArrayOutputStream(240*320*4);
            for(int y=0;y<320;y++)for(int x=0;x<240;x++){int pixel=bitmap.getPixel(x,y);rgba.write(pixel>>>16);rgba.write(pixel>>>8);rgba.write(pixel);rgba.write(pixel>>>24);}
            check(hash(rgba.toByteArray()).equals("00693b6262f498e4fa277c2fe39b66b9eb43bb62058b7a3b9c6e13a476448b96"),"all 76800 original standby pixels match independent original PNG decoding");
            File output=new File(getTargetContext().getExternalFilesDir(null),"original-clarity-native.png");
            try(OutputStream stream=new FileOutputStream(output)){bitmap.compress(Bitmap.CompressFormat.PNG,100,stream);}
            bitmap.recycle();
            result.putString("stream","PASS "+checks+" original-resource Android checks\n"+log+"Scope: resource decoding/font loading/native pixel rendering; full UI behavior and font-engine raster fidelity remain unproved.\n");
            finish(Activity.RESULT_OK,result);
        }catch(Throwable failure){result.putString("stream","FAIL after "+checks+" original-resource checks\n"+log+android.util.Log.getStackTraceString(failure));finish(Activity.RESULT_CANCELED,result);}
        finally{if(activity!=null){final Activity open=activity;runOnMainSync(open::finish);}}
    }
}
