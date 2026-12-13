package dev.k770.nativeui.mms;

import android.content.res.AssetManager;
import java.io.ByteArrayInputStream;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Element;
import org.w3c.dom.NodeList;

public final class StockMmsTest {
    private static final String[] PARTS = {
        "mms.smil", "title.txt", "Slide1.jpg", "Slide1.txt", "Slide1.amr", "Slide2.jpg", "Slide2.txt"
    };

    private static final class Assets extends AssetManager {
        final Map<String, byte[]> files = new LinkedHashMap<>();
        final String prefix;
        int opens;
        ByteArrayInputStream last;

        Assets(Path folder) throws IOException {
            prefix = "sony/fs/tpa/system/messaging/templates/" + folder.getFileName() + "/";
            for (String part : PARTS) files.put(part, Files.readAllBytes(folder.resolve(part)));
        }

        @Override public InputStream open(String path) throws IOException {
            opens++;
            assert path.startsWith(prefix) : path;
            String name = path.substring(prefix.length());
            assert files.containsKey(name) : name;
            byte[] data = files.get(name);
            if (data == null) throw new FileNotFoundException(path);
            last = new ByteArrayInputStream(data);
            return last;
        }

        String text(String name) {
            byte[] bytes = files.get(name);
            assert bytes[0] == (byte) 0xfe && bytes[1] == (byte) 0xff;
            return new String(bytes, 2, bytes.length - 2, StandardCharsets.UTF_16BE);
        }
    }

    private static Element child(Element parent, String tag) {
        NodeList matches = parent.getElementsByTagName(tag);
        assert matches.getLength() == 1 : tag;
        return (Element) matches.item(0);
    }

    private static int opaque(String color) {
        return 0xff000000 | Integer.parseInt(color.substring(1), 16);
    }

    private static void verify(Assets assets, MmsMessage message) throws Exception {
        message.validateSlides();
        assert "Draft".equals(message.status) && message.recipient.isEmpty() && message.sender.isEmpty();
        assert !message.incoming && !message.pending && !message.voice && message.raw.length == 0;
        assert message.subject.equals(assets.text("title.txt"));
        assert message.payloadBytes() <= MmsMessage.MAX_BYTES;
        DocumentBuilderFactory xml = DocumentBuilderFactory.newInstance();
        xml.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        Element smil = xml.newDocumentBuilder().parse(
                new ByteArrayInputStream(assets.files.get("mms.smil"))).getDocumentElement();
        int background = opaque(child(smil, "root-layout").getAttribute("background-color"));
        NodeList paragraphs = smil.getElementsByTagName("par");
        assert paragraphs.getLength() == 2 && message.slides.size() == 2;
        for (int i = 0; i < 2; i++) {
            Element par = (Element) paragraphs.item(i);
            MmsMessage.Slide slide = message.slides.get(i);
            assert (slide.durationMs() + "ms").equals(par.getAttribute("dur"));
            assert slide.extraMillis >= 0 && slide.extraMillis < 1000;
            assert slide.background == background;
            Element caption = child(par, "text");
            Element color = child(caption, "param");
            assert "foreground-color".equals(color.getAttribute("name"));
            assert slide.foreground == opaque(color.getAttribute("value"));
            assert !slide.textTop && slide.text.equals(assets.text(caption.getAttribute("src")));
            assert slide.name.equals(child(par, "img").getAttribute("src"));
            assert "image/jpeg".equals(slide.mime);
            assert Arrays.equals(slide.media, assets.files.get(slide.name));
            if (i == 0) {
                assert slide.audioName.equals(child(par, "audio").getAttribute("src"));
                assert "audio/amr".equals(slide.audioMime);
                assert Arrays.equals(slide.audio, assets.files.get(slide.audioName));
            } else {
                assert par.getElementsByTagName("audio").getLength() == 0;
                assert slide.audio.length == 0 && slide.audioName.isEmpty() && slide.audioMime.isEmpty();
            }
        }
    }

    private static void rejected(Assets assets, int index, String reason) {
        try {
            StockMms.load(assets, index);
            throw new AssertionError("Accepted " + reason);
        } catch (IOException expected) {
            // Same failure contract as a missing Android asset.
        }
    }

    private static void test(Path folder, int index) throws Exception {
        Assets assets = new Assets(folder);
        rejected(assets, -1, "negative index");
        rejected(assets, 2, "unknown index");
        assert assets.opens == 0;
        MmsMessage first = StockMms.load(assets, index);
        assert assets.opens == PARTS.length;
        verify(assets, first);
        first.recipient = "123";
        first.slides.get(0).audio[0] ^= 1;
        first.slides.get(1).media[0] ^= 1;
        MmsMessage next = StockMms.load(assets, index);
        assert !first.id.equals(next.id);
        verify(assets, next);

        for (String name : PARTS) {
            byte[] original = assets.files.put(name, null);
            rejected(assets, index, "missing " + name);
            assets.files.put(name, Arrays.copyOf(original, original.length - 1));
            rejected(assets, index, "truncated " + name);
            assets.files.put(name, Arrays.copyOf(original, original.length + 100));
            rejected(assets, index, "oversized " + name);
            assert assets.last.available() == 99 : "read past first excess byte in " + name;
            byte[] changed = original.clone();
            changed[changed.length - 1] ^= 1;
            assets.files.put(name, changed);
            rejected(assets, index, "changed " + name);
            assets.files.put(name, original);
        }
        System.out.println("PASS " + folder.getFileName() + " (original slides, fresh draft, asset bounds and pins)");
    }

    public static void main(String[] args) throws Exception {
        Path root = Paths.get(args[0]);
        test(root.resolve("Good morning"), 0);
        test(root.resolve("Good night"), 1);
    }
}
