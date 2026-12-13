package dev.k770.nativeui.phone;

import android.app.Activity;
import android.content.ComponentName;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.ResolveInfo;
import android.os.Build;
import android.telecom.PhoneAccount;
import android.telecom.PhoneAccountHandle;
import android.telephony.PhoneNumberUtils;

import java.util.Collections;
import java.util.function.Consumer;

public final class VideoDialerTest {
    private static final String PHONE = "system.phone";
    private static final ComponentName EXPECTED = new ComponentName(PHONE, "Dial");
    private static final String NUMBER = "+12025550123";

    public static void main(String[] args) {
        numbers();
        accounts();
        for (int api = 26; api <= 35; api++) {
            Build.VERSION.SDK_INT = api;
            targets();
            rejected();
            handoff();
        }
        System.out.println("PASS VideoDialer input, accounts, target and handoff (simulated API 26-35)");
    }

    private static void numbers() {
        assert "123".equals(VideoDialer.number(" (1) 2.3 "));
        assert NUMBER.equals(VideoDialer.number(" +1 (202) 555-0123 "));
        assert "000".equals(VideoDialer.number("000"));
        String max = "01234567890123456789";
        assert max.equals(VideoDialer.number(max));
        assert ("+" + max).equals(VideoDialer.number("+" + max));
        for (String invalid : new String[]{null, "", " ", "()+.-", "12", "+12", max + "0", "+" + max + "0",
                "++123", "12+3", "(+1)23", "*123#", "#31#123", "123*", "123#", "123,4", "123;4",
                "123p4", "123W4", "123 ext 4", "123x4", "tel:123", "sip:123@example.org", "%2B123",
                "1/23", "123?", "123&4", "123\t", "\n123", "123\r", "123\0", "123\u007f",
                "123\u202e", "123\u200b", "123\u0661", "123\uff11", "\uff0b123"})
            assert "".equals(VideoDialer.number(invalid)) : invalid;
    }

    private static void accounts() {
        String unknown = "Video accounts unknown";
        Activity a = new Activity();
        assert unknown.equals(VideoDialer.status(null));
        assert unknown.equals(VideoDialer.status(a));
        assert a.telecom.reads == 0;
        a.phonePermission = true;
        a.telecom.denied = true;
        assert unknown.equals(VideoDialer.status(a));
        a.telecom.denied = false;
        assert "No video account".equals(VideoDialer.status(a));
        PhoneAccount account = new PhoneAccount(PhoneAccount.CAPABILITY_VIDEO_CALLING);
        a.telecom.accounts.add(new PhoneAccountHandle(account));
        account.enabled = false;
        assert "No video account".equals(VideoDialer.status(a));
        account.enabled = true;
        account.tel = false;
        assert "No video account".equals(VideoDialer.status(a));
        account.tel = true;
        account.capabilities = 0;
        assert "No video account".equals(VideoDialer.status(a));
        account.capabilities = PhoneAccount.CAPABILITY_SUPPORTS_VIDEO_CALLING;
        assert "Video supported".equals(VideoDialer.status(a));
        a.telecom.accounts.add(new PhoneAccountHandle(null));
        assert unknown.equals(VideoDialer.status(a));
        a.telecom.accounts.add(new PhoneAccountHandle(new PhoneAccount(PhoneAccount.CAPABILITY_VIDEO_CALLING)));
        assert "Video account enabled".equals(VideoDialer.status(a));
        a.telecom.accounts = null;
        assert unknown.equals(VideoDialer.status(a));
        a.telecom = null;
        assert unknown.equals(VideoDialer.status(a));
        assert a.attempts == 0;
    }

    private static Activity ready() {
        Activity a = new Activity();
        a.packages.matches.add(new ResolveInfo(PHONE, "Dial"));
        return a;
    }

    private static void changed(Consumer<Activity> mutate) {
        Activity a = ready();
        ComponentName shown = VideoDialer.target(a);
        assert EXPECTED.equals(shown);
        mutate.accept(a);
        assert !VideoDialer.open(a, shown, NUMBER);
        assert a.attempts == 0;
    }

