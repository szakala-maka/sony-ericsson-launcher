import dev.k770.nativeui.OriginalGif;
import dev.k770.nativeui.OriginalPng;
import dev.k770.nativeui.OriginalTheme;
import java.io.*;
import java.nio.ByteBuffer;
import java.nio.file.*;
import java.security.MessageDigest;
import java.util.zip.DeflaterOutputStream;

/** Gradle host tool. Each frame can be read independently, including after a long sleep. */
public final class PrepareArtwork {
    private static void write(DataOutputStream out, int[] pixels) throws IOException {
        ByteBuffer raw = ByteBuffer.allocate(pixels.length * 4);
        raw.asIntBuffer().put(pixels);
        ByteArrayOutputStream block = new ByteArrayOutputStream();
        try (DeflaterOutputStream zip = new DeflaterOutputStream(block)) {
            zip.write(raw.array());
        }
        out.writeInt(block.size());
        block.writeTo(out);
    }

    public static void main(String[] args) throws Exception {
        byte[] source = Files.readAllBytes(Paths.get(args[0]));
        OriginalTheme theme = OriginalTheme.read(new ByteArrayInputStream(source));
        OriginalGif gif = OriginalGif.decode(theme.image("Standby_image"));
        if (gif.width != 240 || gif.height != 320 || gif.frameCount() != 51 || gif.loopCount != 0)
            throw new IOException("Unexpected factory animation");
        Path file = Paths.get(args[1], "factory.bin");
        Files.createDirectories(file.getParent());
        java.util.zip.CRC32 crc = new java.util.zip.CRC32();
        try (DataOutputStream out = new DataOutputStream(new java.util.zip.CheckedOutputStream(
                new BufferedOutputStream(Files.newOutputStream(file)), crc))) {
            out.writeInt(0x4b374101); // K7A version 1
            out.write(MessageDigest.getInstance("SHA-256").digest(source));
            for (String name : new String[]{"Background_image", "Desktop_image", "Desktop_higlight_image"}) {
                OriginalPng png = OriginalPng.decode(theme.image(name));
                boolean small = name.equals("Desktop_higlight_image");
                if (png.width != (small ? 91 : 240) || png.height != (small ? 69 : 320))
                    throw new IOException(name);
                write(out, png.copyArgb());
            }
            for (int i = 0; i < gif.frameCount(); i++) {
                if (gif.frame(i).delayMs != 0) throw new IOException("Unexpected encoded delay");
                write(out, gif.copyArgb(i));
            }
            out.writeInt((int) crc.getValue());
        }
    }
}
