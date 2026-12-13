package dev.k770.nativeui;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import java.awt.Font;
import java.awt.image.BufferedImage;
import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.file.Files;
import java.nio.file.Path;
import javax.imageio.ImageIO;

/** Decode the original assets. Record only the calls delegated to NativeChrome. */
final class NativeLauncherView {
    final NativeLauncherView artwork=this, chrome=this;
    final Paint text=new Paint(), pixels=new Paint();
    private final NativeNavigation nav;
    private final OriginalTheme theme;
    private final OriginalSymbolTable symbols;
    private final Bitmap bar;
    private final Path system;
    private OriginalLanguage language;
    String heading;

    NativeLauncherView(Path sony,NativeNavigation nav)throws Exception {
        this.nav=nav;
        system=sony.resolve("fs/tpa/preset/system");
        symbols=new OriginalSymbolTable(Files.readAllBytes(sony.resolve("linked/text.tbl")),"MAIN");
        text.font=Font.createFont(Font.TRUETYPE_FONT,system.resolve("fonts/Sans-Serif_Europe_Reg.ttf").toFile());
        try(InputStream in=Files.newInputStream(sony.resolve("custom/Theme_Sony Ericsson_6024.1.thm"))) {
            theme=OriginalTheme.read(in);
        }
        BufferedImage image=ImageIO.read(new ByteArrayInputStream(theme.image("Highlight_small_image")));
        assert image.getWidth()==231&&image.getHeight()==38;
        bar=new Bitmap(1,231,38,image.getRGB(0,0,231,38,null,0,231));
        locale("en");
    }

    void locale(String tag)throws IOException {
        language=OriginalLanguage.parse(Files.readAllBytes(system.resolve("language/"+tag+".lng")));
    }
    String resolve(String symbol)throws IOException {
        return language.slot((int)symbols.primaryId(symbol)).text;
    }
    String title()throws IOException { return resolve(nav.currentTitleSymbol()); }
    String entryName(OriginalMenu.Entry entry)throws IOException {
        for(OriginalMenu.Label label:entry.labels())
            if("name".equals(label.type()))return resolve(label.textId());
        throw new AssertionError(entry.id());
    }
    String original(String exact)throws IOException {
        assert exact.equals("Select")||exact.equals("Info");
        return language.slot(exact.equals("Select")?2270:961).text;
    }
    Bitmap themeImage(String key) { assert key.equals("Highlight_small_image");return bar; }
    int color(String key)throws IOException { return theme.rgb(key); }
    void drawMenuTitle(Canvas c,String title) { heading=title; }
    void drawSoftkeys(Canvas c,String left,String center,String right) {
        assert center==null;
        c.keys=left+"/"+right;
    }
}
