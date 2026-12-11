package dev.k770.nativeui.settings;

import android.os.Bundle;
import java.io.ByteArrayOutputStream;
import java.io.InputStream;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;

/** Shizuku loads this Binder in its shell/root process; it is not an exported Android service.
 * Every executable, operation, namespace and setting is fixed or validated here, including reads.
 */
public final class SettingsUserService extends ISettingsService.Stub {
    public SettingsUserService() {}
    private static final String SETTINGS = "/system/bin/settings", CMD = "/system/bin/cmd", SVC = "/system/bin/svc";

    private static String command(String... args) throws Exception {
        Process process = new ProcessBuilder(args).redirectErrorStream(true).start();
        // A separate bounded drain avoids a full pipe blocking waitFor. Output beyond 8 KiB is discarded.
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        AtomicBoolean truncated = new AtomicBoolean(false);
        Thread drain = new Thread(() -> {
            try (InputStream input = process.getInputStream()) {
                byte[] buffer = new byte[512]; int n;
                while ((n = input.read(buffer)) != -1) synchronized (bytes) {
                    int remaining = 8192 - bytes.size();
                    if (remaining > 0) bytes.write(buffer, 0, Math.min(n, remaining));
                    if (n > remaining) truncated.set(true);
                }
            } catch (Exception ignored) { /* failure is reported through exit/timeout below */ }
        }, "sony-settings-output");
        drain.setDaemon(true); drain.start();
        if (!process.waitFor(4, TimeUnit.SECONDS)) {
            process.destroyForcibly(); throw new IllegalStateException("Android service timed out");
        }
        drain.join(500);
        if (drain.isAlive()) throw new IllegalStateException("Android service output did not close");
        if (truncated.get()) throw new IllegalStateException("Android service output exceeded the safe limit");
        String out;
        synchronized (bytes) { out = new String(bytes.toByteArray(), "UTF-8").trim(); }
        if (process.exitValue() != 0 || out.contains("SecurityException") || out.contains("Permission denial") || out.contains("Unknown command"))
            throw new SecurityException(out.isEmpty() ? "Android rejected the operation" : out);
        return out;
    }
    private static Bundle error(Exception e) {
        Bundle b = new Bundle(); b.putBoolean("ok", false);
        b.putString("error", e.getMessage() == null ? e.getClass().getSimpleName() : e.getMessage()); return b;
    }
    private static Bundle success(String observed) {
        Bundle b = new Bundle(); b.putBoolean("ok", true); b.putString("observed", observed); return b;
    }
    @Override public Bundle readValues() {
        Bundle b = new Bundle();
        // Each read is individually bounded; one inaccessible provider does not erase the other values.
        for (String key : SettingsPolicy.KEYS) {
            try { b.putString(key, command(SETTINGS, "--user", "current", "get", SettingsPolicy.namespace(key), key)); }
            catch (Exception e) { b.putString(key, "Unavailable"); }
        }
        return b;
    }
    @Override public Bundle writeSetting(String name, String value) {
        try {
            String ns = SettingsPolicy.namespace(name);
            String checked = Integer.toString(SettingsPolicy.value(name, value));
            command(SETTINGS, "--user", "current", "put", ns, name, checked);
            String observed = command(SETTINGS, "--user", "current", "get", ns, name);
            if (!checked.equals(observed)) throw new IllegalStateException("Android did not retain the value (read back " + observed + ")");
            return success(observed);
        } catch (Exception e) { return error(e); }
    }
    @Override public Bundle setRadio(String radio, boolean enabled) {
        try {
            SettingsPolicy.radio(radio);
            if ("airplane".equals(radio)) command(CMD, "connectivity", "airplane-mode", enabled ? "enable" : "disable");
            else command(SVC, radio, enabled ? "enable" : "disable");
            // These are Android's observed provider values. Actual modem/adapter transition may lag.
            String key = "wifi".equals(radio) ? "wifi_on" : "bluetooth".equals(radio) ? "bluetooth_on" :
                "airplane".equals(radio) ? "airplane_mode_on" : "mobile_data";
            return success(command(SETTINGS, "get", "global", key));
        } catch (Exception e) { return error(e); }
    }
    @Override public Bundle setClock(long epochMillis) {
        try {
            SettingsPolicy.clock(epochMillis);
            if (!"0".equals(command(SETTINGS, "get", "global", "auto_time")))
                throw new IllegalStateException("Turn automatic time off first");
            command(CMD, "alarm", "set-time", Long.toString(epochMillis));
            long observed = System.currentTimeMillis();
            if (Math.abs(observed - epochMillis) > 10000) throw new IllegalStateException("Clock change was not confirmed");
            return success(Long.toString(observed));
        } catch (Exception e) { return error(e); }
    }
    @Override public Bundle setTimeZone(String zoneId) {
        try {
            SettingsPolicy.zone(zoneId);
            if (!"0".equals(command(SETTINGS, "get", "global", "auto_time_zone")))
                throw new IllegalStateException("Turn automatic time zone off first");
            command(CMD, "alarm", "set-timezone", zoneId);
            String observed = command("/system/bin/getprop", "persist.sys.timezone");
            if (!zoneId.equals(observed)) throw new IllegalStateException("Time zone change was not confirmed (" + observed + ")");
            return success(observed);
        } catch (Exception e) { return error(e); }
    }
    @Override public Bundle apnCount() {
        try {
            // Fixed read-only URI/projection. No APN names, credentials or arbitrary provider access.
            String output = command("/system/bin/content", "query", "--uri", "content://telephony/carriers", "--projection", "_id");
            if ("No result found.".equals(output)) return success("0");
            int count = 0;
            for (String line : output.split("\\r?\\n")) if (line.matches("Row: [0-9]+ _id=[0-9]+")) count++;
            if (count == 0) throw new IllegalStateException("APN provider did not return a readable count");
            return success(Integer.toString(count));
        } catch (Exception e) { return error(e); }
    }
    @Override public void destroy() { System.exit(0); }
}
