package dev.k770.nativeui;

import android.content.Context;
import android.content.res.AssetManager;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.graphics.Typeface;
import java.io.IOException;
import java.io.InputStream;
import java.util.HashMap;
import java.util.Map;

/** Original artwork in native 240x320 coordinates. Access from the UI thread. */
public final class NativeArtwork {
    public static final int WIDTH = 240, HEIGHT = 320;
    public static final String THEME_ASSET = "sony/custom/Theme_Sony Ericsson_6024.1.thm";
    private static final String FONT_ROOT = "sony/fs/tpa/preset/system/fonts/";

    public final OriginalResources resources;
    public final PhoneLanguage language;
    public final OriginalTheme theme;
    public final Typeface regular, bold;
    private dev.k770.nativeui.display.ThemeSkin skin;
    private int revision;
    public void install(dev.k770.nativeui.display.ThemeSkin prepared){skin=prepared;revision++;}
    // UI thread only. Preview has its own SonyUi bitmap cache. Never invalidate the
    // installed theme or publish the candidate to settings or the wallpaper service.
    void preview(dev.k770.nativeui.display.ThemeSkin candidate, Canvas canvas,
                 SonyUi.Backdrop renderer) throws IOException {
        dev.k770.nativeui.display.ThemeSkin installed=skin;
        int saved=canvas.save();
        try { skin=candidate; renderer.draw(canvas); }
        finally { skin=installed; canvas.restoreToCount(saved); }
    }
    public int revision(){return revision;}
    public dev.k770.nativeui.display.ThemeSkin skin(){return skin;}
    public Bitmap optional(String key){return skin==null?null:skin.image(key);}
    public int themedColor(String key,int fallback){return skin==null?fallback:skin.color(key,fallback);}
    public void overlay(Canvas c,String key,int x,int y){
        Bitmap b=optional(key);if(b!=null)c.drawBitmap(b,x,y,pixels);
    }

    private final Map<String, Bitmap> icons = new HashMap<>();
    private final Map<Integer, Bitmap> numericIcons = new HashMap<>();
    private final Map<String, Bitmap> themeImages = new HashMap<>();
    private final Paint pixels = new Paint();
    private final Bitmap desktop;
    /** Playback assumption for encoded zero delays, pending handset timing qualification. */
    public static final int ZERO_DELAY_FRAME_MS = 50;
    private final FactoryArtwork factory;
    private final Bitmap standbyFrame;
    private final int[] standbyPixels;
    private int standbyIndex = -1;
    private boolean oracleIconChannels = true;

    public NativeArtwork(Context context) throws IOException {
        AssetManager assets = context.getAssets();
        resources = new OriginalResources(assets);
        language = new PhoneLanguage(context,resources);
        byte[] source = new byte[748032];
        try (java.io.DataInputStream input = new java.io.DataInputStream(assets.open(THEME_ASSET))) {
            input.readFully(source);
            if (input.read() != -1) throw new IOException("Unexpected factory theme size");
        }
        theme = OriginalTheme.read(new java.io.ByteArrayInputStream(source));
        try (InputStream input = assets.open("factory.bin")) {
            factory = new FactoryArtwork(input, OriginalResources.digest(source));
        }
        regular = font(assets, "Sans-Serif_Europe_Reg.ttf");
        bold = font(assets, "Sans-Serif_Europe_Bd.ttf");
        pixels.setFilterBitmap(false);
        pixels.setAntiAlias(false);
        pixels.setDither(false);

        // Keep the original bindings, including the original "higlight" typo.
        requireSource("Background_image", "navigation.png");
        requireSource("Desktop_image", "standby.png");
        requireSource("Standby_image", "standby+AF8-animation.gif");
        requireSource("Desktop_higlight_image", "2gif+AF8-36.png");
        themeImages.put("navigation.png", bitmap(factory.still(0), WIDTH, HEIGHT));
        desktop = bitmap(factory.still(1), WIDTH, HEIGHT);
        themeImages.put("standby.png", desktop);
        themeImages.put("2gif+AF8-36.png", bitmap(factory.still(2), 91, 69));
        standbyFrame = bitmap(WIDTH, HEIGHT);
        standbyPixels = new int[WIDTH * HEIGHT];
        upload(0);
        try{install(new dev.k770.nativeui.display.ThemeStore(context).restore());}
        catch(IOException|RuntimeException invalid){
            android.util.Log.w("K770Theme","Using factory theme after an unreadable saved appearance",invalid);
        }
    }

    private static Typeface font(AssetManager assets, String name) throws IOException {
        // Builder without a fallback fails instead of substituting an Android font.
        try {
            Typeface value = new Typeface.Builder(assets, FONT_ROOT + name).build();
            if (value == null) throw new IOException("Original font could not be decoded: " + name);
            return value;
        } catch (RuntimeException ex) {
            throw new IOException("Original font unavailable: " + name, ex);
        }
    }

    private void requireSource(String property, String source) throws IOException {
        if (!source.equals(theme.unique(property).get("Source"))) {
            throw new IOException("Original VanillaGlow binding changed: " + property);
        }
    }

    private static Bitmap bitmap(int width, int height) {
        Bitmap value = Bitmap.createBitmap(width, height, Bitmap.Config.ARGB_8888);
        value.setDensity(Bitmap.DENSITY_NONE);
        return value;
    }

