package dev.k770.nativeui.answer;

import android.Manifest;
import android.app.KeyguardManager;
import android.app.NotificationManager;
import android.content.Context;
import android.content.pm.PackageManager;
import android.media.AudioAttributes;
import android.media.AudioManager;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.speech.tts.TextToSpeech;
import android.speech.tts.UtteranceProgressListener;
import android.speech.tts.Voice;
import android.telecom.Call;
import android.telecom.TelecomManager;
import java.lang.ref.WeakReference;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

/** Owned by one InCallService on its main thread. Never resolves or persists caller identity. */
public final class CallerAnnouncer implements AutoCloseable {
    private static final Pattern NAME = Pattern.compile("[\\p{L}\\p{M} .,'\u2019-]+");
    private final Context context;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ArrayList<WeakReference<Object>> spoken = new ArrayList<>();
    private Speech active;
    private boolean closed;

    public CallerAnnouncer(Context context) {
        this.context = context.getApplicationContext();
    }

    /**
     * Supply the ringing Call and its matched, presentation-allowed Contacts name only.
     * Use an empty name for pending or restricted lookup, and a null token when ringing ends.
     */
    public void update(Object token, String allowedContactName) {
        if (closed) return;
        String name = allowedContactName == null ? "" : allowedContactName.trim();
        if (token == null || !validName(name) || !allowed(token)) {
            stop();
            return;
        }
        if (active != null && active.token == token && active.name.equals(name)) return;
        stop();
        // A second ringing call may temporarily become primary. Never replay the first one.
        for (Iterator<WeakReference<Object>> it = spoken.iterator(); it.hasNext();) {
            Object prior = it.next().get();
            if (prior == null) it.remove();
            else if (prior == token) return;
        }
        active = new Speech(token, name);
        active.start();
    }

    private static boolean validName(String name) {
        // Reject the whole value, including mixed contact labels with embedded phone digits.
        if (name.length() > 80 || !NAME.matcher(name).matches()) return false;
        switch (name.toLowerCase(Locale.ROOT)) {
            case "unknown": case "withheld": case "restricted": case "anonymous":
            case "private": case "private number": case "no caller id": return false;
            default: return name.codePoints().anyMatch(Character::isLetter);
        }
    }

    private boolean allowed(Object token) {
        try {
            if (!SonyAnswerApp.playName(context)
                    || context.checkSelfPermission(Manifest.permission.READ_CONTACTS)
                    != PackageManager.PERMISSION_GRANTED) return false;
            if (token instanceof Call) {
                Call call = (Call) token;
                Call.Details details = call.getDetails();
                if (call.getState() != Call.STATE_RINGING || details == null
                        || (android.os.Build.VERSION.SDK_INT >= 29 && details.getExtras() != null
                            && details.getExtras().getBoolean(Call.EXTRA_SILENT_RINGING_REQUESTED))
                        || details.getHandlePresentation() != TelecomManager.PRESENTATION_ALLOWED
                        || details.getCallerDisplayNamePresentation() == TelecomManager.PRESENTATION_RESTRICTED)
                    return false;
            }
            TelecomManager telecom = context.getSystemService(TelecomManager.class);
            KeyguardManager lock = context.getSystemService(KeyguardManager.class);
            NotificationManager notifications = context.getSystemService(NotificationManager.class);
            AudioManager audio = context.getSystemService(AudioManager.class);
            return telecom != null && context.getPackageName().equals(telecom.getDefaultDialerPackage())
                    && lock != null && !lock.isKeyguardLocked() && !lock.isDeviceLocked()
                    && notifications != null && notifications.getCurrentInterruptionFilter()
                    == NotificationManager.INTERRUPTION_FILTER_ALL
                    && audio != null && audio.getRingerMode() == AudioManager.RINGER_MODE_NORMAL
                    && !audio.isStreamMute(AudioManager.STREAM_RING)
                    && audio.getStreamVolume(AudioManager.STREAM_RING) > 0;
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    private static boolean installedOffline(Voice voice) {
        return voice != null && !voice.isNetworkConnectionRequired() && voice.getFeatures() != null
                && !voice.getFeatures().contains(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED);
    }

    private static boolean configure(TextToSpeech tts) {
        Voice voice = tts.getVoice();
        if (!installedOffline(voice)) {
            Locale locale = voice == null ? Locale.getDefault() : voice.getLocale();
            Set<Voice> voices = tts.getVoices();
            if (voices == null) return false;
            voice = null;
            for (Voice candidate : voices) {
                if (!installedOffline(candidate)
                        || !locale.getLanguage().equals(candidate.getLocale().getLanguage())) continue;
                voice = candidate;
                if (locale.equals(candidate.getLocale())) break;
            }
        }
        if (voice == null || tts.setVoice(voice) != TextToSpeech.SUCCESS) return false;
        Voice selected = tts.getVoice();
        return installedOffline(selected) && voice.getName().equals(selected.getName())
                && tts.setAudioAttributes(new AudioAttributes.Builder()
                    .setUsage(AudioAttributes.USAGE_NOTIFICATION_RINGTONE)
                    .setContentType(AudioAttributes.CONTENT_TYPE_SPEECH).build()) == TextToSpeech.SUCCESS;
    }

    private final class Speech extends UtteranceProgressListener implements Runnable {
        Object token;
        String name;
        TextToSpeech tts;
        boolean submitted;
        int checks;

        Speech(Object token, String name) { this.token = token; this.name = name; }

        void start() {
            try {
                tts = new TextToSpeech(context, status -> main.post(() -> ready(status)));
                main.postDelayed(this, 200);
            } catch (RuntimeException unavailable) {
                stop();
            }
        }

        void ready(int status) {
            if (active != this || submitted) return;
            try {
                if (status != TextToSpeech.SUCCESS || !allowed(token) || !configure(tts)
                        || tts.setOnUtteranceProgressListener(this) != TextToSpeech.SUCCESS
                        || !allowed(token)) {
                    stop();
                    return;
                }
                Bundle params = new Bundle();
                params.putString(TextToSpeech.Engine.KEY_FEATURE_EMBEDDED_SYNTHESIS, "true");
                submitted = true;
                spoken.add(new WeakReference<>(token));
                if (tts.speak(name, TextToSpeech.QUEUE_FLUSH, params, "caller") != TextToSpeech.SUCCESS)
                    stop();
            } catch (RuntimeException unavailable) {
                stop();
            }
        }

        // Lock, volume, DND and permissions can change independently of Telecom callbacks.
        @Override public void run() {
            if (active != this) return;
            if (++checks >= 50 || !allowed(token)) stop();
            else main.postDelayed(this, 200);
        }

        @Override public void onStart(String id) {}
        @Override public void onDone(String id) { main.post(() -> { if (active == this) stop(); }); }
        @Override public void onError(String id) { onDone(id); }
    }

    private void stop() {
        Speech prior = active;
        active = null;
        if (prior == null) return;
        main.removeCallbacks(prior);
        prior.name = null;
        prior.token = null;
        if (prior.tts == null) return;
        try { prior.tts.stop(); } catch (RuntimeException ignored) {}
        try { prior.tts.shutdown(); } catch (RuntimeException ignored) {}
    }

    @Override public void close() {
        closed = true;
        stop();
        spoken.clear();
    }
}
