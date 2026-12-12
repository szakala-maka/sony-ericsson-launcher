package dev.k770.nativeui;

import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Rect;
import java.io.IOException;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Original menu.ml TabMenu branches in native LCD coordinates. UI thread only.
 * Navigation remains owned by NativeNavigation, including saved row/tab focus.
 * Source geometry and measured original-frame placements are documented in
 * fidelity/native-tabs/README.md; this is not a recovered firmware hook engine.
 */
public final class NativeTabs {
    public static final int TAB_TOP = 28, TAB_HEIGHT = 68;
    public static final int BODY_TOP = 97, ROW_HEIGHT = 31, VISIBLE_ROWS = 6;
    private static final int TAB_WIDTH = 48, TAB_OVERLAP = 11;

    private static final class Page {
        final OriginalMenu.Menu root;
        final OriginalMenu.Entry tab;
        final int index;
        Page(OriginalMenu.Menu root, OriginalMenu.Entry tab, int index) {
            this.root = root;
            this.tab = tab;
            this.index = index;
        }
    }

    private final Map<String, OriginalMenu.Menu> roots = new HashMap<>();
    private final Map<String, Page> pages = new HashMap<>();
    private final NativeArtwork artwork;
    private final NativeChrome chrome;
    private java.util.function.Function<String,String> summary;
    public void displaySummary(java.util.function.Function<String,String> value){summary=value;}
    private final Paint pixels = new Paint();
    private final Paint text = new Paint();
    private final Paint scroll = new Paint();

    public NativeTabs(OriginalMenu original, NativeArtwork artwork, NativeChrome chrome) {
        if (original == null || artwork == null || chrome == null)
            throw new IllegalArgumentException("Original menu, artwork and chrome required");
        this.artwork = artwork;
        this.chrome = chrome;
        for (OriginalMenu.Menu menu : original.menus()) {
            if (!"TabMenu".equals(menu.layout())) continue;
            roots.put(menu.xml.path, menu);
            List<OriginalMenu.Entry> entries = menu.entries();
            for (int i = 0; i < entries.size(); i++) {
                OriginalMenu.Entry entry = entries.get(i);
                for (OriginalMenu.Menu child : entry.menus())
                    pages.put(child.xml.path, new Page(menu, entry, i));
            }
        }
        pixels.setAntiAlias(false);
        pixels.setFilterBitmap(false);
        pixels.setDither(false);
        text.setTypeface(artwork.regular);
        text.setAntiAlias(true);
        text.setSubpixelText(false);
        text.setDither(false);
        text.setFontFeatureSettings("kern=0,liga=0");
        text.setTextAlign(Paint.Align.LEFT);
        text.setTextSize(24);
        scroll.setAntiAlias(false);
    }

    public boolean isTabRoot(NativeNavigation navigation) {
        OriginalMenu.Menu menu = navigation.currentMenu();
        return navigation.screen() == NativeNavigation.Screen.LIST && menu != null
                && roots.containsKey(menu.xml.path);
    }

    /** Only an immediate tab child; nested settings use ordinary list behavior. */
    public boolean isTabPage(NativeNavigation navigation) {
        return page(navigation) != null;
    }

    /** Called after menu activation (and after restoring a route at a tab root). */
    public void enter(NativeNavigation navigation) {
        if (!isTabRoot(navigation)) return;
        OriginalMenu.Entry selected = navigation.selectedEntry();
        if (selected != null && selected.menus().size() == 1) navigation.activate();
    }

    /** D-pad left/right; false means the caller should apply ordinary handling. */
    public boolean switchTab(NativeNavigation navigation, int delta) {
        if (page(navigation) == null || delta == 0) return false;
        navigation.back();
        navigation.move(delta);
        enter(navigation);
        return true;
    }

    /** The tab container is not a list screen in the user-visible route. */
    public boolean backToParent(NativeNavigation navigation) {
        if (page(navigation) == null) return false;
        navigation.back();
        navigation.back();
        return true;
    }

    private Page page(NativeNavigation navigation) {
        OriginalMenu.Menu menu = navigation.currentMenu();
        OriginalMenu.Entry owner = navigation.currentOwner();
        if (navigation.screen() != NativeNavigation.Screen.LIST || menu == null || owner == null) return null;
        Page page = pages.get(menu.xml.path);
        return page != null && page.tab.xml.path.equals(owner.xml.path) ? page : null;
    }

    /** Caller draws Background_image and status first; no navigation side effects. */
    public void draw(Canvas canvas, NativeNavigation navigation) throws IOException {
        drawMotion(canvas,navigation,null);
    }

