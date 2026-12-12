package dev.k770.nativeui;

import android.content.res.AssetManager;
import java.io.DataInputStream;
import java.io.IOException;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;

/** Original non-English K770 language assets. English retains its own verified lookup index. */
public final class SonyLanguagePack {
    private static final String DIRECTORY = "sony/fs/tpa/preset/system/language/";

    private SonyLanguagePack() {}

    public static OriginalLanguage load(AssetManager assets, String tag) throws IOException {
        if (assets == null || tag == null) throw new IOException("Missing language assets or tag");
        switch (tag) {
            case "ar": return verified(assets, tag, 157726,
                    "f58c5ecd955392f55395eff2df9197e1c4a0e4ef9cc743b640c8e501b2a70b98");
            case "az": return verified(assets, tag, 158754,
                    "f0d0a8c020c064f69d8e749e6e5f10a5ce33c4b1d39c6963112696725dc36c2d");
            case "ru": return verified(assets, tag, 173753,
                    "d84cfc0574900055bb0d5bbf7b72a2d850c588ca85376db4ad006b0f0744eb24");
            case "tr": return verified(assets, tag, 167162,
                    "b45ad1eadd6a84bb956ea6c708528c1b41c98f954c376cd19845f74e8cab3c72");
            case "uk": return verified(assets, tag, 186553,
                    "aa29c96cf9daf7a8fcf531e58afd6978ce45a86e89668e9696fef1f859f14f5f");
            default: throw new IOException("Unsupported original language tag");
        }
    }

    private static OriginalLanguage verified(AssetManager assets, String tag, int length, String sha256)
            throws IOException {
        String path = DIRECTORY + tag + ".lng";
        byte[] bytes = new byte[length];
        try (DataInputStream input = new DataInputStream(assets.open(path))) {
            input.readFully(bytes);
            if (input.read() != -1) throw new IOException("Unexpected trailing bytes in " + path);
        }
        try {
            byte[] digest = MessageDigest.getInstance("SHA-256").digest(bytes);
            StringBuilder hex = new StringBuilder(64);
            for (byte b : digest) hex.append(String.format(Locale.ROOT, "%02x", b & 255));
            if (!sha256.equals(hex.toString())) throw new IOException("Original language changed: " + path);
        } catch (NoSuchAlgorithmException ex) {
            throw new IOException(ex);
        }
        OriginalLanguage language = OriginalLanguage.parse(bytes);
        if (language.resourceCount() != 8898) throw new IOException("Unexpected resource count in " + path);
        return language;
    }
}
