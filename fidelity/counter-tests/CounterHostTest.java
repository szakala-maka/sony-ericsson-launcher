package dev.k770.nativeui.counters;

import android.app.Activity;
import android.content.ContentResolver;
import android.database.Cursor;
import android.graphics.Canvas;
import android.os.Bundle;
import dev.k770.nativeui.OriginalIcon;
import dev.k770.nativeui.SonyUi;
import static dev.k770.nativeui.SonyApp.*;
import static dev.k770.nativeui.counters.SonyCountersApp.*;
import java.awt.image.BufferedImage;
import java.nio.file.*;
import java.util.Arrays;
import java.util.concurrent.TimeUnit;
import javax.imageio.ImageIO;

public final class CounterHostTest {
    private final SonyUi ui;
    private final Activity host;
    private SonyCountersApp app;

    private CounterHostTest(Path sony) throws Exception {
        ui = new SonyUi(sony);
        host = ui.activity;
    }

    private Runnable pending() throws Exception {
        Runnable result = host.main.poll(3, TimeUnit.SECONDS);
        assert result != null : "No UI completion";
        return result;
    }

    private void draw() throws Exception {
        Canvas canvas = new Canvas();
        app.draw(canvas);
        assert canvas.icons == ("Call timers".equals(ui.title) && ui.message == null ? 3 : 0);
    }

    private void await() throws Exception {
        if (!app.ready()) pending().run();
        assert app.ready();
        draw();
    }

    private void open(String id) throws Exception {
        assert app.open(id, null);
        app.resume();
        await();
    }

    private void keys(int... keys) throws Exception {
        for (int key : keys) assert app.key(key, 0, 0);
        draw();
    }

    private void fixture() throws Exception {
        CounterFixture fake = new CounterFixture();
        app = new SonyCountersApp(ui, fake);
        try {
            assert "counters".equals(app.appId());
            assert !app.open(null, null) && !app.open("UICLH_MenuItem_CallInfo_CallCost", null);
            assert !app.open("UINW_PS_DATA_COUNTERS", null);
            open(CALLS);
            assert "OK/More".equals(ui.keys);
            assert ui.lines.equals(Arrays.asList("Last call:", "0:00:00", "Total call time:", "0:00:00",
                "Outgoing calls:", "0:00:00"));
            keys(RSK);
            assert ui.options.equals(Arrays.asList("Reset total", "Reset outgoing")) && ui.selected == 0;
            keys(BACK);
            assert ui.options == null && !app.key(BACK, 0, 0);
            open(MESSAGES);
            assert "Messages counter".equals(ui.title) && "OK/Reset".equals(ui.keys);
            assert ui.lines.equals(Arrays.asList("Sent text msgs:", "0", "Sent picture msgs:", "0"));
            fake.addCall(1000, true, 3661);
            fake.addCall(3000, false, 12);
            fake.addCall(2000, true, 60);
            fake.addMessage(1000, false);
            fake.addMessage(2000, true);
            open(CALLS);
            assert "0:00:12".equals(ui.lines.get(1)) && "1:02:13".equals(ui.lines.get(3));
            keys(RSK, DOWN, SELECT);
            assert ui.message.startsWith("Reset outgoing?") && "Yes/No".equals(ui.keys);
            app.key(LSK, 0, 1);
            keys(SELECT, RSK, BACK);
            assert "1:02:01".equals(ui.lines.get(5));
            keys(RSK, DOWN, LSK, LSK);
            await();
            assert "1:02:13".equals(ui.lines.get(3)) && "0:00:00".equals(ui.lines.get(5));
            keys(RSK, SELECT, LSK);
            await();
            assert "0:00:12".equals(ui.lines.get(1)) && "0:00:00".equals(ui.lines.get(3));
            open(MESSAGES);
            keys(RSK, BACK);
            assert "1".equals(ui.lines.get(1)) && "1".equals(ui.lines.get(3));
            keys(RSK, LSK);
            await();
            assert "0".equals(ui.lines.get(1)) && "0".equals(ui.lines.get(3));
            keys(SELECT);
            assert ui.exits == 1;
            fake.granted = false;
            open(CALLS);
            keys(SELECT);
            assert fake.requests == 0 && "Allow/No".equals(ui.keys);
            keys(LSK, LSK);
            assert fake.requests == 1;
            app.permissionResult(fake.lastRequest, null, null);
            assert app.ready() && fake.requests == 1;
            fake.granted = fake.fail = true;
            open(MESSAGES);
            assert "Retry/Back".equals(ui.keys);
            fake.fail = false;
            keys(LSK);
            await();
            assert "OK/Reset".equals(ui.keys);
            assert host.prefs.isEmpty() && host.resolver.queries.isEmpty() && host.requested == null;
        } finally { app.destroy(); }
    }

