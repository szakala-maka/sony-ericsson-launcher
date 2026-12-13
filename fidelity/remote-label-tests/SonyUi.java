package dev.k770.nativeui;

import java.io.IOException;

/** Host-only surface used to switch packs and simulate missing resources. */
public final class SonyUi {
    public final Artwork artwork = new Artwork();

    public static final class Artwork {
        public Language language;
    }

    public interface Language {
        String slot(int id) throws IOException;
    }
}
