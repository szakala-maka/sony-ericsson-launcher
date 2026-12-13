package dev.k770.nativeui.phone;

import android.app.Activity;
import android.content.ContentResolver;
import android.content.pm.ResolveInfo;
import android.database.Cursor;
import android.graphics.BitmapFactory;
import android.net.Uri;
import android.os.Looper;
import java.io.ByteArrayInputStream;
import java.io.FileNotFoundException;
import java.io.InputStream;
import java.util.Arrays;
import java.util.List;

public final class ContactMediaTest {
    private static final PhoneData.Contact CONTACT=new PhoneData.Contact(7,"Example","stable");
    private static final String LOOKUP="content://com.android.contacts/contacts/lookup/stable/7";

    private static final class Provider extends ContentResolver {
        long id=7,photoId;
        String lookup="stable",tone;
        byte[] bytes;
        int queries,openStreams,openRows,reads,opens;
        boolean absent,duplicate,deny,changePhoto;

        @Override public Cursor query(Uri uri,String[] columns,String selection,String[] args,String sort){
            assert LOOKUP.equals(uri.toString());
            assert Arrays.equals(columns,new String[]{"_id","lookup","photo_id","custom_ringtone"});
            assert openRows==0&&openStreams==0;
            queries++;
            openRows++;
            return new Cursor(){
                public boolean moveToFirst(){return !absent;}
                public boolean moveToNext(){return duplicate;}
                public boolean isNull(int i){assert i==2;return photoId==0;}
                public long getLong(int i){assert i==0||i==2;return i==0?id:photoId;}
                public String getString(int i){assert i==1||i==3;return i==1?lookup:tone;}
                public void close(){openRows--;}
            };
        }
        @Override public InputStream openInputStream(Uri uri) throws FileNotFoundException {
            assert "content://com.android.contacts/contacts/7/photo".equals(uri.toString());
            assert openRows==0;
            opens++;
            if(deny)throw new SecurityException();
            if(bytes==null)throw new FileNotFoundException();
            if(changePhoto)photoId++;
            openStreams++;
            return new ByteArrayInputStream(bytes){
                @Override public int read(byte[] b,int off,int len){
                    return super.read(b,off,Math.min(4096,len));
                }
                @Override public void close(){openStreams--;reads=pos;}
            };
        }
        ContactMedia read() throws Exception {
            try{return ContactMedia.read(this,CONTACT);}
            finally{assert openRows==0&&openStreams==0;}
        }
        void reject() throws Exception {
            try{read();throw new AssertionError("Expected refusal");}
            catch(IllegalStateException expected){}
        }
    }

    private static void identity() throws Exception {
        Provider p=new Provider();
        Looper.onMain=true;
        p.reject();
        Looper.onMain=false;
        assert p.queries==0;
        p.photoId=23;
        p.absent=true;p.reject();p.absent=false;
        p.duplicate=true;p.reject();p.duplicate=false;
        p.id=99;p.reject();p.id=7;
        p.lookup="different";p.reject();p.lookup="stable";
        assert p.opens==0;
        p.deny=true;
        try{p.read();throw new AssertionError("Permission failure swallowed");}
        catch(SecurityException expected){}
        p.deny=false;
        p.bytes=new byte[]{0,24,0,24};
        p.changePhoto=true;
        p.reject();
    }

    private static void media() throws Exception {
        Provider p=new Provider();
        assert p.read().ringtone.equals("Android default");
        p.tone="content://settings/system/ringtone";
        assert p.read().ringtone.equals("Android default");
        p.tone="";
        assert p.read().ringtone.equals("Silent");
        p.tone="https://invalid.example/private";
        assert p.read().ringtone.equals("Custom")&&p.opens==0;
        p.photoId=23;
        assert p.read().thumbnail==null;
        int probes=BitmapFactory.probes,decodes=BitmapFactory.decodes;
        p.bytes=new byte[300000];
        assert p.read().thumbnail==null&&p.reads==256*1024+1&&BitmapFactory.probes==probes;
        p.bytes=new byte[]{1,2};
        assert p.read().thumbnail==null;
        p.bytes=new byte[]{4,1,0,1};
        assert p.read().thumbnail==null&&BitmapFactory.decodes==decodes;
        p.bytes=new byte[]{0,12,0,14};
        ContactMedia small=p.read();
        assert small.thumbnail.getWidth()==12&&small.thumbnail.getHeight()==14;
        p.bytes=new byte[]{2,0,1,0};
        ContactMedia large=p.read();
        assert large.thumbnail.getWidth()==54&&large.thumbnail.getHeight()==27;
        p.bytes=new byte[]{0,1,4,0};
        ContactMedia narrow=p.read();
        assert narrow.thumbnail.getWidth()==1&&narrow.thumbnail.getHeight()==54;
        assert narrow.ringtone.equals("Custom");
    }

    private static void editor(){
        Activity activity=new Activity();
        List<ResolveInfo> matches=activity.getPackageManager().matches;
        matches.add(new ResolveInfo(activity.getPackageName(),true,true));
        matches.add(new ResolveInfo("disabled",false,true));
        matches.add(new ResolveInfo("private",true,false));
        matches.add(new ResolveInfo("denied",true,true));
        assert !ContactMedia.edit(activity,CONTACT)&&activity.started==null;
        matches.add(new ResolveInfo("contacts",true,true));
        assert !ContactMedia.edit(activity,null);
        assert !ContactMedia.edit(activity,new PhoneData.Contact(0,"","stable"));
        assert !ContactMedia.edit(activity,new PhoneData.Contact(7,"",null));
        assert !ContactMedia.edit(activity,new PhoneData.Contact(7,""," "));
        assert activity.started==null;
        assert ContactMedia.edit(activity,CONTACT);
        assert LOOKUP.equals(activity.started.uri.toString());
        assert "contacts".equals(activity.started.pkg)&&"Editor".equals(activity.started.cls);
        assert "android.intent.action.EDIT".equals(activity.started.action);
        assert "vnd.android.cursor.item/contact".equals(activity.started.type);
    }

    public static void main(String[] args) throws Exception {
        identity();
        media();
        editor();
        System.out.println("PASS worker, identity, media bounds, ringtone labels and explicit editor");
    }
}
