package dev.k770.nativeui.settings;

import android.content.ComponentName;
import android.content.Context;
import android.content.ServiceConnection;
import android.content.pm.PackageManager;
import android.os.IBinder;
import android.os.Handler;
import android.os.Looper;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import rikka.shizuku.Shizuku;

/** Optional privilege enrollment. Constructing/opening a screen never asks for permission. */
final class ShizukuSettings {
    static final int REQUEST = 7722;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final ExecutorService worker = Executors.newSingleThreadExecutor(r -> { Thread t = new Thread(r, "sony-shizuku"); t.setDaemon(true); return t; });
    private final Runnable changed;
    private final Shizuku.UserServiceArgs args;
    private volatile ISettingsService service;
    private volatile boolean binding, wanted, destroyed, permissionGranted;
    private volatile String issue = "";
    private final ServiceConnection connection = new ServiceConnection() {
        @Override public void onServiceConnected(ComponentName name, IBinder binder) {
            if (destroyed) return;
            service = ISettingsService.Stub.asInterface(binder); binding = false; issue = ""; changed();
        }
        @Override public void onServiceDisconnected(ComponentName name) {
            service = null; binding = false; issue = "Service disconnected"; changed();
        }
    };
    private final Shizuku.OnBinderReceivedListener received = () -> {
        if (wanted) scheduleConnect(); else changed();
    };
    private final Shizuku.OnBinderDeadListener dead = () -> {
        service = null; binding = false; issue = "Shizuku stopped"; changed();
    };
    private final Shizuku.OnRequestPermissionResultListener permission = (request, result) -> {
        if (request != REQUEST || destroyed) return;
        if (result == PackageManager.PERMISSION_GRANTED) scheduleConnect();
        else { issue = "Permission denied. Enable it in Shizuku before retrying."; changed(); }
    };
    ShizukuSettings(Context context, Runnable changed) {
        this.changed = changed;
        args = new Shizuku.UserServiceArgs(new ComponentName(context, SettingsUserService.class))
            .daemon(false).processNameSuffix("sony_settings").version(1);
        Shizuku.addBinderReceivedListenerSticky(received);
        Shizuku.addBinderDeadListener(dead);
        Shizuku.addRequestPermissionResultListener(permission);
    }
    private void changed() { if (!destroyed) main.post(changed); }
    String status() {
        try {
            if (!Shizuku.pingBinder()) { permissionGranted = false; return "Shizuku is not running. Install/start the official Shizuku app using its instructions at shizuku.rikka.app, then return here. Normal Android controls remain available."; }
            if (Shizuku.isPreV11() || Shizuku.getVersion() < 12) return "Shizuku 12 or later is required for the settings user service.";
            permissionGranted = Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED;
            if (!permissionGranted)
                return "Shizuku is running. Select Allow to request access. Privileged controls require your explicit authorization." + (issue.isEmpty() ? "" : "\n" + issue);
            if (service != null && service.asBinder().isBinderAlive()) return "Shizuku connected. Shell/root permissions depend on Android and the manufacturer.";
            return (binding ? "Connecting to Shizuku..." : "Shizuku permission granted. Select Connect.") + (issue.isEmpty() ? "" : "\n" + issue);
        } catch (RuntimeException e) { return "Shizuku unavailable: " + e.getMessage(); }
    }
    String actionLabel() { return connected() ? "Refresh" : permissionGranted ? "Connect" : "Allow"; }
    /** Called only by the explicit Allow/Connect action on the Sony setup panel. */
    void requestExplicitly() {
        wanted = true;
        if (destroyed) return;
        worker.execute(() -> {
            if (destroyed) return;
            try {
                if (!Shizuku.pingBinder()) { issue = "Start Shizuku first"; changed(); return; }
                if (Shizuku.isPreV11() || Shizuku.getVersion() < 12) { issue = "Update Shizuku to version 12 or later"; changed(); return; }
                if (Shizuku.checkSelfPermission() == PackageManager.PERMISSION_GRANTED) connect();
                else Shizuku.requestPermission(REQUEST);
            } catch (RuntimeException e) { issue = e.getMessage(); changed(); }
        });
    }
    private void scheduleConnect() { if (!destroyed) worker.execute(this::connect); }
    private void connect() {
        if (destroyed || binding || service != null) return;
        try {
            if (!Shizuku.pingBinder() || Shizuku.checkSelfPermission() != PackageManager.PERMISSION_GRANTED) return;
            binding = true; Shizuku.bindUserService(args, connection); changed();
        } catch (RuntimeException e) { binding = false; issue = e.getMessage(); changed(); }
    }
    ISettingsService requireService() {
        ISettingsService current = service;
        if (current == null || !current.asBinder().isBinderAlive())
            throw new IllegalStateException("Connect Shizuku in Phone status > Shizuku. This Android operation needs privileged access.");
        return current;
    }
    boolean connected() { return service != null && service.asBinder().isBinderAlive(); }
    void destroy() {
        destroyed = true;
        Shizuku.removeBinderReceivedListener(received); Shizuku.removeBinderDeadListener(dead);
        Shizuku.removeRequestPermissionResultListener(permission);
        worker.execute(() -> {
            if (binding || service != null) try { Shizuku.unbindUserService(args, connection, true); } catch (RuntimeException ignored) {}
            service = null;
        });
        worker.shutdown();
    }
}
