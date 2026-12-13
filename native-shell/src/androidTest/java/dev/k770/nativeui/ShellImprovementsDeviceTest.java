package dev.k770.nativeui;

import android.app.Activity;
import android.app.Instrumentation;
import android.content.Context;
import android.content.Intent;
import android.content.ServiceConnection;
import android.content.SharedPreferences;
import android.graphics.Bitmap;
import android.graphics.Canvas;
import android.graphics.Color;
import android.graphics.Paint;
import android.graphics.Rect;
import android.os.Bundle;
import android.os.SystemClock;
import android.provider.Telephony;
import android.telecom.TelecomManager;
import android.view.KeyEvent;
import dev.k770.nativeui.media.SonyMediaApp;
import dev.k770.nativeui.media.SonyPlaybackService;
import dev.k770.nativeui.messages.SonyMessagesApp;
import dev.k770.nativeui.messages.MessagesContract;
import dev.k770.nativeui.organizer.SonyOrganizerApp;
import dev.k770.nativeui.phone.SonyPhoneApp;
import dev.k770.nativeui.phone.SonyInCallService;
import dev.k770.nativeui.profiles.ProfileModel;
import dev.k770.nativeui.profiles.SonyProfilesApp;
import java.io.File;
import java.io.FileOutputStream;
import java.lang.reflect.Constructor;
import java.lang.reflect.Field;
import java.lang.reflect.Proxy;
import java.nio.file.Files;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.TimeUnit;

/** Platform-only, Java 8/API 26 runner. Does not enroll roles, apply profiles or play media. */
public final class ShellImprovementsDeviceTest extends Instrumentation {
    private interface Work { void run() throws Exception; }
    private interface Ready { boolean ready() throws Exception; }
    private final StringBuilder log = new StringBuilder();
    private final List<Intent> outgoing = new ArrayList<>();
    private final List<SonyApp> fixtures = new ArrayList<>();
    private final Map<String, Map<String, ?>> personalPrefs = new LinkedHashMap<>();
    private final ArrayList<String> exports = new ArrayList<>();
    private static final Set<String> EXPORT_NAMES = new HashSet<>(Arrays.asList("chooser.png","blankSMS.png","bodyA.png","bodyAnewlineA.png","bodyMore.png","review.png","smallnote.png","contact-name.png","symbolPalette.png","fontProbe.png","numeric-more.png","review-more.png","phone-jump.png","phone-default.png","phone-share.png","separator.png","marked.png"));
    private NativeLauncherActivity stage;
    private FixtureActivity storage;
    private SonyUi ui;
    private volatile CountDownLatch destroyed;
    private int checks, failures, profileWrites;
    private String smsRole, phoneRole;
    private Map<String, Integer> grants;
    private boolean captured, baselinePlayback;

    @Override public void onCreate(Bundle arguments) { super.onCreate(arguments); start(); }
    @Override public void callActivityOnDestroy(Activity activity) {
        super.callActivityOnDestroy(activity);
        if (activity == stage && destroyed != null) destroyed.countDown();
    }
    private void check(boolean value, String message) {
        if (!value) throw new AssertionError(message);
        checks++; log.append("PASS ").append(message).append('\n');
    }
    private void onUi(Work work) {
        Throwable[] error = {null};
        runOnMainSync(() -> { try { work.run(); } catch (Throwable failure) { error[0] = failure; } });
        if (error[0] != null) throw new AssertionError("UI check failed", error[0]);
    }
    private void await(String label, Ready ready) throws Exception {
        long deadline = SystemClock.uptimeMillis() + 15000;
        do {
            boolean[] done = {false}; onUi(() -> done[0] = ready.ready());
            if (done[0]) { check(true, label); return; }
            Thread.sleep(25);
        } while (SystemClock.uptimeMillis() < deadline);
        throw new AssertionError("Timed out: " + label);
    }
    private void test(String name, Work work) {
        log.append("TEST ").append(name).append('\n');
        try { work.run(); }
        catch (Throwable error) { failures++; log.append("FAIL ").append(name).append('\n').append(android.util.Log.getStackTraceString(error)); }
    }
    private static Object field(Object owner, String name) throws Exception {
        Field f = owner.getClass().getDeclaredField(name); f.setAccessible(true); return f.get(owner);
    }
    private static Object construct(Class<?> type, Class<?>[] signature, Object... args) throws Exception {
        Constructor<?> c = type.getDeclaredConstructor(signature); c.setAccessible(true); return c.newInstance(args);
    }
    private void key(SonyApp app, int key) { check(app.key(key, 0, 0), app.appId() + " handles logical key " + key); }
    private void type(SonyApp app, String text) { for (int p = 0; p < text.length();) { int cp = text.codePointAt(p); app.key(0, cp, 0); p += Character.charCount(cp); } }
    private static boolean equal(Object a, Object b) { return a == null ? b == null : a.equals(b); }

