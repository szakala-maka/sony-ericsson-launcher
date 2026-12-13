package dev.k770.nativeui.phone;

import android.Manifest;
import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.net.Uri;
import android.os.Build;
import android.telecom.PhoneAccount;
import android.telecom.PhoneAccountHandle;
import android.telecom.TelecomManager;
import android.telecom.VideoProfile;
import android.telephony.PhoneNumberUtils;
import android.telephony.TelephonyManager;

import java.util.List;

/** Hands a number to the system dialer for review. The dialer may ignore the video hint. */
final class VideoDialer {
    private static final String UNKNOWN = "Video accounts unknown";

    private VideoDialer() {}

    static String number(String raw) {
        if (raw == null) return "";
        StringBuilder out = new StringBuilder(21);
        int digits = 0;
        boolean leading = true;
        for (int i = 0; i < raw.length(); i++) {
            char c = raw.charAt(i);
            if (c == ' ') continue;
            if (c >= '0' && c <= '9') {
                if (++digits > 20) return "";
                out.append(c);
            } else if (c == '+' && leading) {
                out.append(c);
            } else if ("().-".indexOf(c) < 0) {
                return "";
            }
            leading = false;
        }
        return digits >= 3 ? out.toString() : "";
    }

    static String status(Activity activity) {
        if (activity == null) return UNKNOWN;
        try {
            if (activity.checkSelfPermission(Manifest.permission.READ_PHONE_STATE)
                    != PackageManager.PERMISSION_GRANTED) return UNKNOWN;
            TelecomManager telecom = activity.getSystemService(TelecomManager.class);
            if (telecom == null) return UNKNOWN;
            List<PhoneAccountHandle> handles = telecom.getCallCapablePhoneAccounts();
            if (handles == null) return UNKNOWN;
            boolean supported = false, incomplete = false;
            for (PhoneAccountHandle handle : handles) {
                PhoneAccount account = handle == null ? null : telecom.getPhoneAccount(handle);
                if (account == null) {
                    incomplete = true;
                    continue;
                }
                if (!account.isEnabled() || !account.supportsUriScheme("tel")) continue;
                if (account.hasCapabilities(PhoneAccount.CAPABILITY_VIDEO_CALLING))
                    return "Video account enabled";
                supported |= account.hasCapabilities(PhoneAccount.CAPABILITY_SUPPORTS_VIDEO_CALLING);
            }
            if (incomplete) return UNKNOWN;
            return supported ? "Video supported" : "No video account";
        } catch (RuntimeException unavailable) {
            return UNKNOWN;
        }
    }

    private static Intent dial(String digits) {
        return new Intent(Intent.ACTION_DIAL, Uri.fromParts("tel", digits, null));
    }

    static ComponentName target(Activity activity) {
        if (activity == null) return null;
        try {
            return resolve(activity, dial("0"));
        } catch (RuntimeException unavailable) {
            return null;
        }
    }

    private static ComponentName resolve(Activity activity, Intent intent) {
        String own = activity.getPackageName();
        String system = null;
        if (Build.VERSION.SDK_INT >= 29) {
            TelecomManager telecom = activity.getSystemService(TelecomManager.class);
            if (telecom == null) return null;
            system = telecom.getSystemDialerPackage();
            if (system == null || system.isEmpty() || system.equals(own)) return null;
            intent.setPackage(system);
        }
        // API 26-28 cannot name the factory dialer. Require a unique external system match.
        int flags = PackageManager.MATCH_DEFAULT_ONLY | PackageManager.MATCH_SYSTEM_ONLY;
        ComponentName found = null;
        for (ResolveInfo match : activity.getPackageManager().queryIntentActivities(intent, flags)) {
            ActivityInfo info = match == null ? null : match.activityInfo;
            if (info == null || !info.enabled || !info.exported || info.name == null
                    || info.name.isEmpty() || info.packageName == null || info.packageName.isEmpty()
                    || info.packageName.equals(own) || (system != null && !system.equals(info.packageName)))
                continue;
            ApplicationInfo app = info.applicationInfo;
            if (app == null || !app.enabled || !info.packageName.equals(app.packageName)
                    || (app.flags & ApplicationInfo.FLAG_SUSPENDED) != 0
                    || (app.flags & (ApplicationInfo.FLAG_SYSTEM | ApplicationInfo.FLAG_UPDATED_SYSTEM_APP)) == 0)
                continue;
            if (info.permission != null && !info.permission.isEmpty()
                    && activity.checkSelfPermission(info.permission) != PackageManager.PERMISSION_GRANTED)
                continue;
            ComponentName candidate = new ComponentName(info.packageName, info.name);
            if (found != null && !found.equals(candidate)) return null;
            found = candidate;
        }
        return found;
    }

    @SuppressWarnings("deprecation") // PhoneNumberUtils is the public check on API 26-28.
    private static boolean emergency(Activity activity, String value) {
        String digits = value.startsWith("+") ? value.substring(1) : value;
        if ("112".equals(digits) || "911".equals(digits)
                || PhoneNumberUtils.isEmergencyNumber(value)
                || (!digits.equals(value) && PhoneNumberUtils.isEmergencyNumber(digits))) return true;
        if (Build.VERSION.SDK_INT < 29) return false;
        TelephonyManager radio = activity.getSystemService(TelephonyManager.class);
        return radio == null || radio.isEmergencyNumber(value)
                || (!digits.equals(value) && radio.isEmergencyNumber(digits));
    }

    static boolean open(Activity activity, ComponentName expected, String value) {
        if (activity == null || expected == null || value == null || value.isEmpty()
                || !value.equals(number(value))) return false;
        try {
            if (activity.isFinishing() || activity.isDestroyed() || emergency(activity, value))
                return false;
            Intent intent = dial(value);
            if (!expected.equals(resolve(activity, intent))) return false;
            intent.setComponent(expected);
            intent.putExtra(TelecomManager.EXTRA_START_CALL_WITH_VIDEO_STATE, VideoProfile.STATE_BIDIRECTIONAL);
            activity.startActivity(intent);
            return true;
        } catch (RuntimeException unavailable) {
            return false;
        }
    }
}
