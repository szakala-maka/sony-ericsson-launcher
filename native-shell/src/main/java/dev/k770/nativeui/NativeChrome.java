package dev.k770.nativeui;

import android.content.Context;
import android.content.Intent;
import android.content.IntentFilter;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Paint;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.BatteryManager;
import android.os.Build;
import android.os.SystemClock;
import android.provider.Settings;
import android.telephony.SignalStrength;
import android.telephony.TelephonyManager;
import dev.k770.nativeui.settings.SonyClock;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.util.Date;
import java.util.HashMap;
import java.util.Map;

/**
 * Original resource chrome in 240x320 LCD coordinates. UI-thread use only.
 * Geometry and icon bytes are source backed; Android state mapping and Skia
 * font rasterization remain adaptations. See fidelity/native-chrome/README.md.
 */
public final class NativeChrome {
    public static final int STATUS_HEIGHT = 28, SOFTKEY_TOP = 290;
    // Actual bank records, in increasing visible charge. No generated fill art.
    private static final int[] BATTERY_IDS = {
        58772, 58773, 58775, 58776, 58777, 58778,
        58779, 58780, 58781, 58782, 58774
    };
    private static final int CHARGING_ID = 58771, RADIO_DISABLED_ID = 60171;
    private static final int SIGNAL_ZERO_ID = 58807;

    private final Context context;
    private final NativeArtwork artwork;
    private final Map<String, Integer> englishSlots = new HashMap<>();
    private final Map<Integer, Bitmap> icons = new HashMap<>();
    private final Paint pixels = new Paint();
    private final Paint softkey = new Paint();
    private final Paint clock = new Paint();
    private final Paint adaptation = new Paint();
    private final Paint title = new Paint();
    private final int desktopTitleColor,menuTitleColor;
    private final int leftColor, rightColor, clockColor;
    private long refreshedAt = -1;
    private int batteryPercent = -1, signalLevel = -1;
    private boolean charging, airplane, silent;
    private final int leftPressedColor,rightPressedColor;
    private int pressed;

    /** -1 left, +1 right. A release or loss of focus clears only the visual feedback. */
    void pressed(int side){pressed=side;}
    private String networkText = "?";

    public NativeChrome(Context context, NativeArtwork artwork) throws IOException {
        if (context == null || artwork == null)
            throw new IllegalArgumentException("Context and original artwork required");
        Context application = context.getApplicationContext();
        this.context = application == null ? context : application;
        this.artwork = artwork;

        // Proven original LNG slots for the shell chrome. Verify their actual
        // compressed contents instead of decoding all 8,898 strings at startup.
        String[] labels={"Calls","Menu","Select","Back","Open","More","Call","Clear","Flight mode","Info"};
        int[] slots={2164,2223,2270,2976,1286,2232,323,6409,2009,961};
        for(int i=0;i<slots.length;i++){
            if(!labels[i].equals(artwork.resources.textSlot(slots[i])))throw new IOException("Original chrome LNG slot changed: "+slots[i]);
            englishSlots.put(labels[i],slots[i]);
        }
        clockColor = artwork.theme.rgb("Statusbar_clock");
        leftColor = artwork.theme.rgb("Softkey_text_left");
        rightColor = artwork.theme.rgb("Softkey_text_right");
        leftPressedColor=artwork.theme.rgb("Softkey_text_left_pressed");
        rightPressedColor=artwork.theme.rgb("Softkey_text_right_pressed");
        font(softkey, artwork.regular, 24, leftColor);
        font(clock, artwork.bold, 16, artwork.color("Statusbar_clock"));
        font(adaptation, artwork.regular, 14, artwork.color("Statusbar_clock"));
        desktopTitleColor=artwork.theme.rgb("Desktop_title_text");menuTitleColor=artwork.theme.rgb("Title_text");
        font(title, artwork.regular, OriginalDesktopGeometry.TITLE_NOMINAL_SIZE,desktopTitleColor);
        pixels.setAntiAlias(false);
        pixels.setFilterBitmap(false);
        pixels.setDither(false);
        for (int id : BATTERY_IDS) loadIcon(id, 39, 24);
        loadIcon(CHARGING_ID, 39, 24);
        loadIcon(61091,26,24);
        loadIcon(58876,25,25);
        loadIcon(60443,26,24);
        loadIcon(58868,26,24);
        loadIcon(60839,26,24);
        loadIcon(60974,26,24);
        loadIcon(62232,26,24);
        loadIcon(RADIO_DISABLED_ID, 29, 24);
        for (int id = SIGNAL_ZERO_ID; id <= SIGNAL_ZERO_ID + 5; id++) loadIcon(id, 29, 24);
    }

