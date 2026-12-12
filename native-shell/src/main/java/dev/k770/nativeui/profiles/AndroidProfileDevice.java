package dev.k770.nativeui.profiles;

import android.Manifest;
import android.app.NotificationManager;
import android.content.Context;
import android.content.pm.PackageManager;
import android.media.AudioManager;
import android.os.Build;
import android.os.Vibrator;
import dev.k770.nativeui.settings.NativeSettingAccess;

/** Worker-only adapter. Uses public audio APIs and the shared validated settings boundary. */
final class AndroidProfileDevice implements ProfileApply.Device {
    private static final String VIBRATION = "vibrate_when_ringing";
    private final Context context;
    private final AudioManager audio;
    AndroidProfileDevice(Context context) {
        this.context = context.getApplicationContext(); audio = (AudioManager) context.getSystemService(Context.AUDIO_SERVICE);
    }
    @Override public ProfileApply.Snapshot read() {
        if (audio == null) throw new IllegalStateException("Android audio service is unavailable.");
        String stored = NativeSettingAccess.readStoredValue(context, VIBRATION);
        int vibration = "0".equals(stored) ? 0 : "1".equals(stored) ? 1 : ProfileModel.UNKNOWN;
        NotificationManager notification = (NotificationManager) context.getSystemService(Context.NOTIFICATION_SERVICE);
        Vibrator vibrator = (Vibrator) context.getSystemService(Context.VIBRATOR_SERVICE);
        return new ProfileApply.Snapshot(new ProfileModel.Values(audio.getRingerMode(), audio.getStreamVolume(AudioManager.STREAM_RING), vibration),
            Build.VERSION.SDK_INT >= 28 ? audio.getStreamMinVolume(AudioManager.STREAM_RING) : 0,
            audio.getStreamMaxVolume(AudioManager.STREAM_RING), audio.isVolumeFixed(),
            notification != null && notification.isNotificationPolicyAccessGranted(), NativeSettingAccess.canWriteStoredValues(context),
            vibrator != null && vibrator.hasVibrator(),
            context.checkSelfPermission(Manifest.permission.MODIFY_AUDIO_SETTINGS) == PackageManager.PERMISSION_GRANTED);
    }
    private void audioAccess() {
        if (context.checkSelfPermission(Manifest.permission.MODIFY_AUDIO_SETTINGS) != PackageManager.PERMISSION_GRANTED)
            throw new SecurityException("Modify audio settings permission is unavailable.");
    }
    @Override public void volume(int value) { audioAccess(); audio.setStreamVolume(AudioManager.STREAM_RING, value, 0); }
    @Override public void mode(int value) { audioAccess(); audio.setRingerMode(value); }
    @Override public void vibration(int value) throws Exception {
        String requested = Integer.toString(value);
        String observed = NativeSettingAccess.writeStoredValue(context, VIBRATION, requested);
        if (!requested.equals(observed)) throw new IllegalStateException("Android did not retain call vibration.");
    }
}