    private static void unsafe(Consumer<ActivityInfo> mutate) {
        changed(a -> {
            mutate.accept(a.packages.matches.get(0).activityInfo);
            assert VideoDialer.target(a) == null;
        });
    }

    private static void targets() {
        assert VideoDialer.target(null) == null;
        unsafe(info -> info.exported = false);
        unsafe(info -> info.enabled = false);
        unsafe(info -> info.name = "");
        unsafe(info -> info.permission = "restricted");
        unsafe(info -> info.applicationInfo.enabled = false);
        unsafe(info -> info.applicationInfo.flags = 0);
        unsafe(info -> info.applicationInfo.flags |= ApplicationInfo.FLAG_SUSPENDED);
        unsafe(info -> info.applicationInfo.packageName = "mismatch");
        unsafe(info -> info.applicationInfo = null);
        unsafe(info -> info.packageName = info.applicationInfo.packageName = "dev.k770.launcher");
        changed(a -> a.packages.matches.clear());
        changed(a -> a.packages.matches.get(0).activityInfo.name = "Replaced");
        changed(a -> a.packages.matches.add(new ResolveInfo(PHONE, "Second")));
        changed(a -> a.packages.denied = true);
        Activity a = ready();
        a.packages.matches.get(0).activityInfo.applicationInfo.flags = ApplicationInfo.FLAG_UPDATED_SYSTEM_APP;
        assert EXPECTED.equals(VideoDialer.target(a));
        a.packages.matches.add(new ResolveInfo("different.system.app", "Dial"));
        if (Build.VERSION.SDK_INT >= 29) {
            assert EXPECTED.equals(VideoDialer.target(a));
            changed(b -> b.telecom = null);
            changed(b -> b.telecom.system = null);
            changed(b -> b.telecom.system = b.getPackageName());
            changed(b -> b.telecom.system = "different.system.app");
        } else {
            assert VideoDialer.target(a) == null;
        }
    }

    private static void rejected() {
        Activity a = ready();
        assert !VideoDialer.open(null, EXPECTED, NUMBER);
        assert !VideoDialer.open(a, null, NUMBER);
        assert !VideoDialer.open(a, new ComponentName("other", "Dial"), NUMBER);
        for (String value : new String[]{null, "", "123-456", " 123", "*123#", "123;4", "tel:123",
                "911", "112", "+911", "+112", "999", "+999"})
            assert !VideoDialer.open(a, EXPECTED, value) : value;
        PhoneNumberUtils.denied = true;
        assert !VideoDialer.open(a, EXPECTED, NUMBER);
        PhoneNumberUtils.denied = false;
        assert a.attempts == 0;
        changed(b -> b.finishing = true);
        changed(b -> b.destroyed = true);
        if (Build.VERSION.SDK_INT >= 29) {
            assert !VideoDialer.open(a, EXPECTED, "118");
            assert !VideoDialer.open(a, EXPECTED, "+118");
            assert a.attempts == 0;
            changed(b -> b.radio.denied = true);
            changed(b -> b.radio = null);
        }
        a.denyStart = true;
        assert !VideoDialer.open(a, EXPECTED, NUMBER);
        assert a.attempts == 1 && a.launched == null;
    }

    private static void handoff() {
        Activity a = ready();
        ComponentName shown = VideoDialer.target(a);
        assert a.attempts == 0;
        assert VideoDialer.open(a, shown, NUMBER);
        assert a.attempts == 1 && a.telecom.reads == 0;
        assert NUMBER.equals(a.packages.lastNumber);
        Intent intent = a.launched;
        assert "android.intent.action.DIAL".equals(intent.action);
        assert EXPECTED.equals(intent.component);
        assert Build.VERSION.SDK_INT >= 29 ? PHONE.equals(intent.pkg) : intent.pkg == null;
        assert "tel".equals(intent.data.scheme) && NUMBER.equals(intent.data.part);
        assert intent.data.fragment == null;
        assert Collections.singletonMap("android.telecom.extra.START_CALL_WITH_VIDEO_STATE", 3)
                .equals(intent.extras);
    }
}