    /** A unique namespace preserves existing drafts, overrides, playlists and profile files. */
    private static final class FixtureActivity extends Activity {
        final String prefix = "shell-improvements-" + java.util.UUID.randomUUID() + "-";
        final Set<String> names = java.util.Collections.synchronizedSet(new HashSet<>());
        File directory;
        int creates;
        boolean syntheticContacts;
        @Override public int checkSelfPermission(String permission){
            if(syntheticContacts&&android.Manifest.permission.READ_CONTACTS.equals(permission))
                return android.content.pm.PackageManager.PERMISSION_GRANTED;
            return super.checkSelfPermission(permission);
        }
        void initialize(Context base) throws Exception {
            attachBaseContext(base);
            directory = Files.createTempDirectory(base.getCacheDir().toPath(), prefix).toFile();
        }
        @Override public Context getApplicationContext() { return this; }
        @Override public File getFilesDir() { return directory; }
        @Override public SharedPreferences getSharedPreferences(String name, int mode) {
            names.add(prefix + name); return getBaseContext().getSharedPreferences(prefix + name, mode);
        }
        @Override public SharedPreferences getPreferences(int mode) { return getSharedPreferences("activity", mode); }
        @Override public boolean bindService(Intent intent, ServiceConnection connection, int flags) {
            if ((flags & Context.BIND_AUTO_CREATE) != 0) { creates++; throw new AssertionError("Passive music attempted BIND_AUTO_CREATE"); }
            return super.bindService(intent, connection, flags);
        }
    }
    private void capture() throws Exception {
        Context context = getTargetContext();
        phoneRole = context.getSystemService(TelecomManager.class).getDefaultDialerPackage();
        smsRole = Telephony.Sms.getDefaultSmsPackage(context);
        grants = new LinkedHashMap<>();
        String[] permissions = context.getPackageManager().getPackageInfo(context.getPackageName(), android.content.pm.PackageManager.GET_PERMISSIONS).requestedPermissions;
        if (permissions != null) for (String p : permissions) grants.put(p, context.checkSelfPermission(p));
        for (String name : new String[]{"sony_messages", "sony-native-music-v1"}) {
            Map<String, Object> copy = new HashMap<>();
            for (Map.Entry<String, ?> entry : context.getSharedPreferences(name, Context.MODE_PRIVATE).getAll().entrySet()) {
                Object value = entry.getValue(); if (value instanceof Set<?>) value = new HashSet<>((Set<?>) value);
                copy.put(entry.getKey(), value);
            }
            personalPrefs.put(name, copy);
        }
        baselinePlayback = SonyPlaybackService.running(); captured = true;
    }
    private void verifyEnvironment() {
        if (!captured) return;
        Context context = getTargetContext();
        check(equal(phoneRole, context.getSystemService(TelecomManager.class).getDefaultDialerPackage()), "phone role unchanged (either initial role state accepted)");
        check(equal(smsRole, Telephony.Sms.getDefaultSmsPackage(context)), "SMS role unchanged");
        for (Map.Entry<String, Integer> grant : grants.entrySet()) check(grant.getValue() == context.checkSelfPermission(grant.getKey()), "permission unchanged: " + grant.getKey());
        for (Map.Entry<String, Map<String, ?>> entry : personalPrefs.entrySet()) check(entry.getValue().equals(context.getSharedPreferences(entry.getKey(), Context.MODE_PRIVATE).getAll()), "personal preferences untouched: " + entry.getKey());
        check(outgoing.isEmpty(), "no outgoing Activity/permission/role/call/SMS intents");
        check(profileWrites == 0, "profile device write methods never called");
        if (!baselinePlayback) check(!SonyPlaybackService.running(), "passive music left stopped playback service stopped");
    }
    private SonyProfilesApp profilesFixture() throws Exception {
        Class<?> storeClass = Class.forName("dev.k770.nativeui.profiles.ProfileStore");
        Class<?> deviceClass = Class.forName("dev.k770.nativeui.profiles.ProfileApply$Device");
        Class<?> snapshotClass = Class.forName("dev.k770.nativeui.profiles.ProfileApply$Snapshot");
        Object snapshot = construct(snapshotClass, new Class<?>[]{ProfileModel.Values.class, int.class, int.class, boolean.class, boolean.class, boolean.class, boolean.class, boolean.class},
                new ProfileModel.Values(2, 4, 1), 0, 7, false, false, false, true, true);
        Object device = Proxy.newProxyInstance(deviceClass.getClassLoader(), new Class<?>[]{deviceClass}, (proxy, method, args) -> {
            if ("read".equals(method.getName())) return snapshot;
            profileWrites++; throw new AssertionError("Profile test must not call device setter: " + method.getName());
        });
        Object store = construct(storeClass, new Class<?>[]{File.class}, new File(storage.directory, "profiles.bin"));
        return (SonyProfilesApp) construct(SonyProfilesApp.class, new Class<?>[]{SonyUi.class, storeClass, deviceClass}, ui, store, device);
    }
    @SuppressWarnings("unchecked")
    private void installFixtures() throws Exception {
        stage.home(); storage = new FixtureActivity(); storage.initialize(getTargetContext());
        ui = new SonyUi(storage, stage.originalView.artwork, stage.originalView.chrome,
                () -> { if (!stage.isDestroyed()) stage.originalView.invalidate(); },
                () -> { if (!stage.isDestroyed()) stage.home(); },
                (id, args) -> { throw new AssertionError("Unexpected cross-module action: " + id); },stage.originalView::drawOriginalMenu);
        fixtures.add(new SonyMessagesApp(ui)); fixtures.add(new SonyMediaApp(ui)); fixtures.add(profilesFixture());
        List<SonyApp> registered = (List<SonyApp>) field(stage, "sonyApps");
        for (SonyApp fixture : fixtures) {
            int index = -1;
            for (int i = 0; i < registered.size(); i++) if (fixture.appId().equals(registered.get(i).appId())) index = i;
            check(index >= 0, "production registered module: " + fixture.appId());
            registered.get(index).destroy(); registered.set(index, fixture);
        }
    }
    private SonyApp open(String entry, String module) {
        stage.home(); stage.openSonyApp(entry, new Bundle());
        SonyApp app = stage.activeApp();
        check(app != null && module.equals(app.appId()) && fixtures.contains(app), "original ID routes to isolated native module: " + entry);
        check(stage.helpText().isEmpty(), "no unsupported fallback for " + entry); render(entry); return app;
    }
    private void render(String label) {
        Bitmap frame = stage.originalView.copyNativeFrame();
        try { check(stage.originalView.renderError() == null && frame.getWidth() == 240 && frame.getHeight() == 320, "actual native LCD draws: " + label); }
        finally { frame.recycle(); }
    }
    private Bitmap blank() { Bitmap b = Bitmap.createBitmap(240, 320, Bitmap.Config.RGB_565); b.eraseColor(Color.BLACK); return b; }
    private Bitmap composedReference() { Bitmap b=Bitmap.createBitmap(240,320,Bitmap.Config.ARGB_8888);b.setDensity(Bitmap.DENSITY_NONE);b.eraseColor(Color.BLACK);return b; }
    private void quantizeComposedReference(Bitmap bitmap) {
        // NativeLauncherView composes in ARGB and only then floors to the LCD's RGB565 expansion.
        // Drawing into RGB_565 instead changes blending and Android's channel expansion early.
        int[] pixels=new int[bitmap.getWidth()*bitmap.getHeight()];bitmap.getPixels(pixels,0,bitmap.getWidth(),0,0,bitmap.getWidth(),bitmap.getHeight());
        for(int i=0;i<pixels.length;i++){int p=pixels[i];pixels[i]=0xff000000|(((p>>>19)&31)*255/31<<16)|(((p>>>10)&63)*255/63<<8)|((p>>>3)&31)*255/31;}
        bitmap.setPixels(pixels,0,bitmap.getWidth(),0,0,bitmap.getWidth(),bitmap.getHeight());
    }
    private void sameRegion(Bitmap actual, Bitmap expected, int l, int t, int r, int b, String label) {
        for (int y = t; y < b; y++) for (int x = l; x < r; x++) if (actual.getPixel(x,y) != expected.getPixel(x,y)) throw new AssertionError(label + " pixel " + x + "," + y);
        check(true, label);
    }
    private Paint ink(int size, int color) {
        Paint p = new Paint(); p.setTypeface(ui.artwork.regular); p.setTextSize(size); p.setColor(color);
        p.setAntiAlias(true); p.setSubpixelText(false); p.setDither(false); p.setFontFeatureSettings("kern=0,liga=0"); return p;
    }
    private void pureEditor() throws Exception {
        SonyEditor e = new SonyEditor("A\ud83d\ude42B", false);
        e.key(SonyApp.LEFT, 0, 0); check(e.cursor == 3, "LEFT crosses ASCII");
        e.key(SonyApp.LEFT, 0, 0); check(e.cursor == 1, "LEFT crosses complete supplementary codepoint");
        e.key(SonyApp.RIGHT, 0, 0); check(e.cursor == 3, "RIGHT crosses complete supplementary codepoint");
        e.key(SonyApp.CLEAR, 0, 0); check("AB".equals(e.text) && e.cursor == 1, "CLEAR removes entire pair");
        e.set("A\ud83d\ude42B"); Bundle state = e.save(); state.putInt("cursor", 2); e.restore(state);
        check(e.cursor == 1, "restore snaps mid-pair cursor left");
        state.putInt("cursor", -99); e.restore(state); check(e.cursor == 0, "restore clamps negative cursor");
        state.putInt("cursor", 999); e.restore(state); check(e.cursor == 4, "restore clamps oversized cursor");
        e.set("A"); e.maximum = 2; e.key(0, 0x1f642, 0); check("A".equals(e.text), "capacity uses UTF16 units, no half-pair insertion");
        e.maximum = 3; e.key(0, 0x1f642, 0); check(e.text.length() == 3 && e.text.codePointCount(0, 3) == 2, "pair fits exact UTF16 capacity");
        for (int cp : new int[]{0xd800,0xdbff,0xdc00,0xdfff,-1,0x110000,10}) check(!e.key(0,cp,0) && e.text.length() == 3, "reject invalid/control codepoint " + cp);
        e.set(""); e.maximum = 20; e.key(0,'A',0); e.key(0,'z',0); e.key(0,'#',0);
        check("Az#".equals(e.text), "direct case and literal # behavior preserved");
        e.set(""); e.key(0,'2',0); e.key(0,'2',0); check("b".equals(e.text), "multi-tap still cycles");
        e.key(0,'2',1); e.key(0,'2',2); check("2".equals(e.text), "held digit replaces tap once");
        e.set("ab\ud83d\ude42d\nx\nAB\ud83d\ude42D"); e.cursor = 4;
        e.key(SonyApp.DOWN,0,0); check(e.cursor == 7, "vertical movement clamps at short row");
        e.key(SonyApp.DOWN,0,0); check(e.cursor == 12, "preferred column counts codepoints across short row");
        e.key(SonyApp.UP,0,0); e.key(SonyApp.UP,0,0); check(e.cursor == 4, "preferred column round trip preserves surrogate boundary");
        e.set("abcdefghijkl"); e.cursor = 4; e.visualLines(new int[]{0,4,8},new int[]{4,8,12});
        check(e.cursorLine() == 1, "soft-wrap shared offset initially belongs to following row");
        e.key(SonyApp.DOWN,0,0); check(e.cursor == 8 && e.cursorLine() == 2, "DOWN uses rendered rows without hard newline");
        e.cursor = 8; e.key(SonyApp.LEFT,0,0); e.key(SonyApp.RIGHT,0,0); e.key(SonyApp.UP,0,0);
        check(e.cursor == 4 && e.cursorLine() == 1, "UP selects preceding wrapped row at matching column");
        // Establish preferred column four in the last row, then cross equal-length rows.
        e.cursor = 12; e.key(SonyApp.RIGHT,0,0); e.key(SonyApp.UP,0,0);
        check(e.cursor == 8 && e.cursorLine() == 1, "full-row end keeps target affinity at shared offset");
        e.key(SonyApp.UP,0,0); check(e.cursor == 4 && e.cursorLine() == 0, "UP to first full wrapped row preserves end affinity");
        e.key(SonyApp.DOWN,0,0); check(e.cursor == 8 && e.cursorLine() == 1, "DOWN from wrapped-row end preserves column and affinity");
        e.set("a\nb\nc\nd\ne\nf\ng\nh\ni\nj");
        check(e.visibleFirstLine(3) == 7, "viewport reveals cursor at final row");
        for (int i=0;i<9;i++) e.key(SonyApp.UP,0,0);
        check(e.visibleFirstLine(3) == 0, "viewport follows cursor back to first row");
        SonyEditor numeric = new SonyEditor("",true); typeEditor(numeric,"+12*#pW,;");
        check("+12*#pW,;".equals(numeric.text) && !numeric.key(0,'a',0), "numeric allowed symbols and letter rejection unchanged");
        SonyEditor copy = new SonyEditor(); copy.restore(numeric.save()); check(copy.numeric && equal(copy.text,numeric.text), "numeric editor round trip");
    }
    private static void typeEditor(SonyEditor editor,String text) { for (char c : text.toCharArray()) editor.key(0,c,0); }