    private static void font(Paint paint, android.graphics.Typeface face, float size, int color) {
        paint.setTypeface(face);
        paint.setTextSize(size);
        paint.setColor(color);
        paint.setAntiAlias(true);
        paint.setSubpixelText(false);
        paint.setDither(false);
        // Android's optional kerning/ligatures are not proven original behavior.
        paint.setFontFeatureSettings("kern=0,liga=0");
    }

    /**
     * Exact English lookup in the original decoded LNG, or a checked failure.
     * No trimming, casing changes, aliases, punctuation repairs or replacement
     * strings. Duplicate equal text uses its lowest original slot.
     */
    public String text(String exactEnglish) throws IOException {
        if (exactEnglish == null) throw new IllegalArgumentException("Exact original English text required");
        Integer id = englishSlots.get(exactEnglish);
        if(id==null){
            id=artwork.resources.englishSlot(exactEnglish);englishSlots.put(exactEnglish,id);
        }
        if (id == null) throw new FileNotFoundException("Exact original English LNG text absent: " + exactEnglish);
        return artwork.language.slot(id);
    }

    /** Alias for callers which name the original-text boundary explicitly. */
    public String originalText(String exactEnglish) throws IOException { return text(exactEnglish); }

    private void loadIcon(int id, int width, int height) throws IOException {
        OriginalIcon original = artwork.resources.icon(id);
        if (original.width != width || original.height != height
                || original.xOffset != 0 || original.yOffset != 0)
            throw new IOException("Original status-icon bounds changed: " + id);
        int[] argb = original.copyArgb();
        // Same icon-only channel interpretation measured against the project's
        // original LCD oracle. Theme RGB is untouched; physical colors unproved.
        for (int i = 0; i < argb.length; i++) {
            int color = argb[i];
            argb[i] = (color & 0xff00ff00) | ((color & 0x00ff0000) >>> 16)
                    | ((color & 0x000000ff) << 16);
        }
        Bitmap bitmap = Bitmap.createBitmap(argb, width, height, Bitmap.Config.ARGB_8888);
        bitmap.setDensity(Bitmap.DENSITY_NONE);
        icons.put(id, bitmap);
    }

    /** Draw over the caller's original background; never clears the LCD body. */
    private boolean frozenStatus;
    void freezeStatus(boolean freeze){
        if(freeze&&!frozenStatus)refreshAndroidState();
        frozenStatus=freeze;
    }
    static final int LOCK=1,SMS=2,MISSED=4,WATCH=8,APP_ALERT=16,SCREENING=32;