    private static Bitmap bitmap(int[] argb, int width, int height) {
        Bitmap value = Bitmap.createBitmap(argb, width, height, Bitmap.Config.ARGB_8888);
        value.setDensity(Bitmap.DENSITY_NONE);
        return value;
    }

    /**
     * Match the development LCD oracle's icon-only red/blue interpretation.
     * This is not yet a physical-handset color qualification. Theme RGB is untouched.
     * Previously returned bitmaps remain valid; later icon() calls use the new mode.
     */
    public void setOracleIconChannels(boolean enabled) {
        if (oracleIconChannels != enabled) {
            oracleIconChannels = enabled;
            icons.clear();
            numericIcons.clear();
        }
    }

    /** Cached original icon; callers must not mutate or recycle returned bitmaps. */
    public Bitmap icon(String originalSymbol) throws IOException {
        Bitmap value = icons.get(originalSymbol);
        if (value == null) {
            OriginalIcon original = resources.icon(originalSymbol);
            int[] argb = original.copyArgb();
            if (oracleIconChannels) {
                for (int i = 0; i < argb.length; i++) {
                    int color = argb[i];
                    argb[i] = (color & 0xff00ff00) | ((color & 0x00ff0000) >>> 16)
                            | ((color & 0x000000ff) << 16);
                }
            }
            value = bitmap(argb, original.width, original.height);
            icons.put(originalSymbol, value);
        }
        return value;
    }

    /** Exact original bank ID for dynamically created firmware UI without a recovered symbol. */
    public Bitmap icon(int originalId)throws IOException{
        Bitmap value=numericIcons.get(originalId);
        if(value==null){
            OriginalIcon original=resources.icon(originalId);int[] argb=original.copyArgb();
            if(oracleIconChannels)for(int i=0;i<argb.length;i++){int color=argb[i];argb[i]=(color&0xff00ff00)|((color&0x00ff0000)>>>16)|((color&0x000000ff)<<16);}
            value=bitmap(argb,original.width,original.height);numericIcons.put(originalId,value);
        }
        return value;
    }

    /**
     * Exact theme binding, standard RGB samples, with no gamma/profile transform.
     * Installed theme images advance during composition. Default standby uses drawBackground.
     */
    public Bitmap themeImage(String property) throws IOException {
        Bitmap active=optional(property);
        if(active!=null)return active;
        // Validate the property even when another property already cached its member.
        String source = theme.unique(property).get("Source");
        if (source == null) throw new IOException("Original property has no image source: " + property);
        Bitmap value = themeImages.get(source);
        if (value == null && "Standby_image".equals(property)) {
            int[] first = new int[WIDTH * HEIGHT];
            factory.frame(0, first);
            value = bitmap(first, WIDTH, HEIGHT);
            themeImages.put(source, value);
        }
        if (value == null) {
            byte[] original = theme.image(property);
            if (OriginalPng.signature(original)) {
                OriginalPng decoded = OriginalPng.decode(original);
                value = bitmap(decoded.copyArgb(), decoded.width, decoded.height);
            } else {
                OriginalGif gif = OriginalGif.decode(original);
                value = bitmap(gif.copyArgb(0), gif.width, gif.height);
            }
            themeImages.put(source, value);
        }
        return value;
    }

    public int color(String property) throws IOException {
        if(skin!=null&&skin.hasColor(property))return skin.color(property,0);
        return theme.rgb(property);
    }

    private Bitmap frame(long elapsedMs) {
        // PrepareArtwork checks that every encoded delay is zero and the loop is infinite.
        return indexedFrame((int) ((Math.max(0L, elapsedMs) / ZERO_DELAY_FRAME_MS) % FactoryArtwork.FRAMES));
    }

    private void upload(int index) throws IOException {
        factory.frame(index, standbyPixels);
        standbyFrame.setPixels(standbyPixels, 0, WIDTH, 0, 0, WIDTH, HEIGHT);
        standbyIndex = index;
    }

    /** Exact composed original frame, independent of assumed playback timing. Reuses bitmap. */
    public Bitmap indexedFrame(int index) {
        if (index != standbyIndex) {
            try { upload(index); }
            catch (IOException damaged) {
                android.util.Log.w("K770Theme", "Retaining the last readable standby frame", damaged);
            }
        }
        return standbyFrame;
    }

    public int standbyFrameCount() {
        return FactoryArtwork.FRAMES;
    }

    /**
     * true: animated Standby_image; false: Desktop_image (main-menu desktop).
     * The standby result is a reused mutable frame, valid until the next render.
     * Use themeImage("Background_image") for the separate navigation background.
     */
    public Bitmap background(boolean standby, int timeMs) {
        if(standby&&skin!=null&&skin.wallpaper!=null){
            Bitmap out=bitmap(WIDTH,HEIGHT);skin.wallpaper.draw(new Canvas(out),timeMs);return out;
        }
        Bitmap main=optional("Desktop_image");
        return standby ? frame(timeMs) : main==null?desktop:main;
    }

    /** Draw at native (0,0), without scaling/filtering; caller owns its Canvas transform. */
    public void drawBackground(Canvas canvas, boolean standby, long elapsedMs) {
        if(standby&&skin!=null&&skin.wallpaper!=null)skin.wallpaper.draw(canvas,elapsedMs);
        else canvas.drawBitmap(standby?frame(elapsedMs):background(false,0),0,0,pixels);
        if(standby){
            overlay(canvas,"Standby_statusbar_image",0,0);
            overlay(canvas,"Standby_softkey_image",0,290);
        }
    }
}
