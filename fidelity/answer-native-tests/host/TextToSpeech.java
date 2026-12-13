package android.speech.tts;

import android.content.Context;
import android.media.AudioAttributes;
import android.os.Bundle;
import java.util.EnumSet;
import java.util.Set;

/** Silent. Tests explicitly deliver completion, including after cancellation. */
public final class TextToSpeech {
    public static final int SUCCESS = 0, QUEUE_FLUSH = 0;
    public static final class Engine {
        public static final String KEY_FEATURE_NOT_INSTALLED = "notInstalled";
        public static final String KEY_FEATURE_EMBEDDED_SYNTHESIS = "embeddedTts";
    }
    public interface OnInitListener { void onInit(int status); }
    public static TextToSpeech latest;
    public static int instances, requests;
    public final OnInitListener init;
    public UtteranceProgressListener listener;
    public Voice voice = Voice.LOCAL;
    public Set<Voice> voices = EnumSet.allOf(Voice.class);
    public boolean refuseSelection, stopped, released;
    public String request;
    public TextToSpeech(Context context, OnInitListener init) {
        latest = this;
        this.init = init;
        instances++;
    }
    public Voice getVoice() { return voice; }
    public Set<Voice> getVoices() { return voices; }
    public int setVoice(Voice choice) {
        assert choice == Voice.LOCAL;
        if (!refuseSelection) voice = choice;
        return SUCCESS;
    }
    public int setAudioAttributes(AudioAttributes attrs) { return SUCCESS; }
    public int setOnUtteranceProgressListener(UtteranceProgressListener listener) {
        this.listener = listener;
        return SUCCESS;
    }
    public int speak(CharSequence text, int mode, Bundle params, String id) {
        assert voice == Voice.LOCAL && !released && mode == QUEUE_FLUSH && request == null;
        assert "true".equals(params.getString(Engine.KEY_FEATURE_EMBEDDED_SYNTHESIS));
        assert "caller".equals(id);
        request = text.toString();
        requests++;
        return SUCCESS;
    }
    public int stop() { stopped = true; return SUCCESS; }
    public void shutdown() { released = true; }
}