    public void drawStatus(Canvas canvas, boolean standby, long nowMillis) {
        drawStatus(canvas,standby,nowMillis,0);
    }
    void drawStatus(Canvas canvas,boolean standby,long nowMillis,int indicators) {
        if (canvas == null) throw new IllegalArgumentException("Canvas required");
        if(!standby)artwork.overlay(canvas,"Statusbar_image",0,0);
        clock.setColor(artwork.themedColor("Statusbar_clock",clockColor));
        adaptation.setColor(clock.getColor());
        if(!frozenStatus)refreshAndroidState();
        int saved = canvas.save();
        try {
            canvas.clipRect(0, 0, 240, STATUS_HEIGHT);
            if (airplane) {
                canvas.drawBitmap(icons.get(RADIO_DISABLED_ID), 1, 2, pixels);
            } else if (signalLevel >= 0) {
                // Android supplies 0..4; the original art has 0..5 bars.
                int bars = Math.round(signalLevel * 5f / 4f);
                canvas.drawBitmap(icons.get(SIGNAL_ZERO_ID + bars), 1, 2, pixels);
            } else {
                // Actual Android transport text is an explicit adaptation, not
                // an LNG substitution or an invented original signal state.
                int clipped = canvas.save();
                canvas.clipRect(1, 2, 88, 26);
                adaptation.setTextAlign(Paint.Align.LEFT);
                canvas.drawText(networkText, 2, 20, adaptation);
                canvas.restoreToCount(clipped);
            }
            // StatusRow field 1 in layout.xml has six 26px cells on a 28px pitch.
            // Active entries compact in MAIN table order. Keep the final three
            // free for the clock outside standby and the first two for transport text.
            int cell=airplane||signalLevel>=0?32:88,last=standby?172:88;
            if((indicators&MISSED)!=0){canvas.drawBitmap(icons.get(58868),cell,2,pixels);cell+=28;}
            if(silent&&cell<=last){canvas.drawBitmap(icons.get(61091),cell,2,pixels);cell+=28;}
            if((indicators&SCREENING)!=0&&cell<=last){canvas.drawBitmap(icons.get(58876),cell,2,pixels);cell+=28;}
            if((indicators&SMS)!=0&&cell<=last){canvas.drawBitmap(icons.get(60839),cell,2,pixels);cell+=28;}
            if((indicators&LOCK)!=0&&cell<=last){canvas.drawBitmap(icons.get(60443),cell,2,pixels);cell+=28;}
            if((indicators&WATCH)!=0&&cell<=last){canvas.drawBitmap(icons.get(62232),cell,2,pixels);cell+=28;}
            // Small stacked windows represent the Android extension.
            if((indicators&APP_ALERT)!=0&&cell<=last)canvas.drawBitmap(icons.get(60974),cell,2,pixels);
            if (batteryPercent >= 0) {
                int step = Math.min(10, Math.max(0, (batteryPercent + 5) / 10));
                canvas.drawBitmap(icons.get(BATTERY_IDS[step]), 200, 2, pixels);
            } else {
                adaptation.setTextAlign(Paint.Align.RIGHT);
                canvas.drawText("?", 238, 20, adaptation);
            }
            if (charging) canvas.drawBitmap(icons.get(CHARGING_ID), 200, 2, pixels);
            if (!standby) {
                int clipped = canvas.save();
                canvas.clipRect(114, 7, 195, 23);
                clock.setTextAlign(Paint.Align.RIGHT);
                canvas.drawText(SonyClock.time(context,nowMillis,true), 195, 20, clock);
                canvas.restoreToCount(clipped);
            }
        } finally {
            canvas.restoreToCount(saved);
        }
    }

