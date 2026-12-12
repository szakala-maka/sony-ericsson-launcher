package dev.k770.nativeui.signature;
import dev.k770.nativeui.SonyUi;
import java.util.*;
final class SignatureDisplay {
    static void draw(Object... args){throw new AssertionError("No host rendering");}
    static List<String> lines(SonyUi ui,String text){return Arrays.asList(text.split("\n",-1));}
}
