package dev.k770.nativeui.mms;

/** All calls and callbacks run on the main thread. Cancel invalidates pending callbacks. */
interface VoiceCapture {
    interface Listener {
        void started();
        void level(int amplitude);
        void ready(byte[] amr);
        void failed(String reason);
    }
    void start(int maxBytes,Listener listener);
    void stop();
    void cancel();
    void close();
}
