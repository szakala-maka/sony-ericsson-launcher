package dev.k770.nativeui.phone;

import android.os.Build;
import android.os.SystemClock;
import android.telecom.Call.Details;
import android.telephony.PhoneNumberUtils;
import android.telephony.TelephonyManager;
import android.util.AtomicFile;
import java.io.File;
import java.util.Arrays;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;
import java.util.function.Predicate;

import static dev.k770.nativeui.phone.AcceptCallService.silence;

public final class AcceptCallServiceTest {
    private static final String LOCAL = "2025550101";
    private static final String FULL = "+12025550101";
    private static final String OTHER = "2125550101"; // Same last seven digits.
    private final AcceptCallService service = new AcceptCallService();
    private final AcceptStore store;

    private AcceptCallServiceTest(File directory) {
        service.directory = directory;
        store = new AcceptStore(service);
    }

    private AcceptStore.Snapshot mode(int mode, String... numbers) {
        assert store.save(store.read(), mode, Arrays.asList(numbers));
        return store.read();
    }

    private static void reply(Details details, boolean quiet) throws Exception {
        assert details.replied.await(4500, TimeUnit.MILLISECONDS) : "missing response";
        assert details.replies.get() == 1;
        assert details.quiet == quiet : "unexpected silence decision";
    }

    private void screen(Details details, boolean quiet) throws Exception {
        int writes = AtomicFile.starts;
        service.onScreenCall(details);
        reply(details, quiet);
        assert AtomicFile.starts == writes : "screening persisted data";
    }

    private static Details normal() { return new Details("tel:" + LOCAL); }

    private void policy() throws Exception {
        assert !silence(null, LOCAL, "US");
        assert !silence(store.read(), LOCAL, "US");
        screen(normal(), false);
        AcceptStore.Snapshot none = mode(AcceptStore.NONE);
        assert silence(none, "555-0101", null);
        for (int api : new int[]{26, 27, 28}) {
            Build.VERSION.SDK_INT = api;
            screen(normal(), false);
        }
        for (String invalid : new String[]{null, "", "911", "+112", "123456", "*67" + LOCAL,
                LOCAL + ";9", LOCAL + ",4", "SOS", "abc" + LOCAL, "++" + LOCAL})
            assert !silence(none, invalid, "US");
        for (int api : new int[]{29, 30, 31, 35}) {
            Build.VERSION.SDK_INT = api;
            AcceptStore.Snapshot list = mode(AcceptStore.LIST, "5550101", FULL);
            assert !silence(list, "555-0101", null);
            assert !silence(list, "+1 (202) 555-0101", null);
            assert !silence(list, LOCAL, "us");
            assert !silence(list, LOCAL, null);
            assert !silence(list, OTHER, "ZZ");
            assert silence(list, OTHER, "US");
            service.radio.iso = "";
            screen(new Details("tel:" + OTHER), false);
            service.radio.iso = "us";
            screen(normal(), false);
            screen(new Details("tel:" + OTHER), true);
            list = mode(AcceptStore.LIST, LOCAL);
            assert !silence(list, FULL, "US");
            assert silence(list, OTHER, null);
            PhoneNumberUtils.broken = true;
            assert !silence(list, OTHER, "US");
            PhoneNumberUtils.broken = false;
        }
        screen(new Details("tel:" + FULL), false);
        mode(AcceptStore.ALL, LOCAL);
        screen(new Details("tel:" + OTHER), false);
        mode(AcceptStore.NONE, LOCAL);
        screen(normal(), true);
        AtomicFile.failRead = true;
        assert store.read().damaged && !silence(store.read(), LOCAL, "US");
        screen(normal(), false);
        AtomicFile.failRead = false;
        System.out.println("PASS canonical, international and local matching, modes, damaged store");
    }