    private void sentenceCaseEditor() {
        SonyEditor e=new SonyEditor();check(!e.sentenceCase&&!e.hashSeparators,"generic editor opts out of sentence-case/separator profile");
        e.sentenceCase=true;e.hashSeparators=true;
        check(e.uppercaseNext(),"empty SMS editor offers uppercase mode");e.key(0,'2',0);check("A".equals(e.text),"SMS first multi-tap2 produces A");
        e.commit();e.key(0,'2',0);check("Aa".equals(e.text),"committed second multi-tap2 produces lowercase a");
        e.set("");e.key(0,'2',0);e.key(0,'2',0);check("B".equals(e.text),"same-key multi-tap cycles uppercase B");
        e.set("B\n");
        check(e.uppercaseNext(),"newline restores uppercase next mode");e.key(0,'2',0);check("B\nA".equals(e.text),"first multi-tap after newline is uppercase");
        SonyEditor copy=new SonyEditor();copy.restore(e.save());check(copy.sentenceCase&&copy.hashSeparators&&equal(copy.text,e.text),"SMS sentence-case/separator flags and body persist through Bundle");
        copy.set("B\n");copy.key(0,'2',0);check("B\nA".equals(copy.text),"restored sentence-case flag drives uppercase after explicit newline");
        e.set("B");e.key(KeyEvent.KEYCODE_POUND,'#',0);check("B ".equals(e.text),"first physical Pound selects SPACE");
        e.key(KeyEvent.KEYCODE_POUND,'#',1);e.key(KeyEvent.KEYCODE_POUND,'#',2);check("B ".equals(e.text),"held Pound repeats neither cycle nor duplicate separator");
        e.key(KeyEvent.KEYCODE_POUND,'#',0);check("B\n".equals(e.text),"immediate second Pound press cycles pending SPACE to LF");
        e.key(KeyEvent.KEYCODE_POUND,'#',0);check("B\u2029".equals(e.text),"third Pound press cycles LF to paragraph separator");
        check(e.uppercaseNext()&&e.cursorLine()==1,"paragraph separator is a hard row break and restores uppercase mode");
        e.key(KeyEvent.KEYCODE_POUND,'#',0);check("B ".equals(e.text),"separator group wraps back to SPACE");
        e.commit();e.key(KeyEvent.KEYCODE_POUND,'#',0);check("B  ".equals(e.text),"committing separator starts a new SPACE instead of cycling");
        e.set("B\u2029");e.key(0,'2',0);check("B\u2029A".equals(e.text),"multi-tap after paragraph separator is uppercase");
        copy.restore(e.save());copy.key(KeyEvent.KEYCODE_POUND,'#',0);check(copy.hashSeparators&&"B\u2029A ".equals(copy.text),"restored separator flag inserts SPACE and commits transient cycle");
        e.set("");e.maximum=0;e.key(KeyEvent.KEYCODE_POUND,'#',0);check(e.text.isEmpty(),"separator insertion respects UTF16 capacity");
        SonyEditor numeric=new SonyEditor("",true);numeric.sentenceCase=true;numeric.hashSeparators=true;numeric.key(KeyEvent.KEYCODE_POUND,'#',0);
        check("#".equals(numeric.text),"numeric physical Pound remains literal with separator flag enabled");
        SonyEditor generic=new SonyEditor();generic.key(KeyEvent.KEYCODE_POUND,'#',0);check("#".equals(generic.text),"default generic physical Pound stays literal");
        SonyEditor physicalOnly=new SonyEditor();physicalOnly.hashSeparators=true;physicalOnly.key(0,'#',0);check("#".equals(physicalOnly.text),"Unicode hash alone remains literal without Android Pound keycode");
    }