    void drawMotion(Canvas canvas,NativeNavigation navigation,MenuMotion animator)throws IOException{
        String detail=summary==null||navigation.selectedEntry()==null?"":summary.apply(navigation.selectedEntry().id());
        draw(canvas,navigation,detail,animator);
    }

    void draw(Canvas canvas, NativeNavigation navigation, String detail) throws IOException {
        draw(canvas,navigation,detail,null);
    }
    private void draw(Canvas canvas, NativeNavigation navigation,String detail,MenuMotion animator)throws IOException{
        if (canvas == null) throw new IllegalArgumentException("Canvas required");
        Page page = page(navigation);
        if (page == null) throw new IllegalArgumentException("Immediate original TabMenu page required");
        int saved = canvas.save();
        try {
            canvas.clipRect(0, TAB_TOP, 240, NativeChrome.SOFTKEY_TOP);
            canvas.drawBitmap(artwork.themeImage("Tab_image"), 0, TAB_TOP, pixels);
            List<OriginalMenu.Entry> tabs = page.root.entries();
            MenuMotion.Rows fx=animator==null?null:animator.list;
            if(fx!=null){
                int visible=detail.isEmpty()?VISIBLE_ROWS:VISIBLE_ROWS-1;
                int focus=BODY_TOP+Math.min(navigation.selectedIndex(),visible-1)*ROW_HEIGHT;
                fx.sample(page.root,page.index,tabs.size(),focus,visible);
            }
            for (int i = 0; i < tabs.size(); i++) if (i != page.index){
                pixels.setAlpha(fx==null?255:fx.tabAlpha(Math.abs(i-page.index)));
                drawTab(canvas,tabs,i,false);
            }
            pixels.setAlpha(255);
            drawTab(canvas, tabs, page.index, true);
            // NativeChrome's shared title baseline is 51; the tab title is 32px lower.
            int title = canvas.save();
            try {
                canvas.translate(0, 32);
                chrome.drawTabTitle(canvas, name(page.tab));
            } finally { canvas.restoreToCount(title); }
            drawBody(canvas, navigation, detail,fx);
        } finally { canvas.restoreToCount(saved); }
        // The physical Back key owns navigation. The observed right softkey is Info.
        chrome.drawSoftkeys(canvas, chrome.text("Select"), null,
                hasHelp(navigation.selectedEntry()) ? chrome.text("Info") : null);
    }

    private void drawTab(Canvas canvas, List<OriginalMenu.Entry> tabs, int index, boolean selected)
            throws IOException {
        Bitmap background = artwork.themeImage(selected ? "Tab_selected_image" : "Tab_unselected_image");
        int x = index * TAB_WIDTH;
        // Logical selected width is 48 + 2*11 = 70; the original art is 69px.
        if (selected) x = Math.max(0, Math.min(240 - TAB_WIDTH - 2 * TAB_OVERLAP, x - TAB_OVERLAP));
        int y = TAB_TOP;
        canvas.drawBitmap(background, x, y, pixels);
        Bitmap icon = icon(tabs.get(index), selected ? "selected" : "unselected");
        if (icon == null) throw new IOException("Original tab icon missing: " + tabs.get(index).xml.path);
        // Both icon variants start at y30 in all measured original frames.
        canvas.drawBitmap(icon, x + (background.getWidth() - icon.getWidth()) / 2, y + 2, pixels);
    }

