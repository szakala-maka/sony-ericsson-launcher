package android.speech.tts;

import java.util.Collections;
import java.util.Locale;
import java.util.Set;

public enum Voice {
    LOCAL, CLOUD, DOWNLOAD;
    public Locale getLocale() { return Locale.US; }
    public String getName() { return name(); }
    public boolean isNetworkConnectionRequired() { return this == CLOUD; }
    public Set<String> getFeatures() {
        return this == DOWNLOAD ? Collections.singleton(TextToSpeech.Engine.KEY_FEATURE_NOT_INSTALLED)
                : Collections.emptySet();
    }
}