    private void exportFrame(String name) throws Exception {
        check(EXPORT_NAMES.contains(name),"export uses explicit synthetic UI filename: "+name);
        File directory=new File(getTargetContext().getFilesDir(),"fidelity-improvements-04");
        if(!directory.isDirectory()&&!directory.mkdirs())throw new AssertionError("Cannot create diagnostic export directory");
        Bitmap frame=stage.originalView.copyNativeFrame();try{
            check(stage.originalView.renderError()==null&&frame.getWidth()==240&&frame.getHeight()==320,"synthetic export uses actual 240x320 composed LCD: "+name);
            File output=new File(directory,name);try(FileOutputStream file=new FileOutputStream(output)){check(frame.compress(Bitmap.CompressFormat.PNG,100,file),"PNG encoded: "+name);}
            check(output.isFile()&&output.length()>0,"PNG retained for parent comparison: "+name);exports.add(output.getAbsolutePath());
        }finally{frame.recycle();}
    }
    private void fontProbe() throws Exception {
        // Diagnostic raster only: independent glyphs, no caret, UI labels, status or personal content.
        String name="fontProbe.png";check(EXPORT_NAMES.contains(name),"font probe has explicit diagnostic filename");Bitmap probe=composedReference();
        try{
            Canvas canvas=new Canvas(probe);ui.background(canvas);int save=canvas.save();canvas.clipRect(0,28,240,290);canvas.drawBitmap(ui.artwork.themeImage("Input_image"),0,28,null);canvas.restoreToCount(save);
            for(int index=0;index<5;index++){
                int size=22+index,baseline=70+40*index;Paint font=ink(size,ui.artwork.color("Input_text"));canvas.drawText("A",11,baseline,font);
                Rect bounds=new Rect();font.getTextBounds("A",0,1,bounds);
                log.append("INFO fontProbe size=").append(size).append(" x=11 baseline=").append(baseline).append(" advance=").append(font.measureText("A")).append(" glyphBounds=").append(bounds.toShortString()).append('\n');
            }
            quantizeComposedReference(probe);File directory=new File(getTargetContext().getFilesDir(),"fidelity-improvements-04");
            if(!directory.isDirectory()&&!directory.mkdirs())throw new AssertionError("Cannot create diagnostic export directory");
            File output=new File(directory,name);try(FileOutputStream file=new FileOutputStream(output)){check(probe.compress(Bitmap.CompressFormat.PNG,100,file),"font probe PNG encoded after native final floor565 conversion");}
            check(output.isFile()&&output.length()>0,"caret-free original-font size22..26 probe retained");exports.add(output.getAbsolutePath());
        }finally{probe.recycle();}
    }
    private void expectedSms(Canvas canvas,SonyEditor editor) throws Exception {
        ui.background(canvas);int save=canvas.save();canvas.clipRect(0,28,240,290);
        canvas.drawBitmap(ui.artwork.themeImage("Input_image"),0,28,null);
        if(editor.sentenceCase)canvas.drawBitmap(ui.artwork.icon(editor.uppercaseNext()?60323:60318),138,32,null);
        Paint font=ink(25,ui.artwork.color("Input_text")),caret=new Paint();caret.setColor(ui.artwork.color("Input_text"));
        String[] lines=editor.text.split("\n",-1);int start=0;
        for(int row=0;row<lines.length;row++){
            int baseline=92+row*32;canvas.drawText(lines[row],12,baseline,font);
            if(editor.cursor>=start&&editor.cursor<=start+lines[row].length()){
                float x=11+font.measureText(lines[row],0,editor.cursor-start);canvas.drawRect(x,baseline-24,x+1,baseline-7,caret);
            }start+=lines[row].length()+1;
        }canvas.restoreToCount(save);
    }
    private void checkSmsFrame(SonyApp app,String label) throws Exception {
        SonyEditor body=(SonyEditor)field(app,"body");check(body.sentenceCase&&body.hashSeparators,"actual SMS editor enables observed sentence-case/separator profile: "+label);
        Bitmap actual=stage.originalView.copyNativeFrame(),expected=composedReference();try{
            check(stage.originalView.renderError()==null,"actual SMS renderer succeeds: "+label);expectedSms(new Canvas(expected),body);
            quantizeComposedReference(expected);
            sameRegion(actual,expected,0,28,240,290,"actual SMS Input1 origin28/unscaled, mode icon, text/caret profile: "+label);
        }finally{actual.recycle();expected.recycle();}
    }
    private Bitmap floorSampled(String property,int width,int height) throws Exception {
        Bitmap source=ui.artwork.themeImage(property);int[] pixels=new int[width*height];
        for(int y=0;y<height;y++)for(int x=0;x<width;x++)pixels[y*width+x]=source.getPixel(x*source.getWidth()/width,y*source.getHeight()/height);
        Bitmap result=Bitmap.createBitmap(pixels,width,height,Bitmap.Config.ARGB_8888);result.setDensity(Bitmap.DENSITY_NONE);return result;
    }
    private void smsOverlayGeometry() throws Exception {
        Bitmap actual=blank(),expected=blank(),highlight=floorSampled("Morelist_highlight_image",176,33);try{
            ui.messageMore(new Canvas(actual),Arrays.asList("","","","","",""),1,"","");
            Canvas ref=new Canvas(expected);Paint frame=new Paint();frame.setColor(ui.artwork.color("Morelist_frame"));ref.drawRect(28,95,240,289,frame);
            frame.setColor(ui.artwork.color("Morelist"));ref.drawRect(29,96,238,288,frame);ref.drawBitmap(highlight,41,132,null);
            sameRegion(actual,expected,0,28,240,290,"SMS More frame28,95..240,289 and floor-sampled176x33 highlight row pitch31");
        }finally{actual.recycle();expected.recycle();highlight.recycle();}
    }
    private void checkReviewPanel() throws Exception {
        Bitmap actual=stage.originalView.copyNativeFrame(),expected=composedReference();try{
            Canvas ref=new Canvas(expected);ui.background(ref);ref.drawBitmap(ui.artwork.themeImage("Input_small_image"),0,64,null);ref.drawBitmap(ui.artwork.icon(60816),10,80,null);
            quantizeComposedReference(expected);
            sameRegion(actual,expected,0,64,240,153,"actual Send review uses original Input2 and envelope60816 at10,80");
        }finally{actual.recycle();expected.recycle();}
    }
    private void checkBlankRightSoftkey() throws Exception {
        Bitmap actual=stage.originalView.copyNativeFrame(),expected=composedReference();try{
            ui.background(new Canvas(expected));quantizeComposedReference(expected);
            sameRegion(actual,expected,160,290,240,320,"actual popup empty RSK erases backdrop Back/More label to original navigation art");
        }finally{actual.recycle();expected.recycle();}
    }

    private void smsComposeFlow() throws Exception {
        stage.home();stage.navigation().openMain();stage.navigation().selectIndex(4);stage.activate();
        check(stage.navigation().screen()==NativeNavigation.Screen.LIST,"chooser backdrop is original Messaging menu");
        stage.openSonyApp("Msg_WriteNew",new Bundle());SonyApp app=stage.activeApp();check(app instanceof SonyMessagesApp&&fixtures.contains(app),"new SMS uses isolated actual module");
        check("TYPE_CHOOSER".equals(app.save().getString("page")),"Write new opens original type chooser");exportFrame("chooser.png");test("chooser empty RSK clears menu backdrop label",this::checkBlankRightSoftkey);
        key(app,SonyApp.SELECT);check("BODY".equals(app.save().getString("page")),"text-message chooser opens body before recipient");
        exportFrame("blankSMS.png");test("SMS blank panel/caret/mode raster",()->checkSmsFrame(app,"blank"));
        check(app.key(0,'2',0),"actual body receives first multi-tap2");check("A".equals(app.save().getBundle("body").getString("text")),"actual first letter is A");
        exportFrame("bodyA.png");test("SMS first-letter raster",()->checkSmsFrame(app,"A"));
        app.key(KeyEvent.KEYCODE_POUND,'#',0);exportFrame("separator.png");
        app.key(0,'2',0);check("A a".equals(app.save().getBundle("body").getString("text")),"actual firmware sequence2 Pound2 produces same-line A space a");
        key(app,SonyApp.RSK);
        for(int i=0;i<4;i++)key(app,SonyApp.DOWN);
        key(app,SonyApp.SELECT);key(app,SonyApp.DOWN);key(app,SonyApp.SELECT);
        check("BODY_MARK".equals(app.save().getString("page")),"Mark & copy opens actual editor");
        key(app,SonyApp.SELECT);key(app,SonyApp.LEFT);key(app,SonyApp.LEFT);
        exportFrame("marked.png");
        check("A a".equals(app.save().getBundle("body").getString("text")),"mark does not edit the body");
        key(app,SonyApp.BACK);
        check("BODY".equals(app.save().getString("page")),"mark cancellation returns to editor");
        SonyEditor body=(SonyEditor)field(app,"body");body.set("A\n");test("SMS explicit newline caret raster",()->checkSmsFrame(app,"explicit A newline caret100..116"));
        app.key(0,'2',0);check("A\nA".equals(app.save().getBundle("body").getString("text")),"actual body capitalizes first letter after explicit fixture newline");
        exportFrame("bodyAnewlineA.png");test("SMS explicit two-row text raster",()->checkSmsFrame(app,"A newline A, baseline pitch32"));
        key(app,SonyApp.RSK);check("BODY_MORE".equals(app.save().getString("page")),"body right softkey opens original More overlay");
        Field more=SonyMessagesApp.class.getDeclaredField("BODY_MORE_ROWS");more.setAccessible(true);
        check(Arrays.equals((String[])more.get(null),new String[]{"Add symbol","Add item","To picture msg","Writing options","Copy & paste","Info"}),"six observed T9-off body More rows/order");exportFrame("bodyMore.png");test("body More empty RSK clears editor label",this::checkBlankRightSoftkey);
        Bundle saved=app.save();app.pause();app.restore(saved);app.resume();check("BODY_MORE".equals(app.save().getString("page")),"body More restores without replaying option");
        key(app,SonyApp.RSK);key(app,SonyApp.LSK);check("RECIPIENT_CHOOSER".equals(app.save().getString("page"))&&app.save().getInt("recipient_selection")==1,"Continue opens Send to with Contacts default focus");
        key(app,SonyApp.UP);key(app,SonyApp.SELECT);check("NUMBER".equals(app.save().getString("page")),"Enter phone no opens numeric editor without contacts access request");
        type(app,"5550100");key(app,SonyApp.LSK);check("SEND_REVIEW".equals(app.save().getString("page")),"numeric OK opens explicit Send review");
        exportFrame("review.png");test("SMS review original panel/envelope raster",this::checkReviewPanel);check(!(Boolean)field(app,"sending"),"rendering review never sends");
        key(app,SonyApp.SELECT);key(app,SonyApp.CALL);check("SEND_REVIEW".equals(app.save().getString("page"))&&!(Boolean)field(app,"sending"),"review Select/Call cannot dispatch SMS");
        saved=app.save();app.pause();app.restore(saved);app.resume();check("SEND_REVIEW".equals(app.save().getString("page"))&&!(Boolean)field(app,"sending"),"review lifecycle restore never sends");
        key(app,SonyApp.RSK);check("REVIEW_MORE".equals(app.save().getString("page")),"review More");
        exportFrame("review-more.png");key(app,SonyApp.SELECT);
        check("NUMBER".equals(app.save().getString("page")),"edit number");
        key(app,SonyApp.RSK);check("NUMBER_MORE".equals(app.save().getString("page")),"number More");
        exportFrame("numeric-more.png");key(app,SonyApp.BACK);
        check("NUMBER".equals(app.save().getString("page")),"cancel one level");
        key(app,SonyApp.SELECT);key(app,SonyApp.RSK);key(app,SonyApp.DOWN);key(app,SonyApp.SELECT);
        check("RECIPIENT_CHOOSER".equals(app.save().getString("page"))&&!(Boolean)field(app,"sending"),"remove recipient leaves unsent body");
        // Never press LSK/Send on SEND_REVIEW, including synthetic repeats.
        Bundle external=new Bundle();external.putString(MessagesContract.ADDRESS,"5550100");external.putString(MessagesContract.BODY,"Prefilled test body");
        stage.openSonyApp("Msg_WriteNew",external);check("BODY".equals(app.save().getString("page"))&&"5550100".equals(app.save().getBundle("number").getString("text"))&&"Prefilled test body".equals(app.save().getBundle("body").getString("text")),"external prefill bypasses type chooser into body");
        check(!(Boolean)field(app,"sending"),"external number/body prefill never auto-sends");
        saved=app.save();SharedPreferences prefs=storage.getSharedPreferences("sony_messages",Context.MODE_PRIVATE);Map<String,?> beforeExit=new HashMap<>(prefs.getAll());
        key(app,SonyApp.BACK);Bundle exit=app.save();check("EXIT_CHOOSER".equals(exit.getString("page"))&&exit.getInt("exit_selection")==0,"body Back opens three-choice exit dialog with Save default, no action");
        check(beforeExit.equals(prefs.getAll())&&exit.getLong("draft_id",-1)==saved.getLong("draft_id",-1)&&!(Boolean)field(app,"busy"),"opening exit chooser neither commits nor discards draft");render("three-choice SMS exit dialog");
        key(app,SonyApp.DOWN);key(app,SonyApp.DOWN);exit=app.save();check(exit.getInt("exit_selection")==2,"exit dialog offers Continue writing as third choice");
        app.pause();app.restore(exit);app.resume();Bundle restoredExit=app.save();check("EXIT_CHOOSER".equals(restoredExit.getString("page"))&&restoredExit.getInt("exit_selection")==2,"exit chooser restores state/focus without replaying selected action");
        check(beforeExit.equals(prefs.getAll())&&!(Boolean)field(app,"busy")&&!(Boolean)field(app,"sending"),"exit chooser recreation does not persist, discard or send");
        key(app,SonyApp.BACK);check("BODY".equals(app.save().getString("page"))&&"Prefilled test body".equals(app.save().getBundle("body").getString("text")),"Back safely cancels exit dialog and preserves body");stage.home();
    }