    /**
     * Already-decoded labels; null/empty means no label in that position.
     * No relabeling, shadow, gradient, rectangle, scale or replacement graphic.
     * The selected theme's original background already contains the softkey art.
     */
    public void drawSoftkeys(Canvas canvas, String left, String center, String right) {
        if (canvas == null) throw new IllegalArgumentException("Canvas required");
        drawKeys(canvas,left,center,right,false);
    }
    public void previewKeys(Canvas canvas,String left,String center,String right){
        drawKeys(canvas,left,center,right,true);
    }
    private void drawKeys(Canvas canvas,String left,String center,String right,boolean preview){
        int leftColor=preview?0xffffffff:artwork.themedColor("Softkey_text_left",this.leftColor);
        int rightColor=preview?0xffffffff:artwork.themedColor("Softkey_text_right",this.rightColor);
        int saved = canvas.save();
        try {
            canvas.clipRect(0, SOFTKEY_TOP, 240, 320);
            if(!preview&&pressed<0&&left!=null&&!left.isEmpty()){
                artwork.overlay(canvas,"Softkey_left_pressed_image",0,SOFTKEY_TOP);
                leftColor=artwork.themedColor("Softkey_text_left_pressed",leftPressedColor);
            }else if(!preview&&pressed>0&&right!=null&&!right.isEmpty()){
                artwork.overlay(canvas,"Softkey_right_pressed_image",0,SOFTKEY_TOP);
                rightColor=artwork.themedColor("Softkey_text_right_pressed",rightPressedColor);
            }
            float leftWidth = width(left), centerWidth = width(center), rightWidth = width(right);
            float total=centerWidth==0?leftWidth+rightWidth:2*Math.max(leftWidth,rightWidth)+centerWidth;
            if(total>228){
                softkey.setTextScaleX(228/total);
                leftWidth=width(left);centerWidth=width(center);rightWidth=width(right);
            }
            float leftEnd = 120 - centerWidth / 2 - 3;
            float rightStart = 120 + centerWidth / 2 + 3;
            if (center == null || center.isEmpty()) {
                float between = (2 + leftWidth + 238 - rightWidth) / 2;
                leftEnd = rightStart = Math.max(2, Math.min(238, between));
            }
            label(canvas, left, 2, Paint.Align.LEFT, leftColor, 0, leftEnd);
            label(canvas, center, 120, Paint.Align.CENTER, leftColor,
                    Math.max(0, 120 - centerWidth / 2), Math.min(240, 120 + centerWidth / 2 + 1));
            label(canvas, right, 238, Paint.Align.RIGHT, rightColor, rightStart, 240);
        } finally {
            softkey.setTextScaleX(1);
            canvas.restoreToCount(saved);
        }
    }

    private float width(String value) { return value == null ? 0 : softkey.measureText(value); }

    private void label(Canvas canvas, String value, float x, Paint.Align align, int color,
                       float clipLeft, float clipRight) {
        if (value == null || value.isEmpty() || clipRight <= clipLeft) return;
        int saved = canvas.save();
        try {
            canvas.clipRect(clipLeft, SOFTKEY_TOP, clipRight, 320);
            softkey.setColor(color);
            softkey.setTextAlign(align);
            canvas.drawText(value, x, 314, softkey);
        } finally {
            canvas.restoreToCount(saved);
        }
    }

    /** Optional desktop title helper; label is already decoded from original LNG. */
    public void drawTitle(Canvas canvas, String decodedOriginal) {
        drawTitle(canvas,decodedOriginal,artwork.themedColor("Desktop_title_text",desktopTitleColor));
    }

    /** Nested application/menu title ink, verified separately from the desktop. */
    public void drawPickerTitle(Canvas canvas,String decodedOriginal){
        artwork.overlay(canvas,"Title_small_image",0,28);
        int saved=canvas.save();
        canvas.translate(-1,1);
        drawTitle(canvas,decodedOriginal,artwork.themedColor("Title_text",menuTitleColor));
        canvas.restoreToCount(saved);
    }
    public void drawMenuTitle(Canvas canvas,String decodedOriginal){
        // Title_small_image is the single-row title strip. Tab pages already supply their own strip.
        artwork.overlay(canvas,"Title_small_image",0,28);
        drawTitle(canvas,decodedOriginal,artwork.themedColor("Title_text",menuTitleColor));
    }

    public void drawTabTitle(Canvas canvas,String decodedOriginal){
        drawTitle(canvas,decodedOriginal,artwork.themedColor("Tab_text",artwork.themedColor("Title_text",menuTitleColor)));
    }

