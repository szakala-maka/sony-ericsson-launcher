package dev.k770.nativeui.demo;

import java.util.UUID;

/** Main-thread playback intent. A task-history Intent can outlive its original process. */
final class DemoSession {
    static final String EXTRA_PLAY = "dev.k770.nativeui.demo.PLAY";
    private static String pendingPlay;
    boolean requested;
    int position;

    static String issuePlay() {
        pendingPlay = UUID.randomUUID().toString();
        return pendingPlay;
    }

    DemoSession(String ticket, boolean restored, int bookmark) {
        if (ticket != null && ticket.equals(pendingPlay)) {
            pendingPlay = null;
            requested = !restored;
        }
        position = Math.max(0, bookmark);
    }

    void seek(int offset, int duration) {
        position = (int) Math.max(0, Math.min((long) position + offset, duration - 1L));
    }

    void pause() { requested = false; }

    void complete() {
        pause();
        position = 0;
    }
}