    private void android() throws Exception {
        app = new SonyCountersApp(ui);
        ContentResolver resolver = host.resolver;
        try {
            open(CALLS);
            assert host.requested == null && resolver.queries.isEmpty();
            keys(LSK);
            assert "READ_CALL_LOG".equals(host.requested);
            app.permissionResult(host.code + 1, null, null);
            assert !app.ready();
            host.allowed = host.requested;
            Cursor history = new Cursor(new long[]{9000, 2, 360000}, new long[]{4000, 1, 120});
            resolver.results.add(history);
            app.permissionResult(host.code, null, null);
            await();
            assert history.closed && resolver.reader != Thread.currentThread();
            assert resolver.queries.get(0).equals("calls?limit=5001 [date, type, duration] type IN (1,2)");
            assert "100:02:00".equals(ui.lines.get(3));
            keys(RSK, LSK, RSK, BACK);
            assert host.prefs.isEmpty();
            resolver.results.add(new Cursor(new long[]{9000, 2, 360000}));
            keys(RSK, SELECT, LSK);
            await();
            assert host.prefs.size() == 1 && host.prefs.get("TOTAL") > 9000L;
            assert "0:00:00".equals(ui.lines.get(3)) && "100:00:00".equals(ui.lines.get(5));
            Bundle saved = app.save();
            assert saved.size() == 1;
            app.restore(saved);
            resolver.results.add(new Cursor());
            app.resume();
            Runnable stale = pending();
            app.pause();
            assert resolver.signal.isCanceled();
            open(MESSAGES);
            stale.run();
            draw();
            assert "Allow/No".equals(ui.keys);
            keys(LSK);
            assert "READ_SMS".equals(host.requested);
            app.pause();
            host.allowed = host.requested;
            app.permissionResult(host.code, null, null);
            assert !app.ready();
            host.prefs.put("MESSAGES", 5432L);
            Cursor sms = new Cursor(new long[6000][]);
            resolver.results.add(sms);
            app.resume();
            await();
            assert resolver.queries.get(3).equals("sms/sent [date] date > 5432");
            assert resolver.queries.get(4).equals("mms/sent [date] date > 5 AND m_type = 128");
            assert sms.closed && sms.index == 5000 && "5000".equals(ui.lines.get(1));
            assert ui.lines.contains("Partial history") && ui.lines.contains("Unavailable");
            resolver.results.add(new Cursor(new long[]{6000}));
            resolver.results.add(new Cursor(new long[]{6}));
            open(MESSAGES);
            assert "1".equals(ui.lines.get(1)) && "1".equals(ui.lines.get(3));
            open(MESSAGES);
            assert "Retry/Back".equals(ui.keys);
        } finally { app.destroy(); }
    }

    private static void icon(Path sony, Path capture) throws Exception {
        OriginalIcon clock = OriginalIcon.decode(Files.readAllBytes(sony.resolve("bank/62209.icn")));
        assert clock.width == 20 && clock.height == 20;
        if (!Files.isRegularFile(capture)) {
            System.out.println("SKIP B266 pixel comparison (capture absent)");
            return;
        }
        BufferedImage frame = ImageIO.read(capture.toFile());
        int[] pixels = clock.copyArgb();
        int count = 0;
        for (int i = 0; i < pixels.length; i++) {
            if ((pixels[i] >>> 24) != 255) continue;
            count++;
            int color = frame.getRGB(9 + i % 20, 97 + i / 20);
            for (int shift = 0; shift <= 16; shift += 8)
                assert Math.abs(((pixels[i] >> shift) & 255) - ((color >> (16 - shift)) & 255)) <= 1;
        }
        assert count == 241;
        System.out.println("PASS B266 original clock, 241 opaque pixels");
    }

    private static void boundaries() {
        CounterTotals totals = new CounterTotals(20, 10);
        assert totals.call(30, false, 1);
        assert totals.call(20, true, 2);
        assert totals.call(10, true, 4);
        assert totals.last == 1 && totals.total == 1 && totals.outgoing == 2;
        for (int i = 3; i < CounterTotals.LIMIT; i++) assert totals.call(9, false, 60);
        assert !totals.limited && !totals.call(8, false, 60) && totals.limited;
        assert totals.total == 1 && totals.last == 1;
        CounterTotals sent = new CounterTotals(0, 0);
        for (int i = 0; i < CounterTotals.LIMIT; i++) assert sent.message(false);
        assert !sent.limited && !sent.message(false) && sent.limited && sent.message(true);
        assert sent.sms == CounterTotals.LIMIT && sent.mms == 1;
    }

    public static void main(String[] args) throws Exception {
        Path sony = Paths.get(args[0]);
        boundaries();
        icon(sony, Paths.get(args[1]));
        CounterHostTest test = new CounterHostTest(sony);
        test.fixture();
        test.android();
        System.out.println("PASS counters routes, artwork, keys, permissions, projections, limits, lifecycle, local resets");
    }
}
