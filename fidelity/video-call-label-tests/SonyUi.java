package dev.k770.nativeui;

import java.io.IOException;

/** Host-only surface to select a language pack and simulate unavailable resources. */
public final class SonyUi {
    public final Artwork artwork = new Artwork();

    public static final class Artwork {
        public Language language;
    }

    public interface Language {
        String slot(int id) throws IOException;
    }
}
