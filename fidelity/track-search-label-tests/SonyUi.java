package dev.k770.nativeui;

import java.io.IOException;

/** Only the language binding changes while the host exercises the resolver. */
public final class SonyUi {
    public final Artwork artwork = new Artwork();

    public static final class Artwork {
        public Language language;
    }

    public interface Language {
        String slot(int id) throws IOException;
    }
}