    private void drawTitle(Canvas canvas,String decodedOriginal,int color){
        if (canvas == null) throw new IllegalArgumentException("Canvas required");
        if (decodedOriginal == null || decodedOriginal.isEmpty()) return;
        int saved = canvas.save();
        try {
            canvas.clipRect(0, OriginalDesktopGeometry.OWNER_TOP, 240,
                    OriginalDesktopGeometry.OWNER_TOP + OriginalDesktopGeometry.HEADER_HEIGHT);
            title.setTextAlign(Paint.Align.CENTER);
            title.setColor(color);
            float width=title.measureText(decodedOriginal);
            if(width>234)title.setTextScaleX(234/width);
            canvas.drawText(decodedOriginal, 120, 51, title);
        } finally {
            title.setTextScaleX(1);
            canvas.restoreToCount(saved);
        }
    }

    /** Polling the sticky battery snapshot creates no receiver/lifecycle owner. */
    private void refreshAndroidState() {
        long elapsed = SystemClock.elapsedRealtime();
        if (refreshedAt >= 0 && elapsed - refreshedAt < 1000) return;
        refreshedAt = elapsed;
        batteryPercent = -1;
        charging = false;
        try {
            Intent battery = context.registerReceiver(null, new IntentFilter(Intent.ACTION_BATTERY_CHANGED));
            if (battery != null && battery.getBooleanExtra(BatteryManager.EXTRA_PRESENT, true)) {
                int level = battery.getIntExtra(BatteryManager.EXTRA_LEVEL, -1);
                int scale = battery.getIntExtra(BatteryManager.EXTRA_SCALE, -1);
                if (level >= 0 && scale > 0 && level <= scale)
                    batteryPercent = (int) Math.round(level * 100.0 / scale);
                int state = battery.getIntExtra(BatteryManager.EXTRA_STATUS, BatteryManager.BATTERY_STATUS_UNKNOWN);
                charging = state == BatteryManager.BATTERY_STATUS_CHARGING;
            }
        } catch (SecurityException | IllegalArgumentException unavailable) {
            // Unknown stays unknown; no fabricated full/empty battery.
        }
        silent=false;
        try{
            android.media.AudioManager audio=context.getSystemService(android.media.AudioManager.class);
            if(audio!=null)silent=audio.getRingerMode()==android.media.AudioManager.RINGER_MODE_SILENT;
        }catch(RuntimeException unavailable){/* No icon when the current mode is unavailable. */}
        airplane = false;
        try {
            airplane = Settings.Global.getInt(context.getContentResolver(),
                    Settings.Global.AIRPLANE_MODE_ON, 0) != 0;
        } catch (SecurityException unavailable) {
            // Lack of access does not imply airplane mode.
        }
        signalLevel = -1;
        if (!airplane && Build.VERSION.SDK_INT >= Build.VERSION_CODES.P) {
            try {
                TelephonyManager telephony = (TelephonyManager) context.getSystemService(Context.TELEPHONY_SERVICE);
                SignalStrength signal = telephony == null ? null : telephony.getSignalStrength();
                if (signal != null && signal.getLevel() >= 0 && signal.getLevel() <= 4)
                    signalLevel = signal.getLevel();
            } catch (SecurityException | UnsupportedOperationException unavailable) {
                // API26/27, denied phone-state access, or absent radio: use text.
            }
        }
        networkText = networkTransport();
    }

    private String networkTransport() {
        try {
            ConnectivityManager manager = (ConnectivityManager) context.getSystemService(Context.CONNECTIVITY_SERVICE);
            if (manager == null) return "?";
            Network network = manager.getActiveNetwork();
            NetworkCapabilities caps = network == null ? null : manager.getNetworkCapabilities(network);
            if (caps == null) return "Offline";
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)) return "VPN";
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return "Wi-Fi";
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)) return "Mobile";
            if (caps.hasTransport(NetworkCapabilities.TRANSPORT_ETHERNET)) return "Ethernet";
            return "Connected";
        } catch (SecurityException unavailable) {
            return "?";
        }
    }
}
