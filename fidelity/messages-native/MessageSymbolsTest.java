package dev.k770.nativeui.messages;

import android.os.Bundle;
import dev.k770.nativeui.OriginalSymbolPalette;
import dev.k770.nativeui.SonyApp;
import dev.k770.nativeui.SonyUi;
import java.security.MessageDigest;
import java.util.Arrays;

/** Pinned original source table + actual controller insertion; no transport interpretation for PUA. */
public final class MessageSymbolsTest {
    private static int checks;
    private static void check(boolean value,String why){checks++;if(!value)throw new AssertionError(why);}
    private static void eq(Object expected,Object actual,String why){check(expected==null?actual==null:expected.equals(actual),why+": expected "+expected+", got "+actual);}
    private static void key(SonyMessagesApp app,int key){app.key(key,0,0);}
    private static byte[] hex(String text){byte[] out=new byte[text.length()/2];for(int i=0;i<out.length;i++)out[i]=(byte)Integer.parseInt(text.substring(2*i,2*i+2),16);return out;}
    private static final class Fixture {
        final MessageSettingsTest.Preferences file=new MessageSettingsTest.Preferences();
        final SonyUi ui=new SonyUi(file.instance());final SonyMessagesApp app=new SonyMessagesApp(ui);
        Fixture(){this("LeftRight");}
        Fixture(String body){app.resume();Bundle args=new Bundle();args.putString("address","5554");args.putString("body",body);app.open("Msg_WriteNew",args);Bundle state=app.save();state.getBundle("body").putInt("cursor",4);app.restore(state);}
        void palette(){key(app,SonyApp.RSK);key(app,SonyApp.LSK);}
        void select(int index){for(int row=0;row<index/7;row++)key(app,SonyApp.DOWN);for(int col=0;col<index%7;col++)key(app,SonyApp.RIGHT);}
    }
    public static void main(String[] args)throws Exception {
        check(args.length==2,"verification supplies pinned source bytes and their SHA256");eq(7,OriginalSymbolPalette.COLUMNS,"qualified column count");eq(7,OriginalSymbolPalette.ROWS,"qualified row count");eq(49,OriginalSymbolPalette.SIZE,"only qualified first-page cells");
        byte[] source=hex(args[0]),actual=new byte[OriginalSymbolPalette.SIZE*2];int pictograms=0,literals=0;
        for(int i=0;i<OriginalSymbolPalette.SIZE;i++){
            int cp=OriginalSymbolPalette.codePoint(i);actual[2*i]=(byte)cp;actual[2*i+1]=(byte)(cp>>>8);
            if(OriginalSymbolPalette.iconId(i)!=0){pictograms++;eq(cp,OriginalSymbolPalette.iconId(i),"PUA cell is exact original bank icon ID "+i);eq(null,OriginalSymbolPalette.plainText(i),"PUA cell has no guessed ASCII/emoji insertion "+i);}
            else{literals++;eq(String.valueOf((char)cp),OriginalSymbolPalette.plainText(i),"literal source unit preserved "+i);}
        }
        check(Arrays.equals(source,actual),"all 98 source UTF16LE bytes exactly equal pinned firmware table");check(Arrays.equals(hex(args[1]),MessageDigest.getInstance("SHA-256").digest(actual)),"source-table SHA256 matches actual Java palette");eq(12,pictograms,"twelve source pictograms remain transport-unsupported");eq(37,literals,"thirty-seven source literal symbols supported");
        for(int i=0;i<OriginalSymbolPalette.SIZE;i++){
            Fixture f=new Fixture();f.palette();f.select(i);f.app.draw(null);eq("symbolPalette",f.ui.profile,"source-backed grid renderer "+i);eq(i,f.ui.selected,"seven-column navigation selects source cell "+i);eq("Insert",f.ui.left,"observed palette softkey "+i);
            String literal=OriginalSymbolPalette.plainText(i);key(f.app,SonyApp.LSK);Bundle state=f.app.save();
            if(literal!=null){eq("BODY",state.getString("page"),"literal insertion returns to body "+i);eq("Left"+literal+"Right",state.getBundle("body").getString("text"),"source literal inserted at cursor "+i);eq(4+literal.length(),state.getBundle("body").getInt("cursor"),"cursor follows inserted source unit "+i);eq("Left"+literal+"Right",f.file.disk.get("draft.body"),"literal insertion is journaled "+i);}
            else{eq("NOTICE",state.getString("page"),"PUA insertion is explicitly unavailable "+i);eq("LeftRight",state.getBundle("body").getString("text"),"PUA cannot enter SMS body "+i);key(f.app,SonyApp.LSK);f.app.draw(null);eq("symbolPalette",f.ui.profile,"PUA notice returns to palette "+i);eq(i,f.ui.selected,"PUA notice retains source selection "+i);}
            f.app.destroy();
        }
        Fixture cancel=new Fixture();cancel.palette();cancel.select(33);Bundle paletteState=cancel.app.save();int writes=MessageRepository.journalWrites;SonyUi restoredUi=new SonyUi(cancel.file.instance());SonyMessagesApp restored=new SonyMessagesApp(restoredUi);restored.restore(paletteState);restored.resume();restored.draw(null);eq(writes,MessageRepository.journalWrites,"palette restore does not insert or journal by itself");eq(33,restoredUi.selected,"palette selection survives restore");eq("LeftRight",restored.save().getBundle("body").getString("text"),"palette restore retains untouched body");restored.key(SonyApp.SELECT,0,1);eq("SYMBOLS",restored.save().getString("page"),"held Insert key cannot duplicate a symbol");key(restored,SonyApp.BACK);restored.draw(null);eq("messageEditor",restoredUi.profile,"Back closes palette directly to body");eq("LeftRight",restoredUi.editor,"palette cancel preserves body");eq(4,restored.save().getBundle("body").getInt("cursor"),"palette cancel preserves cursor");
        Fixture edge=new Fixture();edge.palette();key(edge.app,SonyApp.UP);key(edge.app,SonyApp.LEFT);edge.app.draw(null);eq(0,edge.ui.selected,"first-page boundary cannot invent a previous page");edge.select(48);key(edge.app,SonyApp.DOWN);key(edge.app,SonyApp.RIGHT);edge.app.draw(null);eq(48,edge.ui.selected,"first-page boundary cannot invent an unqualified later page");
        char[] full=new char[4000];Arrays.fill(full,'a');Fixture capacity=new Fixture(new String(full));capacity.palette();key(capacity.app,SonyApp.LSK);eq("NOTICE",capacity.app.save().getString("page"),"full message rejects symbol insertion with explanation");eq(4000,capacity.app.save().getBundle("body").getString("text").length(),"capacity rejection preserves complete body");
        eq(0,MessageRepository.sends,"palette navigation, insertion and restore never dispatch SMS");cancel.app.destroy();restored.destroy();edge.app.destroy();capacity.app.destroy();
        System.out.println("Messages source-palette checks passed: "+checks+"; actual modem sends: 0");
    }
}
