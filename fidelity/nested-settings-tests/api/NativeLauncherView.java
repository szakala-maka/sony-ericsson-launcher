package dev.k770.nativeui;

import android.graphics.Paint;
import java.io.IOException;

/** Leave the Activity, generated AIDL and app services outside the API 35 compile. */
abstract class NativeLauncherView {
    NativeChrome chrome;
    NativeArtwork artwork;
    Paint pixels,text;
    abstract String title() throws IOException;
    abstract String entryName(OriginalMenu.Entry entry) throws IOException;
    abstract String original(String exact) throws IOException;
}