    @SuppressWarnings("unchecked")
    private void syntheticContact()throws Exception{
        if(SonyInCallService.hasCalls()){log.append("SKIP phone fixture during active call\n");return;}
        Bundle[] routed={null};
        onUi(()->{
            SonyUi isolated=new SonyUi(storage,stage.originalView.artwork,stage.originalView.chrome,
                    ()->{},()->{},(route,args)->{if("Msg_WriteNew".equals(route))routed[0]=args;});
            SonyPhoneApp app=new SonyPhoneApp(isolated);
            SonyApp previous=stage.activeApp();
            Field active=NativeLauncherActivity.class.getDeclaredField("activeApp");active.setAccessible(true);
            try{
                // Open without resume, observer or provider query. Supply in-memory rows.
                Class<?> row=Class.forName("dev.k770.nativeui.phone.PhoneData$Contact");
                Class<?> number=Class.forName("dev.k770.nativeui.phone.PhoneData$Number");
                Object entry=construct(row,new Class<?>[]{long.class,String.class,String.class},91L,"Eva","fixture");
                List<Object> numbers=(List<Object>)field(entry,"numbers");
                for(int i=0;i<2;i++)numbers.add(construct(number,new Class<?>[]{long.class,long.class,String.class,int.class},
                        100L+i,101L,"555010"+i,i==0?2:1));
                Object amy=construct(row,new Class<?>[]{long.class,String.class,String.class},90L,"Amy","fixture");
                storage.syntheticContacts=true;
                Bundle jump=new Bundle();jump.putInt("initialDigit",3);
                app.open("Phonebook",jump);
                java.lang.reflect.Method accept=SonyPhoneApp.class.getDeclaredMethod("acceptContactRows",List.class);
                accept.setAccessible(true);
                accept.invoke(app,java.util.Arrays.asList(amy,entry));
                check((Integer)field(app,"contactSelected")==2&&"E".equals(field(app,"searchInitial")),"deferred standby search");
                type(app,"2");check((Integer)field(app,"contactSelected")==1,"jump to Amy");
                app.key(KeyEvent.KEYCODE_3,'3',1);
                check((Integer)field(app,"contactSelected")==1,"held key repeat ignored");
                Field page=SonyPhoneApp.class.getDeclaredField("page");page.setAccessible(true);page.setInt(app,1);
                active.set(stage,app);storage.syntheticContacts=true;
                type(app,"3");check("E".equals(field(app,"searchInitial")),"phonebook jump to E");
                exportFrame("phone-jump.png");key(app,SonyApp.RSK);
                for(int i=0;i<5;i++)key(app,SonyApp.DOWN);
                key(app,SonyApp.SELECT);
                check(page.getInt(app)==15,"default number page");exportFrame("phone-default.png");
                key(app,SonyApp.DOWN);key(app,SonyApp.SELECT);
                check(storage.getSharedPreferences("phone_defaults",0).getLong("contact.91",-1)==101,"synthetic preferred number");
                key(app,SonyApp.RSK);key(app,SonyApp.DOWN);key(app,SonyApp.DOWN);key(app,SonyApp.DOWN);
                key(app,SonyApp.DOWN);exportFrame("phone-share.png");key(app,SonyApp.SELECT);
                stage.originalView.copyNativeFrame().recycle();
                key(app,SonyApp.SELECT);
            }finally{storage.syntheticContacts=false;active.set(stage,previous);app.destroy();}
        });
        waitForIdleSync();
        onUi(()->{
            check(routed[0]!=null&&"Eva\n5550101".equals(routed[0].getString(MessagesContract.BODY))
                    &&!routed[0].containsKey(MessagesContract.ADDRESS),"contact shares preferred number without recipient");
            stage.openSonyApp("Msg_WriteNew",routed[0]);SonyApp sms=stage.activeApp();
            Bundle state=sms.save();
            check("BODY".equals(state.getString("page"))&&"Eva\n5550101".equals(state.getBundle("body").getString("text"))
                    &&state.getBundle("number").getString("text","").isEmpty()&&!(Boolean)field(sms,"sending"),"editable unsent contact draft");
            stage.home();
        });
    }

    private void smallEditorExports() throws Exception {
        // Restore only unsaved synthetic editor state; do not resume organizer alarms or request contacts access.
        SonyApp previous=stage.activeApp();Field active=NativeLauncherActivity.class.getDeclaredField("activeApp");active.setAccessible(true);
        SonyOrganizerApp note=new SonyOrganizerApp(ui);try{
            Bundle saved=new Bundle();saved.putString("feature","notes");saved.putString("entry","Menu_ViewNotes");saved.putString("screen","edit");saved.putString("edit","note");saved.putString("parent","list");
            SonyEditor editor=new SonyEditor();editor.sentenceCase=true;saved.putBundle("editor",editor.save());note.restore(saved);active.set(stage,note);
            check("edit".equals(note.save().getString("screen")),"unsaved isolated Note editor fixture");exportFrame("smallnote.png");
        }finally{active.set(stage,previous);note.destroy();}
        if(SonyInCallService.hasCalls()){log.append("SKIP contact-name export: active call would replace editor; no call state changed\n");return;}
        SonyPhoneApp contact=new SonyPhoneApp(ui);try{
            Bundle saved=new Bundle();saved.putInt("page",6);saved.putLong("contact",-1);saved.putLong("phoneData",-1);
            SonyEditor editor=new SonyEditor();editor.sentenceCase=true;saved.putBundle("editor",editor.save());contact.restore(saved);active.set(stage,contact);
            check(contact.save().getInt("page")==6&&contact.save().getLong("contact")==-1,"unsaved new contact-name fixture has no provider identity");exportFrame("contact-name.png");
        }finally{active.set(stage,previous);contact.destroy();}
    }

