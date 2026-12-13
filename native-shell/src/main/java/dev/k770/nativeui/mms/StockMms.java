package dev.k770.nativeui.mms;

import android.content.res.AssetManager;
import java.io.DataInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.util.Locale;

/** The two English factory messages. Only the pinned SMIL layouts are supported. */
final class StockMms {
    private static final String ROOT = "sony/fs/tpa/system/messaging/templates/";

    private StockMms() {}

    static MmsMessage load(AssetManager assets, int index) throws IOException {
        if (index != 0 && index != 1) throw new IOException("Unknown MMS template");
        boolean morning = index == 0;
        String dir = ROOT + (morning ? "Good morning/" : "Good night/");
        MessageDigest hash;
        try {
            hash = MessageDigest.getInstance("SHA-256");
        } catch (NoSuchAlgorithmException e) {
            throw new IOException(e);
        }

        // Fixed lengths pin each file boundary in the combined SHA-256.
        read(assets, dir + "mms.smil", morning ? 792 : 790, hash);
        byte[] title = read(assets, dir + "title.txt", morning ? 26 : 22, hash);
        byte[] firstImage = read(assets, dir + "Slide1.jpg", morning ? 23323 : 25505, hash);
        byte[] firstText = read(assets, dir + "Slide1.txt", morning ? 26 : 22, hash);
        byte[] audio = read(assets, dir + "Slide1.amr", 12806, hash);
        byte[] secondImage = read(assets, dir + "Slide2.jpg", morning ? 29597 : 7833, hash);
        byte[] secondText = read(assets, dir + "Slide2.txt", morning ? 44 : 28, hash);
        String expected = morning
                ? "4f7bd8c8065dbd677288be9e5a8cb95a1e85faaa86eaa4558fd8c33eb253c91e"
                : "b2e60838d8dd678b74e1cb307ce92a61f47bb7062f006a74636f0ac9007e20a2";
        StringBuilder actual = new StringBuilder(64);
        for (byte b : hash.digest()) actual.append(String.format(Locale.ROOT, "%02x", b & 255));
        if (!expected.equals(actual.toString())) throw new IOException("Changed MMS template " + dir);

        // Both originals put the caption below the image and play audio only on slide 1.
        int background = morning ? 0xffa7b601 : 0xff000000;
        int foreground = morning ? 0xffffffff : 0xfff18d52;
        MmsMessage message = new MmsMessage();
        message.subject = new String(title, StandardCharsets.UTF_16);
        MmsMessage.Slide first = slide("Slide1.jpg", firstImage, firstText, background, foreground);
        first.audio = audio;
        first.audioName = "Slide1.amr";
        first.audioMime = "audio/amr";
        MmsMessage.Slide second = slide("Slide2.jpg", secondImage, secondText, background, foreground);
        second.extraMillis = morning ? 500 : 0;
        message.slides.add(first);
        message.slides.add(second);
        return message;
    }

    private static MmsMessage.Slide slide(String name, byte[] image, byte[] text, int bg, int fg) {
        MmsMessage.Slide slide = new MmsMessage.Slide();
        slide.name = name;
        slide.mime = "image/jpeg";
        slide.media = image;
        slide.text = new String(text, StandardCharsets.UTF_16);
        slide.textTop = false;
        slide.seconds = 4;
        slide.background = bg;
        slide.foreground = fg;
        return slide;
    }

    private static byte[] read(AssetManager assets, String path, int length, MessageDigest hash)
            throws IOException {
        byte[] data = new byte[length];
        try (DataInputStream input = new DataInputStream(assets.open(path))) {
            input.readFully(data);
            if (input.read() != -1) throw new IOException("Oversized MMS asset " + path);
        }
        hash.update(data);
        return data;
    }
}
