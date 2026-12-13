package dev.k770.nativeui;

import java.io.IOException;

/** Host double for the single lookup path used by InCallLabels. */
public final class SonyUi {
    public final SonyUi artwork = this, language = this;
    public OriginalLanguage pack;
    public boolean fail;
    public int last = -1;

    public String slot(int id) throws IOException {
        last = id;
        if (fail) throw new IOException("unavailable language bank");
        return pack == null ? null : pack.slot(id).text;
    }
}