    private void literalPaletteInsertion() {
        SonyEditor editor=new SonyEditor();editor.key(0,'2',0);check(editor.insertText("."),"palette literal insertion accepts period");editor.key(0,'2',0);
        check("a.a".equals(editor.text),"literal palette insertion commits pending multi-tap");
        check(editor.insertText("\n\u2029"),"literal palette API accepts LF and paragraph separator");
        editor.set("A\ud83d\ude42B");editor.cursor=2;check(editor.insertText("." )&&"A.\ud83d\ude42B".equals(editor.text)&&editor.cursor==2,"literal insertion snaps invalid mid-surrogate cursor left");
        String before=editor.text;check(!editor.insertText("\ud800")&&!editor.insertText("\udc00")&&equal(before,editor.text),"literal insertion rejects isolated surrogates without modifying body");
        editor.set("A");editor.maximum=2;check(!editor.insertText("\ud83d\ude42")&&"A".equals(editor.text),"literal insertion measures capacity in UTF16 units");
        editor.maximum=3;check(editor.insertText("\ud83d\ude42")&&editor.text.length()==3,"literal insertion accepts complete pair at exact capacity");
    }
    private void paletteIconPixels() throws Exception {
        Bitmap frame=stage.originalView.copyNativeFrame();try{
            check(stage.originalView.renderError()==null,"actual symbol palette draws original bank icons");int icons=0;
            for(int index=0;index<OriginalSymbolPalette.SIZE;index++){
                int id=OriginalSymbolPalette.iconId(index);if(id==0)continue;icons++;
                OriginalIcon original=ui.artwork.resources.icon(id);int[] source=original.copyArgb();int left=23+27*(index%7),top=86+26*(index/7),compared=0;
                for(int y=0;y<original.height;y++)for(int x=0;x<original.width;x++){
                    int color=source[y*original.width+x];if((color>>>24)!=255)continue;
                    int r=color&255,g=(color>>>8)&255,b=(color>>>16)&255;
                    int expected=0xff000000|((r>>3)*255/31<<16)|((g>>2)*255/63<<8)|((b>>3)*255/31);
                    if(frame.getPixel(left+x,top+y)!=expected)throw new AssertionError("Original symbol icon "+id+" cell"+index+" pixel"+x+","+y);compared++;
                }check(compared>0,"original symbol icon "+id+" opaque bytes at recovered x23+27col/y86+26row: "+compared);
            }check(icons==12,"all12 recovered PUA icon cells compared against original opaque pixels");
        }finally{frame.recycle();}
    }
    private void symbolPaletteFlow() throws Exception {
        check(OriginalSymbolPalette.SIZE==49&&OriginalSymbolPalette.COLUMNS==7&&OriginalSymbolPalette.ROWS==7,"recovered symbol page is49cells/7x7");
        int literal=0,firstIcon=-1;for(int i=0;i<OriginalSymbolPalette.SIZE;i++){
            if(OriginalSymbolPalette.iconId(i)==0){check(OriginalSymbolPalette.plainText(i)!=null,"literal symbol has text conversion at cell"+i);literal++;}
            else{check(OriginalSymbolPalette.plainText(i)==null,"original PUA icon has no invented transport text at cell"+i);if(firstIcon<0)firstIcon=i;}
        }check(literal==37&&firstIcon==12&&".".equals(OriginalSymbolPalette.plainText(0)),"37literal cells and first period/first PUA positions");
        check("\n".equals(OriginalSymbolPalette.plainText(34))&&"\u2029".equals(OriginalSymbolPalette.plainText(35)),"palette LF/U2029 data retained while display glyphs remain qualified");
        stage.home();Bundle args=new Bundle();args.putString(MessagesContract.ADDRESS,"5550100");args.putString(MessagesContract.BODY,"Palette fixture");stage.openSonyApp("Msg_WriteNew",args);
        SonyApp app=stage.activeApp();check(app instanceof SonyMessagesApp&&fixtures.contains(app),"symbol workflow uses isolated actual message module");
        key(app,SonyApp.RSK);key(app,SonyApp.SELECT);check("SYMBOLS".equals(app.save().getString("page"))&&app.save().getInt("symbol_selection")==0,"first More/Add symbol opens palette with period focused");
        exportFrame("symbolPalette.png");test("actual symbol palette original icon pixels",this::paletteIconPixels);
        key(app,SonyApp.RSK);check("BODY".equals(app.save().getString("page"))&&"Palette fixture".equals(app.save().getBundle("body").getString("text")),"palette Cancel returns unchanged body");
        key(app,SonyApp.RSK);key(app,SonyApp.SELECT);key(app,SonyApp.SELECT);
        check("BODY".equals(app.save().getString("page"))&&"Palette fixture.".equals(app.save().getBundle("body").getString("text")),"selecting first literal period inserts once and returns to body");
        key(app,SonyApp.RSK);key(app,SonyApp.SELECT);key(app,SonyApp.DOWN);for(int i=0;i<5;i++)key(app,SonyApp.RIGHT);
        Bundle before=app.save();check(before.getInt("symbol_selection")==12,"physical palette movement reaches first original pictogram");
        SharedPreferences prefs=storage.getSharedPreferences("sony_messages",Context.MODE_PRIVATE);Map<String,?> journal=new HashMap<>(prefs.getAll());key(app,SonyApp.SELECT);Bundle rejected=app.save();
        check("NOTICE".equals(rejected.getString("page"))&&equal(before.getBundle("body").getString("text"),rejected.getBundle("body").getString("text"))&&equal(before.getBundle("number").getString("text"),rejected.getBundle("number").getString("text")),"PUA selection reports unavailable without changing body or recipient");
        check(journal.equals(prefs.getAll())&&!(Boolean)field(app,"sending"),"PUA rejection preserves isolated journal and never sends");
        app.pause();app.restore(rejected);app.resume();check("SYMBOLS".equals(app.save().getString("page"))&&app.save().getInt("symbol_selection")==12,"unavailable PUA notice restores palette focus without insertion");
        key(app,SonyApp.BACK);check("BODY".equals(app.save().getString("page")),"Back leaves symbol palette safely");stage.home();
    }

    private void renderedEditors() throws Exception {
        for (int kind=0;kind<3;kind++) {
            SonyEditor e = new SonyEditor(); Bitmap actual=blank(), expected=blank();
            try {
                Canvas a=new Canvas(actual), b=new Canvas(expected); ui.background(a); ui.background(b);
                int x=kind==0?6:21, baseline=kind==0?88:kind==1?175:207, height=kind==0?21:17;
                if(kind==0) ui.editor(a,"Note",e,"Save","Cancel"); else ui.smallEditor(a,"Note",kind==2?"Name:":null,e,"Save","Cancel");
                b.drawBitmap(ui.artwork.themeImage(kind==0?"Input_image":"Input_small_image"),0,kind==0?24:64,null);
                Paint caret=new Paint(); caret.setColor(ui.artwork.color("Input_text")); b.drawRect(x,baseline-height,x+1,baseline,caret);
                sameRegion(actual,expected,x,baseline-height,x+2,baseline,"real empty caret position/height profile " + kind);
                if(kind==0)sameRegion(actual,expected,x,64,x+2,67,"generic caret preserves background above its 21px extent");
                if(kind==2) { b.drawText("Name:",21,182,ink(25,ui.artwork.color("Input_text"))); sameRegion(actual,expected,21,159,100,184,"small Name label original StringInputFont25 baseline182"); }
            } finally {actual.recycle();expected.recycle();}
        }
        SonyEditor e=new SonyEditor("  A  \ud83d\ude42  B  ",false); e.cursor=2;
        Bitmap actual=blank(),expected=blank();
        try {
            Canvas a=new Canvas(actual),b=new Canvas(expected); ui.background(a);ui.background(b);ui.editor(a,"Note",e,"Save","Cancel");
            b.drawBitmap(ui.artwork.themeImage("Input_image"),0,24,null);
            Paint p=ink(22,ui.artwork.color("Input_text")); b.drawText(e.text,6,88,p);
            float x=6+p.measureText("  "); Paint caret=new Paint();caret.setColor(ui.artwork.color("Input_text"));b.drawRect(x,67,x+1,88,caret);
            sameRegion(actual,expected,6,64,233,91,"render preserves repeated/leading/trailing whitespace and actual insertion caret");
        } finally {actual.recycle();expected.recycle();}
        StringBuilder text=new StringBuilder();for(int i=0;i<20;i++)text.append("Row ").append((char)('A'+i)).append("  \ud83d\ude42  text\n");
        e.set(text.toString());e.cursor=0;
        actual=blank(); try {
            ui.editor(new Canvas(actual),"Note",e,"Save","Cancel");check(e.visibleFirstLine(8)==0,"rendered long editor starts at cursor, not tail");
            int[] starts=(int[])field(e,"lineStarts"),ends=(int[])field(e,"lineEnds");
            for(int i=0;i<starts.length;i++) {
                check(starts[i]==0||!Character.isLowSurrogate(e.text.charAt(Math.min(starts[i],e.text.length()-1))),"rendered row starts at codepoint boundary " + i);
                check(ends[i]==e.text.length()||!Character.isLowSurrogate(e.text.charAt(ends[i])),"rendered row ends at codepoint boundary " + i);
                if(i+1<starts.length)check(starts[i+1]==ends[i]||starts[i+1]==ends[i]+1&&e.text.charAt(ends[i])=='\n',"wrapped row offsets preserve every whitespace character " + i);
            }
            for(int i=0;i<15;i++)e.key(SonyApp.DOWN,0,0);
            ui.editor(new Canvas(actual),"Note",e,"Save","Cancel");check(e.cursorLine()==15&&e.visibleFirstLine(8)==8,"actual draw scrolls to moved cursor row15");
            SonyEditor restored=new SonyEditor();restored.restore(e.save());ui.editor(new Canvas(actual),"Note",restored,"Save","Cancel");check(restored.cursor==e.cursor&&restored.visibleFirstLine(8)==8,"rendered editor restores cursor and viewport");
        }finally{actual.recycle();}
    }

