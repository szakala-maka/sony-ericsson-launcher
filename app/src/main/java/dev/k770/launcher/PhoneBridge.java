package dev.k770.launcher;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.Intent;
import android.net.Uri;
import android.provider.AlarmClock;
import android.provider.CalendarContract;
import android.provider.CallLog;
import android.provider.ContactsContract;
import android.provider.MediaStore;
import android.provider.Settings;
import android.provider.Telephony;
import android.widget.Toast;

/** Opens user-facing system apps. Never places calls or sends messages itself. */
public final class PhoneBridge {
    private static final int PICK_MEDIA = 703;
    private PhoneBridge() {
    }

    public static void open(Activity activity, String action) {
        if (activity == null) {
            return;
        }
        if (action == null) {
            unavailable(activity);
            return;
        }
        boolean opened;
        switch (action) {
            case "dial":
                dial(activity, "");
                return;
            case "calls":
                opened = start(activity, new Intent(Intent.ACTION_VIEW)
                        .setDataAndType(CallLog.Calls.CONTENT_URI, CallLog.Calls.CONTENT_TYPE))
                        || start(activity, new Intent(Intent.ACTION_DIAL));
                break;
            case "contacts":
                opened = start(activity, new Intent(Intent.ACTION_VIEW,
                        ContactsContract.Contacts.CONTENT_URI))
                        || category(activity, Intent.CATEGORY_APP_CONTACTS);
                break;
            case "new_contact":
                opened = start(activity, new Intent(Intent.ACTION_INSERT)
                        .setDataAndType(ContactsContract.Contacts.CONTENT_URI,
                                ContactsContract.Contacts.CONTENT_TYPE));
                break;
            case "messages":
                opened = messages(activity);
                break;
            case "compose":
                compose(activity, "", "");
                return;
            case "camera":
                opened = start(activity, new Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA))
                        || start(activity, new Intent(MediaStore.ACTION_IMAGE_CAPTURE));
                break;
            case "gallery":
                opened = category(activity, Intent.CATEGORY_APP_GALLERY)
                        || start(activity, new Intent(Intent.ACTION_VIEW)
                        .setDataAndType(MediaStore.Images.Media.EXTERNAL_CONTENT_URI,
                                "vnd.android.cursor.dir/image"))
                        || pick(activity, "image/*");
                break;
            case "music":
                opened = category(activity, Intent.CATEGORY_APP_MUSIC)
                        || start(activity, new Intent(MediaStore.INTENT_ACTION_MUSIC_PLAYER))
                        || pick(activity, "audio/*");
                break;
            case "video":
                opened = start(activity, new Intent(Intent.ACTION_VIEW)
                        .setDataAndType(MediaStore.Video.Media.EXTERNAL_CONTENT_URI,
                                "vnd.android.cursor.dir/video"))
                        || pick(activity, "video/*");
                break;
            case "browser":
                opened = category(activity, Intent.CATEGORY_APP_BROWSER)
                        || start(activity, new Intent(Intent.ACTION_VIEW,
                        Uri.parse("https://www.google.com/")));
                break;
            case "calendar":
                opened = category(activity, Intent.CATEGORY_APP_CALENDAR)
                        || start(activity, new Intent(Intent.ACTION_VIEW,
                        CalendarContract.CONTENT_URI.buildUpon().appendPath("time")
                                .appendPath(Long.toString(System.currentTimeMillis())).build()));
                break;
            case "alarms":
                opened = start(activity, new Intent(AlarmClock.ACTION_SHOW_ALARMS));
                break;
            case "timer":
                // Omitting a duration opens the clock's timer editor for user input.
                opened = start(activity, new Intent(AlarmClock.ACTION_SHOW_TIMERS))
                        || start(activity, new Intent(AlarmClock.ACTION_SET_TIMER)
                        .putExtra(AlarmClock.EXTRA_SKIP_UI, false))
                        || start(activity, new Intent(AlarmClock.ACTION_SHOW_ALARMS));
                break;
            case "bluetooth":
                opened = settings(activity, Settings.ACTION_BLUETOOTH_SETTINGS);
                break;
            case "wifi":
                opened = settings(activity, Settings.ACTION_WIFI_SETTINGS);
                break;
            case "network":
                opened = settings(activity, Settings.ACTION_WIRELESS_SETTINGS);
                break;
            case "sound":
                opened = settings(activity, Settings.ACTION_SOUND_SETTINGS);
                break;
            case "display":
                opened = settings(activity, Settings.ACTION_DISPLAY_SETTINGS);
                break;
            case "storage":
                opened = settings(activity, Settings.ACTION_INTERNAL_STORAGE_SETTINGS);
                break;
            case "settings":
                opened = start(activity, new Intent(Settings.ACTION_SETTINGS));
                break;
            case "home_settings":
                opened = settings(activity, Settings.ACTION_HOME_SETTINGS);
                break;
            case "app_settings":
                opened = start(activity, new Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS,
                        Uri.fromParts("package", activity.getPackageName(), null)))
                        || settings(activity, Settings.ACTION_MANAGE_APPLICATIONS_SETTINGS);
                break;
            case "email":
                opened = category(activity, Intent.CATEGORY_APP_EMAIL)
                        || start(activity, new Intent(Intent.ACTION_SENDTO, Uri.parse("mailto:")));
                break;
            case "recorder":
                opened = start(activity, new Intent(MediaStore.Audio.Media.RECORD_SOUND_ACTION));
                break;
            default:
                opened = false;
                break;
        }
        if (!opened) {
            unavailable(activity);
        }
    }

    public static void dial(Activity activity, String number) {
        if (activity == null) {
            return;
        }
        String value = number == null ? "" : number.trim();
        if (!start(activity, new Intent(Intent.ACTION_DIAL,
                Uri.fromParts("tel", value, null)))
                && !start(activity, new Intent(Intent.ACTION_DIAL))) {
            unavailable(activity);
        }
    }

    public static void compose(Activity activity, String number, String body) {
        if (activity == null) {
            return;
        }
        Intent intent = new Intent(Intent.ACTION_SENDTO,
                Uri.fromParts("smsto", number == null ? "" : number.trim(), null));
        if (body != null && !body.isEmpty()) {
            intent.putExtra("sms_body", body);
        }
        String smsPackage = defaultSmsPackage(activity);
        boolean opened = smsPackage != null
                && start(activity, new Intent(intent).setPackage(smsPackage));
        if (!opened && !start(activity, intent)) {
            unavailable(activity);
        }
    }

    private static boolean messages(Activity activity) {
        String smsPackage = defaultSmsPackage(activity);
        if (smsPackage != null) {
            // Prefer the SMS app's inbox. A composer is the last fallback.
            try {
                Intent launch = activity.getPackageManager().getLaunchIntentForPackage(smsPackage);
                if (launch != null && start(activity, launch)) {
                    return true;
                }
            } catch (SecurityException ignored) {
                // Restricted package lookup must not prevent the implicit fallbacks.
            }
            if (start(activity, new Intent(Intent.ACTION_MAIN)
                    .addCategory(Intent.CATEGORY_APP_MESSAGING).setPackage(smsPackage))
                    || start(activity, new Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:"))
                    .setPackage(smsPackage))) {
                return true;
            }
        }
        return category(activity, Intent.CATEGORY_APP_MESSAGING)
                || start(activity, new Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")));
    }

    private static String defaultSmsPackage(Activity activity) {
        try {
            return Telephony.Sms.getDefaultSmsPackage(activity);
        } catch (SecurityException ignored) {
            return null;
        }
    }

    private static boolean category(Activity activity, String category) {
        return start(activity, Intent.makeMainSelectorActivity(Intent.ACTION_MAIN, category));
    }

    private static boolean pick(Activity activity, String type) {
        try {
            activity.startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).setType(type)
                    .addCategory(Intent.CATEGORY_OPENABLE).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION), PICK_MEDIA);
            return true;
        } catch (ActivityNotFoundException | SecurityException | IllegalArgumentException ignored) {
            return false;
        }
    }

    /** A file-picker fallback should actually open the selected media. */
    public static boolean handleActivityResult(Activity activity, int request, int result, Intent data) {
        if (request != PICK_MEDIA) return false;
        if (result != Activity.RESULT_OK || data == null || data.getData() == null) return true;
        Uri uri=data.getData();
        try {
            String type=activity.getContentResolver().getType(uri);
            Intent view=new Intent(Intent.ACTION_VIEW).setDataAndType(uri,type==null?"application/octet-stream":type)
                    .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
            view.setClipData(android.content.ClipData.newRawUri("Media",uri));
            if (!start(activity,view)) unavailable(activity);
        } catch (SecurityException | IllegalArgumentException ex) {unavailable(activity);}
        return true;
    }

    private static boolean settings(Activity activity, String action) {
        return start(activity, new Intent(action))
                || start(activity, new Intent(Settings.ACTION_SETTINGS));
    }

    private static boolean start(Activity activity, Intent intent) {
        try {
            // Starting directly avoids false negatives from package-visibility filtering.
            activity.startActivity(intent);
            return true;
        } catch (ActivityNotFoundException | SecurityException | IllegalArgumentException ignored) {
            return false;
        }
    }

    private static void unavailable(Activity activity) {
        Toast.makeText(activity, "No available app can open this feature", Toast.LENGTH_SHORT).show();
    }
}
