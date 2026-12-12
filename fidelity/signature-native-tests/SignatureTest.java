package dev.k770.nativeui.signature;
import android.os.Bundle;
import dev.k770.nativeui.SonyUi;
import static dev.k770.nativeui.SonyApp.*;

public final class SignatureTest {
    private static final SonyUi ui=new SonyUi();
    private static SonySignatureApp app;
    private static void open(){
        app=new SonySignatureApp(ui);
        assert app.appId().equals("signature");
        assert !app.open("other",null);
        assert app.open("Msg_Sett_Unified_Signature",null);
    }
    private static void keys(int... keys){
        for(int k:keys)assert app.key(k,k>0?k:0,0);
    }
    private static void state(String page,int row,String selected){
        assert page.equals(app.save().getString("page"));
        assert row==app.save().getInt("row");
        assert selected.equals(SignatureStore.selectedText(ui.activity));
    }
    public static void main(String[] args){
        open();
        keys(LSK,LSK);
        state("EDIT",0,"");
        keys('2',RSK,SELECT);
        state("DRAFT_PREVIEW",0,"");
        keys(BACK,BACK);
        state("LIST",0,"");
        keys(LSK,'2',LSK);
        open();
        state("LIST",0,"A");
        keys(LSK,UP,RSK,UP,SELECT);
        assert app.drawsOverStatus();
        state("PREVIEW",2,"A");
        keys(LSK,UP,RSK,SELECT,'3','3');
        app.pause();
        Bundle edit=app.save();
        open();app.restore(edit);app.resume();
        state("EDIT",2,"A");
        keys(LSK);
        state("LIST",0,"Ae");
        keys(UP,RSK,SELECT,CLEAR,BACK);
        state("LIST",0,"Ae");
        keys(DOWN,SELECT);
        state("LIST",1,"");
        open();
        keys(UP,RSK,SELECT,'x',LSK);
        state("LIST",0,"");
        keys(UP,SELECT);
        state("LIST",2,"Aex");
        keys(RSK,DOWN,SELECT);
        state("DELETE",2,"Aex");
        Bundle old=app.save();
        keys(RSK);
        state("LIST",2,"Aex");
        keys(RSK,SELECT,CLEAR,LSK);
        app.restore(old);
        state("LIST",0,"Ae");
        keys(UP,RSK,DOWN,SELECT);
        app.key(SELECT,0,1);
        state("DELETE",2,"Ae");
        keys(LSK);
        open();
        state("LIST",0,"");
        assert new SignatureStore(ui.activity).text().isEmpty();
        keys(BACK);
        assert ui.exited;
        System.out.println("Signature key, selection, lifecycle and confirmation checks passed");
    }
}