    private void chrome() throws Exception {
        for(boolean desktop:new boolean[]{false,true}) {
            Bitmap actual=blank(),expected=blank();try{
                Canvas a=new Canvas(actual),b=new Canvas(expected);Paint p=ink(22,ui.artwork.color(desktop?"Desktop_title_text":"Title_text"));p.setTextAlign(Paint.Align.CENTER);
                if(desktop)ui.chrome.drawTitle(a,"Messaging");else ui.title(a,"Messaging");
                b.save();b.clipRect(0,28,240,64);b.drawText("Messaging",120,51,p);b.restore();
                sameRegion(actual,expected,0,28,240,64,desktop?"desktop title keeps desktop ink RGB565":"shared menu title uses Title_text RGB565");
            }finally{actual.recycle();expected.recycle();}
        }
        for(int selected:new int[]{0,1,6,8}) {
            Bitmap actual=blank(),expected=blank();try{
                List<String> rows=Arrays.asList("","","","","","","","","","","");ui.list(new Canvas(actual),"",rows,selected,"","");
                int y=64+Math.min(selected,6)*31;new Canvas(expected).drawBitmap(ui.artwork.themeImage("Highlight_small_image"),null,new Rect(0,y,231,y+32),null);
                sameRegion(actual,expected,0,62,240,290,"list highlight y64 pitch31 height32 selected"+selected);
            }finally{actual.recycle();expected.recycle();}
        }
        stage.home();stage.navigation().openMain();stage.navigation().selectIndex(4);stage.activate();
        check(stage.navigation().screen()==NativeNavigation.Screen.LIST,"original Messaging inline list available");
        stage.navigation().selectIndex(0);Bitmap frame=stage.originalView.copyNativeFrame();try{
            check(stage.originalView.renderError()==null,"actual original list draws without fallback");int compared=0;
            List<OriginalMenu.Entry> entries=stage.navigation().entries();
            for(int row=0;row<Math.min(7,entries.size());row++)for(OriginalMenu.Icon icon:entries.get(row).icons())if("left".equals(icon.position())){
                OriginalIcon raw=ui.artwork.resources.icon(icon.identifier());int[] pixels=raw.copyArgb();int top=64+row*31+(33-raw.height)/2;
                for(int y=0;y<raw.height;y++)for(int x=0;x<raw.width;x++){
                    int color=pixels[y*raw.width+x],py=top+y;if((color>>>24)!=255||py<62||py>=290)continue;
                    int r=color&255,g=(color>>>8)&255,b=(color>>>16)&255;
                    int rgb=0xff000000|((r>>3)*255/31<<16)|((g>>2)*255/63<<8)|((b>>3)*255/31);
                    if(py<64+row*31||py>=64+(row+1)*31)continue;
                    if(frame.getPixel(4+x,py)!=rgb)throw new AssertionError("Original list icon x4,row"+row+" pixel "+x+","+y);
                    compared++;
                }
            }check(compared>=16,"original inline menu icon positions verified from actual icon bytes");
        }finally{frame.recycle();stage.home();}
    }

    private void messages() throws Exception {
        String[] ids={"Msg_Sett_SMS","Msg_Sett_SMS_ServiceCentre","Msg_Sett_Unified_DeliveryReport","Msg_Sett_VoiceMail","Msg_Sett_MessageAlert"};
        String[] pages={"SMS_SETTINGS","SERVICE_SETTINGS","REPORT_SETTINGS","SETTING_NUMBER","ALERT_SETTINGS"};
        for(int i=0;i<ids.length;i++) {
            SonyApp app=open(ids[i],"messages");Bundle state=app.save();check(pages[i].equals(state.getString("page")),"exact settings page "+ids[i]);
            app.pause();app.restore(state);app.resume();check(pages[i].equals(app.save().getString("page")),"settings page Bundle restore "+ids[i]);render("restored "+ids[i]);
        }
        SharedPreferences prefs=storage.getSharedPreferences("sony_messages",Context.MODE_PRIVATE);
        for(String id:new String[]{"Msg_Sett_Unified_DeliveryReport","Msg_Sett_MessageAlert"}) {
            SonyApp app=open(id,"messages");
            boolean alert=id.equals("Msg_Sett_MessageAlert");
            if(alert){key(app,SonyApp.UP);key(app,SonyApp.UP);key(app,SonyApp.UP);}
            else key(app,SonyApp.DOWN);
            key(app,SonyApp.SELECT);
            if(alert){render("confirm alert Off");key(app,SonyApp.LSK);}
            String pref=id.contains("Delivery")?"settings.delivery_reports":"settings.incoming_alerts";
            check(!prefs.getBoolean(pref,true),"Off commits isolated local preference "+pref);render("saved "+id);
            key(app,SonyApp.RSK);key(app,SonyApp.UP);key(app,SonyApp.SELECT);
            if(alert){render("confirm original channel");key(app,SonyApp.LSK);}
            check(prefs.getBoolean(pref,false),"On commits isolated local preference "+pref);
        }
        for(String id:new String[]{"Msg_Sett_SMS_ServiceCentre","Msg_Sett_VoiceMail"}) {
            boolean voice=id.equals("Msg_Sett_VoiceMail");
            SonyApp app=open(id,"messages");
            if(!voice){key(app,SonyApp.DOWN);key(app,SonyApp.SELECT);}
            type(app,"+5550100");
            Bundle saved=app.save();check("SETTING_NUMBER".equals(saved.getString("page")),"local number editor "+id);
            app.pause();app.restore(saved);app.resume();check("+5550100".equals(app.save().getBundle("setting_number").getString("text")),"number editor survives restore "+id);render("restored number "+id);
            key(app,SonyApp.LSK);String pref=id.contains("ServiceCentre")?"settings.service_centre":"settings.voicemail";
            check("+5550100".equals(prefs.getString(pref,"")),"local override saved without telephony action "+pref);
            app=open(id,"messages");
            if(!voice){key(app,SonyApp.DOWN);key(app,SonyApp.SELECT);}
            type(app,"9");key(app,voice?SonyApp.BACK:SonyApp.RSK);
            check("+5550100".equals(prefs.getString(pref,"")),"Cancel preserves stored override "+pref);
        }
        stage.home();
    }

