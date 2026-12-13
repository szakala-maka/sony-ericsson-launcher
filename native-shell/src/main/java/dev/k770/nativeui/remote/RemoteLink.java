package dev.k770.nativeui.remote;

/** Main-thread lifecycle for one explicitly approved host. */
interface RemoteLink {
    interface Listener {
        void connected();
        void failed(String reason);
    }
    void connect(String address, Listener listener);
    boolean send(int id, byte[] report);
    void close();
}
