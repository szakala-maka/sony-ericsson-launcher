package dev.k770.nativeui.demo;

import android.app.Activity;
import android.content.SharedPreferences;
import android.content.res.AssetFileDescriptor;
import android.graphics.Canvas;
import android.graphics.Color;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.util.Log;
import android.view.KeyEvent;
import android.view.MotionEvent;
import android.view.SurfaceHolder;
import android.view.SurfaceView;
import android.view.View;
import android.view.ViewGroup;
import dev.k770.nativeui.NativeArtwork;
import dev.k770.nativeui.NativeChrome;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;
import java.util.Locale;

/** Private player for the one original APK asset. No caller-supplied media or external UI. */
public final class DemoActivity extends Activity implements SurfaceHolder.Callback {
    private static final String ASSET = "sony/fs/tpa/user/video/Demo tour.mp4";
    private final Handler main = new Handler(Looper.getMainLooper());
    private final AudioAttributes attributes = new AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_MEDIA).setContentType(AudioAttributes.CONTENT_TYPE_MOVIE).build();
    private DemoSession session;
    private SharedPreferences keys;
    private AudioManager audio;
    private AudioFocusRequest focus;
    private TourView screen;
    private SurfaceHolder surface;
    private MediaPlayer player;
    private boolean resumed, prepared, seeking, playing;
    private int duration;
    private String error;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        session = new DemoSession(getIntent().getStringExtra(DemoSession.EXTRA_PLAY),
                state != null, state == null ? 0 : state.getInt("position"));
        audio = getSystemService(AudioManager.class);
        keys = getSharedPreferences("native-launcher", MODE_PRIVATE);
        setVolumeControlStream(AudioManager.STREAM_MUSIC);
        new Thread(() -> {
            try {
                NativeArtwork art = new NativeArtwork(getApplicationContext());
                NativeChrome chrome = new NativeChrome(getApplicationContext(), art);
                main.post(() -> {
                    if (isFinishing() || isDestroyed()) return;
                    screen = new TourView(art, chrome);
                    setContentView(screen);
                });
            } catch (IOException | RuntimeException failure) {
                Log.e("K770Demo", "Cannot load original chrome", failure);
                main.post(this::finish);
            }
        }, "Demo artwork").start();
    }

    @SuppressWarnings("deprecation")
    @Override protected void onResume() {
        super.onResume();
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_FULLSCREEN
                | View.SYSTEM_UI_FLAG_HIDE_NAVIGATION | View.SYSTEM_UI_FLAG_IMMERSIVE_STICKY
                | View.SYSTEM_UI_FLAG_LAYOUT_STABLE | View.SYSTEM_UI_FLAG_LAYOUT_FULLSCREEN
                | View.SYSTEM_UI_FLAG_LAYOUT_HIDE_NAVIGATION);
        resumed = true;
        prepare();
    }

    @Override public void surfaceCreated(SurfaceHolder holder) {
        surface = holder;
        prepare();
    }

    @Override public void surfaceChanged(SurfaceHolder holder, int format, int width, int height) {}

    @Override public void surfaceDestroyed(SurfaceHolder holder) {
        surface = null;
        release();
    }

    private void prepare() {
        if (!resumed || surface == null || player != null || isFinishing() || error != null) return;
        try (AssetFileDescriptor fd = getAssets().openFd(ASSET)) {
            player = new MediaPlayer();
            player.setAudioAttributes(attributes);
            player.setDisplay(surface);
            player.setDataSource(fd.getFileDescriptor(), fd.getStartOffset(), fd.getLength());
            player.setOnErrorListener((mp, what, extra) -> {
                if (mp == player) fail("Decoder error " + what + "/" + extra);
                return true;
            });
            player.setOnPreparedListener(mp -> {
                if (mp != player) return;
                prepared = true;
                duration = mp.getDuration();
                if (session.position > 0) seek(0);
                else startIfRequested();
                screen.invalidate();
            });
            player.setOnSeekCompleteListener(mp -> {
                if (mp != player) return;
                seeking = false;
                startIfRequested();
                screen.invalidate();
            });
            player.setOnCompletionListener(mp -> {
                if (mp != player || seeking) return;
                session.complete();
                stopPlaying();
                screen.invalidate();
            });
            player.prepareAsync();
        } catch (IOException | RuntimeException failure) {
            Log.e("K770Demo", "Cannot prepare original video", failure);
            fail("Cannot play video");
        }
    }

    private void startIfRequested() {
        if (!resumed || !prepared || seeking || playing || !session.requested || isFinishing()) return;
        try {
            AudioFocusRequest request = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
                    .setAudioAttributes(attributes).setWillPauseWhenDucked(true)
                    .setOnAudioFocusChangeListener(change -> {
                        if (change < 0) pauseVideo();
                    }, main).build();
            if (audio == null || audio.requestAudioFocus(request) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
                fail("Audio unavailable");
                return;
            }
            focus = request;
            player.start();
            playing = true;
            screen.setKeepScreenOn(true);
            main.post(tick);
        } catch (RuntimeException failure) {
            fail("Cannot play video");
        }
    }

    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (!playing) return;
            rememberPosition();
            screen.invalidate();
            main.postDelayed(this, 250);
        }
    };

    private void rememberPosition() {
        if (playing && !seeking) session.position = Math.max(0, player.getCurrentPosition());
    }

    private void seek(int offset) {
        if (!prepared || seeking) return;
        rememberPosition();
        session.seek(offset, duration);
        seeking = true;
        player.seekTo(session.position, MediaPlayer.SEEK_CLOSEST);
        screen.invalidate();
    }

    private void play() {
        if (!resumed || isFinishing()) return;
        error = null;
        session.requested = true;
        prepare();
        startIfRequested();
        if (screen != null) screen.invalidate();
    }

    private void pauseVideo() {
        session.pause();
        if (playing) {
            player.pause();
            rememberPosition();
        }
        stopPlaying();
        if (screen != null) screen.invalidate();
    }

    private void stopPlaying() {
        playing = false;
        main.removeCallbacks(tick);
        if (screen != null) screen.setKeepScreenOn(false);
        if (focus != null) {
            audio.abandonAudioFocusRequest(focus);
            focus = null;
        }
    }

    private void release() {
        session.pause();
        rememberPosition();
        stopPlaying();
        prepared = seeking = false;
        if (player != null) {
            player.release();
            player = null;
        }
    }

    private void fail(String message) {
        error = message;
        // A failed media engine may no longer accept position queries.
        playing = false;
        release();
        screen.invalidate();
    }

    @Override protected void onPause() {
        resumed = false;
        release();
        super.onPause();
    }

    @Override protected void onSaveInstanceState(Bundle state) {
        rememberPosition();
        state.putInt("position", session.position);
        super.onSaveInstanceState(state);
    }

    @Override protected void onDestroy() {
        release();
        super.onDestroy();
    }

    private void toggle() {
        if (session.requested) pauseVideo();
        else play();
    }

    @Override public boolean dispatchKeyEvent(KeyEvent event) {
        int code = event.getKeyCode();
        boolean press = event.getAction() == KeyEvent.ACTION_DOWN && event.getRepeatCount() == 0;
        if (code == KeyEvent.KEYCODE_SOFT_LEFT || code == keys.getInt("left-key", KeyEvent.KEYCODE_F1)) {
            if (press) toggle();
            return true;
        }
        if (code == KeyEvent.KEYCODE_SOFT_RIGHT || code == keys.getInt("right-key", KeyEvent.KEYCODE_F2)) {
            if (press) finish();
            return true;
        }
        switch (code) {
            case KeyEvent.KEYCODE_ESCAPE:
            case KeyEvent.KEYCODE_ENDCALL:
            case KeyEvent.KEYCODE_MEDIA_STOP:
                if (press) finish();
                break;
            case KeyEvent.KEYCODE_DPAD_CENTER:
            case KeyEvent.KEYCODE_ENTER:
            case KeyEvent.KEYCODE_NUMPAD_ENTER:
            case KeyEvent.KEYCODE_5:
            case KeyEvent.KEYCODE_SPACE:
            case KeyEvent.KEYCODE_MEDIA_PLAY_PAUSE:
                if (press) toggle();
                break;
            case KeyEvent.KEYCODE_MEDIA_PLAY:
                if (press) play();
                break;
            case KeyEvent.KEYCODE_MEDIA_PAUSE:
                if (press) pauseVideo();
                break;
            case KeyEvent.KEYCODE_DPAD_LEFT:
            case KeyEvent.KEYCODE_4:
            case KeyEvent.KEYCODE_MEDIA_REWIND:
                if (press) seek(-5000);
                break;
            case KeyEvent.KEYCODE_DPAD_RIGHT:
            case KeyEvent.KEYCODE_6:
            case KeyEvent.KEYCODE_MEDIA_FAST_FORWARD:
                if (press) seek(5000);
                break;
            default:
                return super.dispatchKeyEvent(event);
        }
        return true;
    }

    /** Centre the whole LCD, then fit the 320x240 square-pixel stream into its 240x180 window. */
    private final class TourView extends ViewGroup {
        private final SurfaceView video;
        private final SonyUi ui;
        private float scale, left, top;

        TourView(NativeArtwork art, NativeChrome chrome) {
            super(DemoActivity.this);
            ui = new SonyUi(DemoActivity.this, art, chrome, this::invalidate, DemoActivity.this::finish, (id,args) -> {});
            setWillNotDraw(false);
            video = new SurfaceView(DemoActivity.this);
            video.getHolder().addCallback(DemoActivity.this);
            addView(video);
        }

        @Override protected void onMeasure(int w, int h) {
            int width = MeasureSpec.getSize(w), height = MeasureSpec.getSize(h);
            setMeasuredDimension(width, height);
            scale = Math.min(width / 240f, height / 320f);
            left = (width - 240 * scale) / 2;
            top = (height - 320 * scale) / 2;
            int unit = (int) (60 * scale);
            video.measure(MeasureSpec.makeMeasureSpec(unit * 4, MeasureSpec.EXACTLY),
                    MeasureSpec.makeMeasureSpec(unit * 3, MeasureSpec.EXACTLY));
        }

        @Override protected void onLayout(boolean changed, int l, int t, int r, int b) {
            int w = video.getMeasuredWidth(), h = video.getMeasuredHeight();
            int x = (getWidth() - w) / 2, y = Math.round(top + 160 * scale - h / 2f);
            video.layout(x, y, x + w, y + h);
        }

        @Override protected void onDraw(Canvas c) {
            c.drawColor(Color.BLACK);
            int save = c.save();
            c.translate(left, top);
            c.scale(scale, scale);
            c.clipRect(0, 0, 240, 320);
            try {
                ui.background(c);
                ui.chrome.drawStatus(c, false, System.currentTimeMillis());
                ui.title(c, ui.label("MENU_PROMOTION_VIDEO_TXT"));
                String info = error != null ? error : !prepared ? ui.text("Loading")
                        : time(session.position) + " / " + time(duration);
                ui.centered(c, info, 279, 18, ui.artwork.color("Text"));
                ui.softkeys(c, ui.text(session.requested ? "Pause" : "Play"), ui.text("Back"));
            } catch (IOException failure) {
                Log.e("K770Demo", "Original artwork unavailable", failure);
                finish();
            } finally {
                c.restoreToCount(save);
            }
        }

        @Override public boolean onTouchEvent(MotionEvent event) {
            if (event.getActionMasked() == MotionEvent.ACTION_UP && scale > 0) {
                float x = (event.getX() - left) / scale, y = (event.getY() - top) / scale;
                if (x >= 0 && x < 240 && y >= 0 && y < 320) {
                    if (y >= 290 && x > 160) finish();
                    else if ((y >= 290 && x < 80) || (y >= 70 && y < 250)) toggle();
                }
            }
            return true;
        }
    }

    private static String time(int ms) {
        int seconds = Math.max(0, ms) / 1000;
        return String.format(Locale.ROOT, "%d:%02d", seconds / 60, seconds % 60);
    }
}
