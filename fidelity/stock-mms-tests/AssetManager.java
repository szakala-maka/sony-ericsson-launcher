package android.content.res;

import java.io.IOException;
import java.io.InputStream;

/** Host-only signature for the asset access used by StockMms. */
public abstract class AssetManager {
    public abstract InputStream open(String path) throws IOException;
}
