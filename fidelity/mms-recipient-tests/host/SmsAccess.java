package dev.k770.nativeui.messages;

final class SmsAccess {
    static boolean granted, unavailable;
    static int checks, requests;

    static boolean canReadContacts(Object activity) {
        checks++;
        return granted;
    }
    static void requestContacts(Object activity) {
        if (unavailable) throw new SecurityException();
        requests++;
    }
}