    private void eligibility() throws Exception {
        service.onScreenCall(null);
        for (String uri : new String[]{null, "tel:", "tel:112", "tel:+911", "tel:123456",
                "tel:*1234567", "tel:5550101#9", "tel:5550101;ext=2", "tel:5550101,1",
                "tel://5550101", "tel:5550101?x", "sip:5550101", "urn:service:sos"})
            screen(new Details(uri), false);
        for (int direction : new int[]{-1, 1}) {
            Details details = normal();
            details.direction = direction;
            screen(details, false);
        }
        for (int property : new int[]{1, 4, 64, 256, 2048 | 8}) {
            Details details = normal();
            details.properties = property;
            screen(details, false);
        }
        for (int presentation : new int[]{0, 2, 3, 4, 5}) {
            Details details = normal();
            details.presentation = presentation;
            screen(details, false);
        }
        service.roles.available = false;
        screen(normal(), false);
        service.roles.available = true;
        service.roles.held = false;
        screen(normal(), false);
        service.roles.held = true;
        service.radio = null;
        screen(normal(), false);
        service.radio = new TelephonyManager();
        service.radio.emergency = LOCAL::equals;
        screen(normal(), false);
        service.radio.emergency = "12025550101"::equals;
        screen(new Details("tel:" + FULL), false);
        service.radio.emergency = n -> { throw new SecurityException(); };
        screen(normal(), false);
        service.radio.emergency = n -> { throw new UnsupportedOperationException(); };
        screen(normal(), false);
        service.radio.emergency = n -> { service.roles.held = false; return false; };
        screen(normal(), false);
        service.roles.held = true;
        service.radio.emergency = n -> { SystemClock.offset += 4000; return false; };
        screen(normal(), false);
        service.radio.emergency = n -> false;
        Details disconnected = normal();
        disconnected.disconnected = true;
        screen(disconnected, true);
        screen(normal(), true);
        assert disconnected.replies.get() == 1;
        System.out.println("PASS direction, properties, URI, presentation, role, emergency, elapsed deadline");
    }

    // Simulate a Binder query which ignores interruption until explicitly released.
    private static final class Stall implements Predicate<String> {
        final CountDownLatch started = new CountDownLatch(1);
        final CountDownLatch release = new CountDownLatch(1);
        final CountDownLatch returned = new CountDownLatch(1);
        @Override public boolean test(String number) {
            if (!LOCAL.equals(number)) return false;
            started.countDown();
            for (;;) {
                try { release.await(); break; }
                catch (InterruptedException ignored) {}
            }
            returned.countDown();
            return false;
        }
    }

    private Stall stall(Details details) throws Exception {
        Stall stall = new Stall();
        service.radio.emergency = stall;
        service.onScreenCall(details);
        assert stall.started.await(1, TimeUnit.SECONDS);
        return stall;
    }

    private void overlap() throws Exception {
        Details slow = normal();
        long start = System.nanoTime();
        Stall first = stall(slow);
        screen(new Details("tel:" + OTHER), true);
        assert slow.replies.get() == 0;
        Details blocked = normal();
        Stall second = stall(blocked);
        screen(new Details("tel:" + OTHER), false); // Both workers busy.
        assert slow.replies.get() == 0 && blocked.replies.get() == 0;
        reply(slow, false);
        reply(blocked, false);
        assert TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - start) < 5000;
        first.release.countDown();
        second.release.countDown();
        assert first.returned.await(1, TimeUnit.SECONDS) && second.returned.await(1, TimeUnit.SECONDS);
        service.radio.emergency = n -> false;
        // A worker may still be unwinding when the fake emergency lookup returns.
        long limit = System.nanoTime() + TimeUnit.SECONDS.toNanos(2);
        Details recovered;
        do {
            recovered = normal();
            service.onScreenCall(recovered);
            assert recovered.replied.await(1, TimeUnit.SECONDS);
            assert recovered.replies.get() == 1;
            if (!recovered.quiet) Thread.sleep(10);
        } while (!recovered.quiet && System.nanoTime() < limit);
        assert recovered.quiet;
        assert slow.replies.get() == 1 && blocked.replies.get() == 1;

        Details last = normal();
        Stall teardown = stall(last);
        service.onDestroy();
        assert last.replied.getCount() == 0;
        reply(last, false);
        teardown.release.countDown();
        assert teardown.returned.await(1, TimeUnit.SECONDS);
        screen(normal(), false);
        assert last.replies.get() == 1;
        System.out.println("PASS independent replies, saturation, timeout, late completion and teardown");
    }

    public static void main(String[] args) throws Exception {
        AcceptCallServiceTest test = new AcceptCallServiceTest(new File(args[0]));
        try {
            test.policy();
            test.eligibility();
            test.overlap();
        } finally {
            test.service.onDestroy();
        }
    }
}
