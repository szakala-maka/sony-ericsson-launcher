package android.content.res;

import java.io.IOException;
import java.io.InputStream;

/** Host-only stand-in for the single Android operation used by the loader. */
public abstract class AssetManager {
    public abstract InputStream open(String path) throws IOException;
}
