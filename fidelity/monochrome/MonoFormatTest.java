package dev.k770.nativeui;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.util.Arrays;

/** Host-only Java 8 checks against independently executed original MAIN code. */
public final class MonoFormatTest {
    private static int checks;
    private static void need(boolean ok, String message) {
        checks++;
        if (!ok) throw new AssertionError(message);
    }
    private static String hash(byte[] bytes) throws Exception {
        byte[] digest = MessageDigest.getInstance("SHA-256").digest(bytes);
        StringBuilder text = new StringBuilder();
        for (byte b : digest) text.append(String.format("%02x", b & 255));
        return text.toString();
    }
    private static void reject(byte[] bytes) throws Exception {
        try { OriginalMono.decode(bytes); }
        catch (IOException expected) { checks++; return; }
        throw new AssertionError("Malformed monochrome record accepted");
    }
    private static void badCoordinate(OriginalMono mono, int x, int y) {
        try { mono.coverageAt(x, y); }
        catch (IndexOutOfBoundsException expected) { checks++; return; }
        throw new AssertionError("Invalid monochrome coordinate accepted");
    }
    public static void main(String[] args) throws Exception {
        int records = 0, pixels = 0;
        for (String line : Files.readAllLines(Paths.get(args[0]), StandardCharsets.UTF_8)) {
            String[] fields = line.split("\t");
            byte[] raw = Files.readAllBytes(Paths.get(fields[1]));
            need(hash(raw).equals(fields[2]), "Original record hash mismatch: " + fields[0]);
            OriginalMono mono = OriginalMono.decode(raw);
            int[] actual = {mono.width, mono.height, mono.metric06, mono.metric08, mono.metric0A, mono.metric0C};
            for (int n = 0; n < actual.length; n++) {
                need(actual[n] == Integer.parseInt(fields[3+n]), "Original CPU header mismatch: " + fields[0]);
            }
            byte[] coverage = mono.copyCoverage();
            need(hash(coverage).equals(fields[9]), "Original CPU coverage mismatch: " + fields[0]);
            need(Arrays.equals(mono.copyOriginalRecord(), raw), "Raw record not preserved");
            need(Arrays.equals(mono.copyHeader(), Arrays.copyOf(raw, 7)), "Header not preserved");
            need(Arrays.equals(mono.copyPackedBits(), Arrays.copyOfRange(raw, 7, raw.length)), "Packed payload not preserved");
            for (int y = 0; y < mono.height; y++) {
                for (int x = 0; x < mono.width; x++) {
                    need(mono.coverageAt(x,y) == (coverage[y*mono.width+x] & 255), "Coordinate coverage mismatch");
                }
            }
            pixels += coverage.length;
            byte[] saved = raw.clone();
            Arrays.fill(raw, (byte) 0);
            Arrays.fill(coverage, (byte) 0);
            byte[] exported = mono.copyOriginalRecord(); Arrays.fill(exported, (byte) 0);
            exported = mono.copyHeader(); Arrays.fill(exported, (byte) 0);
            exported = mono.copyPackedBits(); Arrays.fill(exported, (byte) 0);
            need(Arrays.equals(saved, mono.copyOriginalRecord()), "Mutable raw/header/payload alias");
            need(hash(mono.copyCoverage()).equals(fields[9]), "Mutable coverage alias");
            badCoordinate(mono, -1, 0); badCoordinate(mono, 0, -1);
            badCoordinate(mono, mono.width, 0); badCoordinate(mono, 0, mono.height);
            badCoordinate(mono, Integer.MAX_VALUE, Integer.MAX_VALUE);
            // Every truncated prefix and a trailing byte of every original/control.
            for (int end = 0; end < saved.length; end++) reject(Arrays.copyOf(saved, end));
            reject(Arrays.copyOf(saved, saved.length+1));
            records++;
        }
        reject(null);
        for (int marker = 1; marker <= 255; marker++) {
            reject(new byte[]{(byte) marker, 1, 1, 0, 0, 0, 0, 1});
        }
        reject(new byte[]{0, 0, 1, 0, 0, 0, 0});
        reject(new byte[]{0, 1, 0, 0, 0, 0, 0});
        reject(new byte[]{0, 0, 0, 0, 0, 0, 0});
        reject(new byte[8137]);
        byte[] maximum = new byte[8136]; maximum[1]=(byte)255; maximum[2]=(byte)255;
        maximum[7]=1; maximum[maximum.length-1]=(byte)0xfe;
        OriginalMono largest = OriginalMono.decode(maximum);
        need(largest.width==255 && largest.height==255 && largest.copyCoverage().length==65025, "Maximum dimensions");
        need(largest.coverageAt(0,0)==255 && largest.coverageAt(254,254)==0, "Maximum corner bits");
        need(largest.copyOriginalRecord()[8135]==(byte)0xfe, "Unused final high bits must remain exact");
        // A 1x1 record uses only bit0: padding must never become extra pixels.
        OriginalMono padding = OriginalMono.decode(new byte[]{0,1,1,0,0,0,0,(byte)0xfe});
        need(padding.copyCoverage().length==1 && padding.coverageAt(0,0)==0, "Padding became coverage");
        System.out.println("PASS " + checks + " checks; " + records + " CPU-reference records/controls; " + pixels + " reference pixels");
    }
}
