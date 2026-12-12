package dev.k770.nativeui.messages;
import dev.k770.nativeui.SonyUi.FakeActivity;
final class SmsAccess {
    static boolean sendAllowed,defaultHeld;
    static final int ROLE_REQUEST=7710,PERMISSION_REQUEST=7711;
    static boolean canRead(FakeActivity activity){return false;}
    static boolean canSend(FakeActivity activity){return sendAllowed;}
    static boolean isDefault(FakeActivity activity){return defaultHeld;}
    static void requestRole(FakeActivity activity){}
    static void requestPermissions(FakeActivity activity){}
}
