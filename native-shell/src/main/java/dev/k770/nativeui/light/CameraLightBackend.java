package dev.k770.nativeui.light;

import android.Manifest;
import android.app.Activity;
import android.content.pm.PackageManager;
import android.hardware.camera2.CameraAccessException;
import android.hardware.camera2.CameraCharacteristics;
import android.hardware.camera2.CameraManager;
import android.os.Handler;
import android.os.Looper;

/** One callback per attempt so queued notifications cannot affect a later session. */
final class CameraLightBackend implements LightBackend {
    static final int REQUEST_CAMERA = 0x4c25;
    private final Activity activity;
    private final Handler main = new Handler(Looper.getMainLooper());
    private Attempt current;

    CameraLightBackend(Activity activity) { this.activity = activity; }

    @Override public void start(Listener listener) {
        try {
            CameraManager manager = activity.getSystemService(CameraManager.class);
            String id = manager == null ? null : flashCamera(manager);
            if (id == null) { listener.onState(State.UNAVAILABLE); return; }
            current = new Attempt(manager, id, listener);
            main.postDelayed(current.timeout, 3000);
            manager.registerTorchCallback(current, main);
        } catch (CameraAccessException | RuntimeException error) {
            fail(listener, error);
        }
    }

    private static String flashCamera(CameraManager manager) throws CameraAccessException {
        String fallback = null;
        for (String id : manager.getCameraIdList()) {
            CameraCharacteristics info = manager.getCameraCharacteristics(id);
            if (!Boolean.TRUE.equals(info.get(CameraCharacteristics.FLASH_INFO_AVAILABLE))) continue;
            if (Integer.valueOf(CameraCharacteristics.LENS_FACING_BACK).equals(
                    info.get(CameraCharacteristics.LENS_FACING))) return id;
            if (fallback == null) fallback = id;
        }
        return fallback;
    }

    private void fail(Listener listener, Exception error) {
        if (current != null) current.detach();
        if (error instanceof SecurityException) {
            // Some devices allow the torch API without camera access. Only ask after
            // Android blocks an explicit activation. Granting access never starts it.
            listener.onState(State.DENIED);
            if (activity.checkSelfPermission(Manifest.permission.CAMERA) != PackageManager.PERMISSION_GRANTED) {
                try { activity.requestPermissions(new String[]{Manifest.permission.CAMERA}, REQUEST_CAMERA); }
                catch (RuntimeException unavailable) { /* Keep the denial visible. */ }
            }
            return;
        }
        if (error instanceof CameraAccessException) {
            int reason = ((CameraAccessException)error).getReason();
            if (reason == CameraAccessException.CAMERA_IN_USE || reason == CameraAccessException.MAX_CAMERAS_IN_USE) {
                listener.onState(State.IN_USE);
                return;
            }
        }
        listener.onState(State.UNAVAILABLE);
    }

    @Override public void stop() {
        Attempt active = current;
        if (active == null) return;
        active.detach();
        if (active.owned) {
            try { active.manager.setTorchMode(active.id, false); }
            catch (CameraAccessException | RuntimeException lost) {
                // A disconnected or reassigned camera must not be toggled again.
                throw new IllegalStateException("Could not release the torch", lost);
            }
        }
    }

    private final class Attempt extends CameraManager.TorchCallback {
        final CameraManager manager;
        final String id;
        final Listener listener;
        final Runnable timeout = () -> finish(State.UNAVAILABLE);
        final Runnable enable = this::enable;
        boolean owned;

        Attempt(CameraManager manager, String id, Listener listener) {
            this.manager = manager;
            this.id = id;
            this.listener = listener;
        }

        @Override public void onTorchModeChanged(String cameraId, boolean enabled) {
            if (current != this || !id.equals(cameraId)) return;
            if (owned) {
                if (!enabled) finish(State.UNAVAILABLE);
                return;
            }
            // Registration first reports existing state. Never claim an already-lit torch.
            if (enabled) { finish(State.IN_USE); return; }
            // Process any already-queued ownership changes before acting on the snapshot.
            main.removeCallbacks(enable);
            main.post(enable);
        }

        private void enable() {
            if (current != this || owned) return;
            try {
                manager.setTorchMode(id, true);
            } catch (CameraAccessException | RuntimeException error) {
                fail(listener, error);
                return;
            }
            owned = true;
            main.removeCallbacks(timeout);
            listener.onState(State.ON);
        }

        @Override public void onTorchModeUnavailable(String cameraId) {
            if (id.equals(cameraId)) finish(State.IN_USE);
        }

        void finish(State state) {
            if (current != this) return;
            detach();
            listener.onState(state);
        }

        void detach() {
            current = null;
            main.removeCallbacks(enable);
            main.removeCallbacks(timeout);
            try { manager.unregisterTorchCallback(this); }
            catch (RuntimeException disconnected) { /* Late callbacks fail the identity check. */ }
        }
    }
}
