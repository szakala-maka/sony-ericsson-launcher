package dev.k770.nativeui.messages;

import dev.k770.nativeui.SonyUi;
import java.util.function.Consumer;

/** Preview spy. The device suite checks real resource decoding without audio output. */
final class MessageToneDevice {
    static int sound=-1;
    MessageToneDevice(SonyUi ui,Consumer<String> result){}
    boolean playing(){return sound>=0;}
    void stop(){sound=-1;}
    void preview(int row){sound=row;}
    String status(int tone){return "Test channel";}
    void settings(int tone,boolean app){throw new AssertionError("Unexpected Android settings");}
}
