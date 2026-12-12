package dev.k770.nativeui.tips;

import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.os.Bundle;
import dev.k770.nativeui.SonyApp;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;
import java.util.List;

/** Setup wizard > Tips and tricks. The tutorial is read-only. */
public final class SonyTipsApp implements SonyApp {
    private final SonyUi ui;
    private final TipsBook book = new TipsBook();
    private final Paint slider = new Paint();
    private TipsBook.Page cached;
    private dev.k770.nativeui.OriginalLanguage cachedPack;
    private int[] heights;
    private int thumb,offset;
    private String heading;
    private List<String> lines;

    public SonyTipsApp(SonyUi ui) { this.ui = ui; }

    @Override public String appId() { return "tips"; }
    @Override public boolean drawsOverStatus() { return true; }

    @Override public boolean open(String entry, Bundle arguments) {
        if (!"TipsTricks_Id".equals(entry)) return false;
        book.restore(0, 0);offset=0;
        ui.invalidate();
        return true;
    }

    @Override public boolean key(int key, int unicode, int repeat) {
        if(!ui.artwork.language.english()&&(key==UP||key==DOWN)){
            if(lines!=null)offset=Math.max(0,Math.min(lines.size()-9,offset+(key==UP?-1:1)));
        }else{
            int old=book.index();
            if (book.key(key, repeat)) ui.exit();
            if(old!=book.index())offset=0;
        }
        return true;
    }

    @Override public Bundle save() {
        Bundle state = new Bundle();
        state.putInt("page", book.index());
        state.putInt("scroll", book.scroll());state.putInt("translated",offset);
        return state;
    }

    @Override public void restore(Bundle state) {
        offset=state==null?0:state.getInt("translated");
        if (state == null) book.restore(0, 0);
        else book.restore(state.getInt("page"), state.getInt("scroll"));
    }

    @Override public void draw(Canvas canvas) throws IOException {
        TipsBook.Page page = book.page();
        dev.k770.nativeui.PhoneLanguage lang=ui.artwork.language;
        if (cached != page || cachedPack!=lang.pack()) {
            heading=lang.slot(page.title);
            heights=new int[page.paragraphs.length];
            if(lang.english()){
                lines=page.lines(lang.pack());
                thumb=page.thumbHeight;
                for(int i=0;i<heights.length;i++)heights[i]=page.paragraphs[i].breaks.length+1;
            }else{
                lines=new java.util.ArrayList<>();
                for(int i=0;i<heights.length;i++){
                    List<String> rows=ui.wrap(lang.slot(page.paragraphs[i].slot),22,book.last()?203:226);
                    heights[i]=rows.size();lines.addAll(rows);
                }
                thumb=lines.size()>9?Math.max(10,224*9/lines.size()):0;
            }
            cached=page;cachedPack=lang.pack();
        }
        offset=lang.english()?book.scroll():Math.max(0,Math.min(offset,lines.size()-9));
        canvas.drawBitmap(ui.artwork.icon(book.progressIcon()), 0, 2, null);
        ui.centered(canvas, heading, 52, 22, ui.artwork.color("Title_text"));
        int saved = canvas.save();
        try {
            canvas.clipRect(0, 64, thumb == 0 ? 240 : 231, 290);
            canvas.translate(0, -24 * offset);
            int color = ui.artwork.color("Text");
            if (book.last()) {
                int row = 0, index=0;
                for (TipsBook.Paragraph block : page.paragraphs) {
                    // The icon is vertically centered alongside its entire paragraph.
                    canvas.drawBitmap(ui.artwork.icon(block.icon), 1, 64 + row*24 + (heights[index]-1)*12, null);
                    row += heights[index++];
                }
                for (int i = 0; i < lines.size(); i++)
                    ui.text(canvas, lines.get(i), 26, 83 + i*24, 22, color);
            } else {
                canvas.translate(thumb == 0 ? -1 : -5, 0);
                for (int i = 0; i < lines.size(); i++)
                    ui.centered(canvas, lines.get(i), 83 + i*24, 22, color);
            }
        } finally {
            canvas.restoreToCount(saved);
        }
        if (thumb > 0) drawSlider(canvas);
        String exit = ui.text("Exit");
        if (book.last()) ui.softkeys(canvas, exit, "");
        else ui.softkeys(canvas, ui.text("Continue"), exit);
    }

    private void drawSlider(Canvas canvas) throws IOException {
        int top = 65 + (224-thumb)*offset/Math.max(1,lines.size()-9);
        int bottom = top + thumb;
        int color = ui.artwork.color("Scrollbar_slider");
        slider.setColor(bevel(color, 0.70f));
        canvas.drawRect(232, top, 239, bottom, slider);
        slider.setColor(bevel(color, 1.11f));
        canvas.drawRect(232, top, 238, bottom - 1, slider);
        slider.setColor(color);
        canvas.drawRect(233, top + 1, 238, bottom - 1, slider);
    }

    private static int bevel(int color, float scale) {
        return Color.rgb(Math.min(255, Math.round(Color.red(color) * scale)),
                Math.min(255, Math.round(Color.green(color) * scale)),
                Math.min(255, Math.round(Color.blue(color) * scale)));
    }
}