    private void drawBody(Canvas canvas, NativeNavigation navigation, String detail,MenuMotion.Rows fx) throws IOException {
        List<OriginalMenu.Entry> entries = navigation.entries();
        int selected = navigation.selectedIndex();
        int rows=detail.isEmpty()?VISIBLE_ROWS:VISIBLE_ROWS-1;
        int first = Math.max(0, selected - rows + 1);
        int saved = canvas.save();
        try {
            canvas.clipRect(0, BODY_TOP, 231, NativeChrome.SOFTKEY_TOP);
            if(fx!=null)canvas.translate(fx.slide,0);
            if(!entries.isEmpty()){
                boolean expanded=!detail.isEmpty();
                int y=fx==null?BODY_TOP+(selected-first)*ROW_HEIGHT:fx.y;
                int inset=expanded&&artwork.optional("Highlight_image")==null?18:0;
                Bitmap highlight=artwork.themeImage(expanded?"Highlight_image":"Highlight_small_image");
                pixels.setAlpha(fx==null?255:fx.alpha(selected-first));
                canvas.drawBitmap(highlight,null,new Rect(inset,y,231-inset,y+(expanded?58:ROW_HEIGHT)),pixels);
                pixels.setAlpha(255);
            }
            for (int row = 0; row < rows && first + row < entries.size(); row++) {
                int index = first + row;
                int y = BODY_TOP + row * ROW_HEIGHT + (index>selected&&!detail.isEmpty()?ROW_HEIGHT:0);
                boolean pair=index==selected&&!detail.isEmpty();
                int height=pair?58:ROW_HEIGHT;
                OriginalMenu.Entry entry = entries.get(index);
                int alpha=fx==null?255:fx.alpha(row);
                if(alpha==0)continue;
                if(fx!=null)y-=fx.rise(row);
                pixels.setAlpha(alpha);
                Bitmap icon = icon(entry, "left");
                int x = 3;
                if (icon != null) {
                    canvas.drawBitmap(icon, 3, y + (ROW_HEIGHT - icon.getHeight()) / 2, pixels);
                    x = icon.getWidth() + 7;
                }
                text.setColor(artwork.color(index == selected ? "Highlight_text" : "Text"));
                text.setAlpha(alpha);
                int label = canvas.save();
                try {
                    canvas.clipRect(x, y, 231, y + height);
                    String title=name(entry);
                    int pan=fx!=null&&index==selected?fx.pan(index,title,text.measureText(title)+x-231):0;
                    canvas.drawText(title, x-pan, y + 23, text);
                    if(pair){text.setTextSize(21);canvas.drawText(detail,x,y+48,text);text.setTextSize(24);}
                } finally { canvas.restoreToCount(label); }
            }
        } finally { pixels.setAlpha(255);text.setAlpha(255);canvas.restoreToCount(saved); }
        if (entries.size() > rows) drawScrollbar(canvas, first, entries.size(), rows);
    }

    int indexAt(NativeNavigation nav,int y){
        int selected=nav.selectedIndex();
        boolean pair=summary!=null&&nav.selectedEntry()!=null&&!summary.apply(nav.selectedEntry().id()).isEmpty();
        int first=Math.max(0,selected-VISIBLE_ROWS+1+(pair?1:0));
        int index=first+(y-BODY_TOP)/ROW_HEIGHT;
        return pair&&index>selected?index-1:index;
    }

    private void drawScrollbar(Canvas canvas, int first, int count, int rows) throws IOException {
        // Original Display 011 and 021 have a transparent track. The expanded
        // setting uses another line, but the body can scroll by whole entries.
        int track = NativeChrome.SOFTKEY_TOP - BODY_TOP;
        // The 159-pixel thumb is measured on the two-row Display page.
        // Use proportional sizing on the other tab pages.
        int height = rows==5 && count==7 ? 159 : Math.max(6,track*rows/count);
        int y = BODY_TOP + (track - height) * first / (count - rows);
        int color=artwork.color("Scrollbar_slider");
        scroll.setColor(bevel(color,0.70f));
        canvas.drawRect(232, y, 239, y+height, scroll);
        scroll.setColor(bevel(color,1.11f));
        canvas.drawRect(232, y, 238, y+height-1, scroll);
        scroll.setColor(color);
        canvas.drawRect(233, y+1, 238, y+height-1, scroll);
    }

    private static int bevel(int rgb, float scale) {
        return android.graphics.Color.rgb(Math.min(255,Math.round(android.graphics.Color.red(rgb)*scale)),
                Math.min(255,Math.round(android.graphics.Color.green(rgb)*scale)),
                Math.min(255,Math.round(android.graphics.Color.blue(rgb)*scale)));
    }

    private Bitmap icon(OriginalMenu.Entry entry, String position) throws IOException {
        for (OriginalMenu.Icon icon : entry.icons()) if (position.equals(icon.position())) {
            if (!"internal".equals(icon.source())) throw new IOException("External tab/list artwork unresolved: " + icon.xml.path);
            return artwork.icon(icon.identifier());
        }
        return null;
    }

    private String name(OriginalMenu.Entry entry) throws IOException {
        for (OriginalMenu.Label label : entry.labels())
            if ("name".equals(label.type())) return artwork.language.label(label);
        throw new IOException("Original tab/list label missing: " + entry.xml.path);
    }

    private static boolean hasHelp(OriginalMenu.Entry entry) {
        if (entry != null) for (OriginalMenu.Label label : entry.labels())
            if ("helptext".equals(label.type())) return true;
        return false;
    }
}
