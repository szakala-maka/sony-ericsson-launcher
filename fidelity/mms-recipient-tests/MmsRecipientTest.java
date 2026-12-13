package dev.k770.nativeui.messages;

import android.os.Handler;
import dev.k770.nativeui.SonyUi;
import java.util.Arrays;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicInteger;
import static dev.k770.nativeui.SonyApp.*;

public final class MmsRecipientTest implements MmsRecipientPicker.Host {
    private final SonyUi ui = new SonyUi();
    private MmsRecipientPicker picker;
    private String chosen;
    private int selections, cancels;

    @Override public void selected(String number) { chosen = number; selections++; }
    @Override public void cancel() { cancels++; }

    private static void check(boolean ok, String detail) {
        if (!ok) throw new AssertionError(detail);
    }

    private static void awaitReader() throws Exception {
        MessageRepository.IO.submit(() -> {}).get(5, TimeUnit.SECONDS);
    }

    private void settle() throws Exception {
        awaitReader();
        Handler.drain();
        picker.draw(null);
    }

    private void press(int key) throws Exception {
        check(picker.key(key, 0, 0), "unhandled key " + key);
        picker.draw(null);
    }

    private void type(String text) throws Exception {
        for (int i = 0; i < text.length(); i++) picker.key(0, text.charAt(i), 0);
        picker.draw(null);
    }

    private void synthetic() throws Exception {
        Thread main = Thread.currentThread();
        picker = new MmsRecipientPicker(ui, this, rows -> {
            check(Thread.currentThread() != main, "source ran on UI");
            rows.add(2, 21, "Bob", "2025550102");
            rows.add(1, 12, "Ada", "2025550101");
            rows.add(1, 11, "Ada", "+1 (202) 555-0100");
            rows.add(1, 11, "Ada", "123");
            rows.add(1, 13, "Ada", "123456789012345678901");
            rows.add(3, 31, "Invalid", "+");
            rows.add(4, 41, "Invalid", "123;456");
            rows.add(5, 51, "Invalid", "+123456789012345678901");
        });
        picker.open();
        settle();
        check(ui.rows.equals(Arrays.asList("Ada", "Bob")), "sorting or filtering");
        press(UP);
        check(ui.index == 1, "wrap up");
        press(DOWN);
        check(ui.index == 0, "wrap down");
        type("232");
        check(ui.rows.equals(Arrays.asList("Ada")), "T9 search");
        press(SELECT);
        check(ui.rows.equals(Arrays.asList("+12025550100", "2025550101")), "normalized numbers");
        press(DOWN);
        picker.key(LSK, 0, 1);
        check(selections == 0, "held key selected a number");
        press(RSK);
        check(ui.title.equals("232") && ui.rows.size() == 1 && cancels == 0, "number Back");
        press(LSK);
        press(UP);
        press(SELECT);
        check(selections == 1 && "2025550101".equals(chosen), "second number");
        check(!picker.key(SELECT, 0, 0), "closed key");
        picker.open();
        settle();
        check(ui.rows.size() == 2 && ui.index == 0, "fresh open");
        type("01029");
        check(ui.body.equals("No match"), "empty search");
        press(CLEAR);
        check(ui.rows.equals(Arrays.asList("Bob")), "number search and clear");
        press(SELECT);
        check(selections == 2 && "2025550102".equals(chosen), "single number");
        picker.open();
        settle();
        press(SELECT);
        press(DOWN);
        picker.pause();
        check(!picker.key(SELECT, 0, 0), "paused key");
        picker.resume();
        settle();
        check(ui.rows.equals(Arrays.asList("Ada", "Bob")) && ui.index == 0, "stale number after resume");
        press(BACK);
        check(cancels == 1 && selections == 2, "cancel");
        check(SmsAccess.checks == 0 && SmsAccess.requests == 0 && MessageRepository.reads == 0,
                "synthetic path accessed phone contacts");
        picker.destroy();
    }

