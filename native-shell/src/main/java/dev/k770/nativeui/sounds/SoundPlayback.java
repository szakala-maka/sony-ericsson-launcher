package dev.k770.nativeui.sounds;

import android.app.NotificationManager;
import android.content.Context;
import android.content.res.AssetFileDescriptor;
import android.media.AudioAttributes;
import android.media.AudioFocusRequest;
import android.media.AudioManager;
import android.media.MediaPlayer;
import android.media.SoundPool;
import android.os.Handler;
import android.os.Looper;
import java.io.IOException;
import java.util.function.Consumer;

/** Main-thread owner of one low-latency key sample and one asynchronous preview. */
public final class SoundPlayback {
    private final Context context;
    private final AudioManager audio;
    private final NotificationManager notifications;
    private final Consumer<String> result;
    private final Runnable keyUnavailable;
    private final Handler main = new Handler(Looper.getMainLooper());
    private SoundPool keys;
    private int sample, stream;
    private MediaPlayer preview;
    private AudioFocusRequest focus;
    private int previewStream;

    public SoundPlayback(Context context, Consumer<String> result, Runnable keyUnavailable) {
        this.context = context;
        this.result = result;
        this.keyUnavailable = keyUnavailable;
        audio = context.getSystemService(AudioManager.class);
        notifications = context.getSystemService(NotificationManager.class);
    }

    private boolean audible(int channel) {
        try {
            return audio != null && notifications != null
                    && audio.getRingerMode() == AudioManager.RINGER_MODE_NORMAL
                    && notifications.getCurrentInterruptionFilter() == NotificationManager.INTERRUPTION_FILTER_ALL
                    && !audio.isStreamMute(channel) && audio.getStreamVolume(channel) > 0;
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    private static AudioAttributes attributes(int usage) {
        return new AudioAttributes.Builder().setUsage(usage)
                .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build();
    }

    void setKey(String file) {
        if (keys != null) keys.release();
        keys = null;
        sample = stream = 0;
        if (file.isEmpty() || !SoundCatalog.KEYS.favorites.contains(file)) return;
        try (AssetFileDescriptor fd = context.getAssets().openFd(SoundCatalog.DIRECTORY + file)) {
            keys = new SoundPool.Builder().setMaxStreams(1)
                    .setAudioAttributes(attributes(AudioAttributes.USAGE_ASSISTANCE_SONIFICATION)).build();
            keys.setOnLoadCompleteListener((pool, id, status) -> {
                if (pool != keys) return;
                if (status == 0) sample = id;
                else keyFailure();
            });
            if (keys.load(fd, 1) == 0) keyFailure();
        } catch (IOException | RuntimeException unavailable) {
            keyFailure();
        }
    }

    private void keyFailure() {
        setKey("");
        keyUnavailable.run();
    }

    boolean keyReady() { return sample != 0 && !playing(); }

    void click() {
        if (keyReady() && audible(AudioManager.STREAM_SYSTEM)) {
            stream = keys.play(sample, .45f, .45f, 1, 0, 1f);
        }
    }

    public boolean playing() { return preview != null; }

    private final Runnable monitor = new Runnable() {
        @Override public void run() {
            if (!playing()) return;
            if (audible(previewStream)) main.postDelayed(this, 250);
            else finish(preview, "Sound muted.");
        }
    };

    /** User-requested alarm preview uses the same focus and silent-mode checks as a ringtone. */
    public void previewAlarm(String resource) {
        if (resource != null && resource.startsWith("android.resource://" + context.getPackageName() + "/raw/alarm_"))
            play(SoundCatalog.RING, null, android.net.Uri.parse(resource));
    }

    public void previewMessage(android.net.Uri resource) {
        if (resource != null && "android.resource".equals(resource.getScheme())
                && context.getPackageName().equals(resource.getAuthority()))
            play(SoundCatalog.ALERT, null, resource);
    }

    void play(SoundCatalog menu, String file) {
        play(menu,file,null);
    }

    private void play(SoundCatalog menu, String file, android.net.Uri resource) {
        stop();
        boolean ring = menu == SoundCatalog.RING, key = menu == SoundCatalog.KEYS;
        previewStream = key ? AudioManager.STREAM_SYSTEM :
                ring ? AudioManager.STREAM_RING : AudioManager.STREAM_NOTIFICATION;
        if (!audible(previewStream)) {
            result.accept("Sound muted. Check volume, silent mode and Do Not Disturb.");
            return;
        }
        try (AssetFileDescriptor fd = resource == null ? context.getAssets().openFd(SoundCatalog.DIRECTORY + file)
                : context.getContentResolver().openAssetFileDescriptor(resource, "r")) {
            if (fd == null) throw new IOException("Missing audio resource");
            final MediaPlayer next = new MediaPlayer();
            preview = next;
            AudioAttributes attrs = attributes(key ? AudioAttributes.USAGE_ASSISTANCE_SONIFICATION :
                    ring ? AudioAttributes.USAGE_NOTIFICATION_RINGTONE : AudioAttributes.USAGE_NOTIFICATION);
            next.setAudioAttributes(attrs);
            next.setVolume(.45f, .45f);
            next.setDataSource(fd.getFileDescriptor(), fd.getStartOffset(), fd.getLength());
            next.setOnCompletionListener(player -> finish(player, ""));
            next.setOnErrorListener((player, what, extra) -> {
                finish(player, "This device cannot play the selected sound.");
                return true;
            });
            next.setOnPreparedListener(player -> {
                if (player != preview) return;
                try {
                    focus = new AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN_TRANSIENT)
                            .setAudioAttributes(attrs)
                            .setOnAudioFocusChangeListener(change -> {
                                if (change < 0) finish(player, "");
                            }, main).build();
                    if (!audible(previewStream) ||
                            audio.requestAudioFocus(focus) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) {
                        finish(player, "Audio muted or in use.");
                        return;
                    }
                    player.start();
                    main.postDelayed(monitor, 250);
                } catch (RuntimeException unavailable) {
                    finish(player, "Could not start playback.");
                }
            });
            next.prepareAsync();
        } catch (IOException | RuntimeException unavailable) {
            finish(preview, "Could not open this sound.");
        }
    }

    private void finish(MediaPlayer player, String message) {
        if (player != preview) return;
        stop();
        result.accept(message);
    }

    public void stop() {
        main.removeCallbacks(monitor);
        if (stream != 0 && keys != null) keys.stop(stream);
        stream = 0;
        MediaPlayer previous = preview;
        preview = null;
        if (previous != null) previous.release();
        if (focus != null) {
            try { audio.abandonAudioFocusRequest(focus); }
            catch (RuntimeException ignored) { /* Audio service no longer available. */ }
            focus = null;
        }
    }

    void destroy() {
        stop();
        setKey("");
    }
}