    private void profiles() throws Exception {
        final SonyApp[] app={null};onUi(()->app[0]=open("SelectProfile_Id","profiles"));
        await("isolated profile catalog ready",()->!(Boolean)field(app[0],"busy")&&field(app[0],"catalog")!=null);
        onUi(()->{
            Object page=field(app[0],"page");List<?> rows=(List<?>)field(page,"items");check(rows.size()==7,"all seven original profiles present");
            for(int i=0;i<7;i++)check(ProfileModel.originalName(i).equals(field(rows.get(i),"label")),"original profile order/name "+i);
            key(app[0],SonyApp.SELECT);check("Apply".equals(field(field(app[0],"page"),"left")),"profile selection opens review before Apply");render("profile review, no Apply");
            key(app[0],SonyApp.RSK);key(app[0],SonyApp.DOWN);key(app[0],SonyApp.RSK);key(app[0],SonyApp.DOWN);key(app[0],SonyApp.SELECT);
            Object editor=field(field(app[0],"page"),"editor");check(editor instanceof SonyEditor,"non-Normal profile Rename editor");
            ((SonyEditor)editor).set("Local profile \ud83d\ude42");key(app[0],SonyApp.LSK);
        });
        await("local profile rename persisted",()->!(Boolean)field(app[0],"busy")&&new File(storage.directory,"profiles.bin").isFile());
        onUi(()->{
            key(app[0],SonyApp.RSK);Object rows=field(field(app[0],"page"),"items");check("Local profile \ud83d\ude42".equals(field(((List<?>)rows).get(1),"label")),"renamed profile reflected in list");
            Bundle saved=app[0].save();check(saved.getInt("profile")==1,"selected profile saved");app[0].pause();app[0].restore(saved);app[0].resume();
        });
        await("profile restore reloads local catalog",()->!(Boolean)field(app[0],"busy")&&field(app[0],"catalog")!=null);
        onUi(()->{
            Object page=field(app[0],"page");check((Boolean)field(page,"root")&&(Integer)field(page,"selected")==1,"restore returns safe root/focus, no replay of review/editor/Apply");
            check("Local profile \ud83d\ude42".equals(field(((List<?>)field(page,"items")).get(1),"label")),"profile local rename survives cold catalog reload");render("restored Profiles");stage.home();
        });
    }

    private void music() throws Exception {
        SonyApp[] app={null};onUi(()->app[0]=open("MediaPlayer","media"));
        await("music persistence and read-only library complete",()->(Boolean)field(app[0],"stateLoaded")&&!(Boolean)field(app[0],"loading"));
        onUi(()->{
            Field music=SonyMediaApp.class.getDeclaredField("MUSIC");music.setAccessible(true);check(Arrays.equals((String[])music.get(null),new String[]{"Sony Ericsson","Now playing","Artists","Tracks","Playlists"}),"music menu order includes playlists");
            key(app[0],SonyApp.SELECT);check("NOW".equals(app[0].save().getString("page")),"passive Now playing opens");
            Bundle saved=app[0].save();app[0].pause();app[0].restore(saved);app[0].resume();check("NOW".equals(app[0].save().getString("page")),"passive Now playing restores");render("passive Now playing");
        });
        await("passive restored library load settled",()->!(Boolean)field(app[0],"loading"));
        onUi(()->{
            key(app[0],SonyApp.BACK);for(int i=0;i<3;i++)key(app[0],SonyApp.DOWN);key(app[0],SonyApp.SELECT);key(app[0],SonyApp.SELECT);
            check("PLAYLIST_NAME".equals(app[0].save().getString("page")),"new playlist editor opens");type(app[0],"Local playlist");key(app[0],SonyApp.LSK);
        });
        await("isolated empty playlist committed",()->!(Boolean)field(app[0],"playlistBusy"));
        onUi(()->{
            check("PLAYLIST_ADD".equals(app[0].save().getString("page")),"new playlist enters mark picker");
            key(app[0],SonyApp.BACK);
            check("PLAYLIST".equals(app[0].save().getString("page")),"new empty local playlist saved without playback");render("empty local playlist");
            Bundle saved=app[0].save();app[0].pause();app[0].restore(saved);app[0].resume();check("PLAYLISTS".equals(app[0].save().getString("page")),"playlist restore returns safe list");
            check(storage.creates==0,"passive music never requests service creation");if(!baselinePlayback)check(!SonyPlaybackService.running(),"open/restore/local playlist keep service stopped");stage.home();
        });
    }

    private void cleanup() throws Exception {
        // Destroy/pause first, then wait serial module IO before deleting only unique fixtures.
        if(stage!=null&&!stage.isDestroyed()) {
            destroyed=new CountDownLatch(1);onUi(()->{stage.home();if(stage.originalView!=null)stage.originalView.stop();stage.finish();});
            check(destroyed.await(15,TimeUnit.SECONDS),"Activity destroyed before fixture cleanup");
        }
        onUi(()->{for(SonyApp app:fixtures)if(!(Boolean)field(app,"destroyed"))app.destroy();});
        for(SonyApp app:fixtures)if(app instanceof SonyMediaApp||app instanceof SonyProfilesApp) {
            ExecutorService executor=(ExecutorService)field(app,app instanceof SonyMediaApp?"io":"worker");
            check(executor.awaitTermination(15,TimeUnit.SECONDS),"fixture serial IO drained: "+app.appId());
        }
        waitForIdleSync();
        if(storage!=null) {
            for(String name:storage.names){check(getTargetContext().getSharedPreferences(name,Context.MODE_PRIVATE).edit().commit(),"flushed pending writes for unique fixture");check(getTargetContext().deleteSharedPreferences(name),"removed uniquely named preference fixture");}
            if(storage.directory!=null)deleteTree(storage.directory,storage.directory.getCanonicalPath());
        }
    }
    private static void deleteTree(File file,String root) throws Exception {
        String path=file.getCanonicalPath();if(!path.equals(root)&&!path.startsWith(root+File.separator))throw new AssertionError("Fixture cleanup escaped root");
        File[] children=file.listFiles();if(children!=null)for(File child:children)deleteTree(child,root);
        if(file.exists()&&!file.delete())throw new AssertionError("Cannot remove fixture "+file.getName());
    }
    @Override public void onStart() {
        ActivityMonitor blocker=new ActivityMonitor(){@Override public ActivityResult onStartActivity(Intent intent){
            if(intent.getComponent()!=null&&NativeLauncherActivity.class.getName().equals(intent.getComponent().getClassName())&&getTargetContext().getPackageName().equals(intent.getComponent().getPackageName()))return null;
            outgoing.add(new Intent(intent));return new ActivityResult(Activity.RESULT_CANCELED,null);
        }};
        addMonitor(blocker);
        try {
            capture();stage=(NativeLauncherActivity)startActivitySync(new Intent(getTargetContext(),NativeLauncherActivity.class).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK));
            await("original launcher and modules ready",()->stage.originalView!=null&&stage.nativeApplications().size()>=10);
            onUi(this::installFixtures);
            test("pure editor Unicode/wrapped navigation",this::pureEditor);
            test("opt-in SMS sentence case/separator cycle and literal hash defaults",this::sentenceCaseEditor);
            test("literal palette insertion and Unicode capacity",this::literalPaletteInsertion);
            test("actual editor raster/viewport",()->onUi(this::renderedEditors));
            test("observed SMS More overlay geometry",()->onUi(this::smsOverlayGeometry));
            test("menu titles/list metrics/original icons",()->onUi(this::chrome));
            test("message settings local workflows",()->onUi(this::messages));
            test("safe SMS chooser/body/recipient/review and exports",()->onUi(this::smsComposeFlow));
            test("original symbol palette and safe insertion",()->onUi(this::symbolPaletteFlow));
            test("unsaved isolated Note/contact-name exports",()->onUi(this::smallEditorExports));
            test("synthetic contacts and unsent SMS handoff",this::syntheticContact);
            test("caret-free original regular-font diagnostic",()->onUi(this::fontProbe));
            test("profiles local workflows and restore",this::profiles);
            test("passive music and local empty playlist",this::music);
        }catch(Throwable failure){failures++;log.append("FAIL setup\n").append(android.util.Log.getStackTraceString(failure));}
        finally {
            test("lifecycle and fixture cleanup",this::cleanup);
            test("environment invariants",this::verifyEnvironment);removeMonitor(blocker);
        }
        Bundle result=new Bundle();result.putInt("checks",checks);result.putInt("failures",failures);
        result.putStringArrayList("screenshots",exports);
        result.putString("stream",(failures==0?"PASS ":"FAIL ")+checks+" checks; "+failures+" failing groups\n"+log+
                "Limits: profiles use injected read-only device; local music playlist is empty. No Apply, carrier/SIM mutation, call/SMS send, role/permission enrollment, MediaStore mutation or playback. Font raster is Android, not a physical handset proof.\n");
        finish(failures==0?Activity.RESULT_OK:Activity.RESULT_CANCELED,result);
    }
}