    private void permissions() throws Exception {
        picker = new MmsRecipientPicker(ui, this);
        picker.open();
        settle();
        check(ui.left.equals("Allow") && SmsAccess.requests == 0 && MessageRepository.reads == 0,
                "permission requested on open");
        picker.key(SELECT, 0, 1);
        press(DOWN);
        check(SmsAccess.requests == 0, "non-activation requested permission");
        SmsAccess.unavailable = true;
        press(SELECT);
        check(ui.left.equals("Retry"), "permission failure");
        SmsAccess.unavailable = false;
        press(SELECT);
        check(ui.left.equals("Allow") && SmsAccess.requests == 0, "retry bypassed Allow");
        press(LSK);
        press(SELECT);
        check(SmsAccess.requests == 1, "duplicate permission prompt");
        picker.pause();
        picker.resume();
        settle();
        check(ui.left.equals("Allow") && MessageRepository.reads == 0, "denial read contacts");
        press(SELECT);
        picker.pause();
        SmsAccess.granted = true;
        picker.resume();
        picker.key(SELECT, 0, 0);
        awaitReader();
        Handler.drain();
        picker.key(SELECT, 0, 0);
        picker.draw(null);
        check(selections == 2 && ui.rows.equals(Arrays.asList("Test")), "grant activated recipient");
        SmsAccess.granted = false;
        press(SELECT);
        check(ui.left.equals("Allow") && selections == 2 && SmsAccess.requests == 2, "revocation");
        SmsAccess.granted = true;
        picker.resume();
        settle();
        press(SELECT);
        check(selections == 3 && "+12025550100".equals(chosen), "provider normalization");
        picker.destroy();
    }

    private void staleResults() throws Exception {
        CountDownLatch blocked = new CountDownLatch(1);
        MessageRepository.IO.execute(() -> {
            try { blocked.await(5, TimeUnit.SECONDS); }
            catch (InterruptedException stopped) { Thread.currentThread().interrupt(); }
        });
        AtomicInteger skipped = new AtomicInteger();
        picker = new MmsRecipientPicker(ui, this, rows -> skipped.incrementAndGet());
        picker.open();
        picker.pause();
        blocked.countDown();
        settle();
        check(skipped.get() == 0, "cancelled queued read still ran");
        picker.destroy();

        CountDownLatch started = new CountDownLatch(1);
        CountDownLatch interrupted = new CountDownLatch(1);
        AtomicInteger reads = new AtomicInteger();
        picker = new MmsRecipientPicker(ui, this, rows -> {
            int read = reads.incrementAndGet();
            if (read == 1) {
                started.countDown();
                try { new CountDownLatch(1).await(5, TimeUnit.SECONDS); }
                catch (InterruptedException stopped) { interrupted.countDown(); }
            }
            rows.add(read, read, "Read " + read, "202555010" + read);
        });
        picker.open();
        check(started.await(5, TimeUnit.SECONDS), "worker did not start");
        picker.pause();
        check(interrupted.await(5, TimeUnit.SECONDS), "running worker not cancelled");
        picker.resume();
        awaitReader(); // Leave the completed read queued while closing and reopening.
        picker.close();
        picker.open();
        settle();
        check(ui.rows.equals(Arrays.asList("Read 3")), "stale worker replaced current result");
        picker.open();
        awaitReader();
        picker.destroy();
        Handler.drain();
        picker.resume();
        picker.open();
        check(!picker.key(SELECT, 0, 0) && selections == 3 && cancels == 1, "post-destroy callback");
    }

    private void retry() throws Exception {
        AtomicInteger attempts = new AtomicInteger();
        picker = new MmsRecipientPicker(ui, this, rows -> {
            int n = attempts.incrementAndGet();
            if (n == 1) throw new IllegalStateException("private provider details");
            if (n == 3) rows.add(1, 1, null, "+12345678901234567890");
        });
        picker.open();
        settle();
        check(ui.left.equals("Retry") && !ui.body.contains("private"), "unsafe error");
        press(LSK);
        settle();
        check(ui.body.equals("No contacts"), "empty source");
        press(SELECT);
        settle();
        check(ui.rows.equals(Arrays.asList("+12345678901234567890")), "unnamed contact at limit");
        press(END);
        check(cancels == 2 && selections == 3, "end key");
        picker.destroy();
    }

    public static void main(String[] args) throws Exception {
        try {
            MmsRecipientTest test = new MmsRecipientTest();
            test.synthetic();
            test.permissions();
            test.staleResults();
            test.retry();
            System.out.println("PASS MMS recipient search, numbers, permission, cancellation, retry");
        } finally {
            MessageRepository.IO.shutdownNow();
        }
    }
}
