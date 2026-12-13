package dev.k770.nativeui.mms;

import android.Manifest;
import android.content.Context;
import android.net.NetworkCapabilities;
import android.os.Build;
import android.telephony.NetworkRegistrationInfo;
import android.telephony.SubscriptionManager;
import android.telephony.TelephonyManager;

import java.util.Arrays;
import java.util.Collections;
import java.util.HashSet;
import java.util.function.Consumer;

public final class MmsNetworkTest {
    private static int checks;
    private final Context context = new Context();
    private final TelephonyManager phone = new TelephonyManager();
    private final NetworkRegistrationInfo packet = new NetworkRegistrationInfo();
    private final NetworkCapabilities caps = context.connections.caps;

    private MmsNetworkTest(int api) {
        Build.VERSION.SDK_INT = api;
        SubscriptionManager.defaultData = SubscriptionManager.activeData = 7;
        context.phones.scoped = phone;
        context.phones.service = null; // Only the subscription-scoped manager has service.
        context.sims.sim.slot = api < 30 ? 0 : 1;
        phone.service.records.add(packet);
    }

    private void roam() {
        phone.roaming = phone.service.roaming = packet.roaming = packet.networkRoaming = true;
        caps.notRoaming = false;
    }

    private static void check(String label, int expected, Context context, int sim) {
        int actual = MmsNetwork.state(context, sim);
        if (actual != expected) throw new AssertionError(label + " expected " + expected + ", got " + actual);
        checks++;
    }

    private static void unknown(String label, Consumer<MmsNetworkTest> change) {
        MmsNetworkTest test = new MmsNetworkTest(35);
        change.accept(test);
        check(label, -1, test.context, 7);
    }

    public static void main(String[] args) {
        check("no context", -1, null, 7);
        check("invalid SIM", -1, new Context(), -1);
        check("default sentinel", -1, new Context(), Integer.MAX_VALUE);
        for (int api = 26; api <= 35; api++) {
            MmsNetworkTest test = new MmsNetworkTest(api);
            check("home " + api, 0, test.context, 7);
            test.roam();
            check("roaming " + api, 1, test.context, 7);
            if (api < 30) {
                test.phone.count = 2;
                check("legacy dual SIM " + api, -1, test.context, 7);
            }
        }
        MmsNetworkTest visible = new MmsNetworkTest(35);
        visible.caps.ids = Collections.singleton(7);
        visible.phone.count = 2;
        check("dual SIM with matching network", 0, visible.context, 7);

        unknown("phone permission", t -> t.context.denied = Manifest.permission.READ_PHONE_STATE);
        unknown("network permission", t -> t.context.denied = Manifest.permission.ACCESS_NETWORK_STATE);
        unknown("permission revoked", t -> t.phone.revoked = true);
        unknown("no telephony", t -> t.context.phones = null);
        unknown("no scoped manager", t -> t.context.phones.scoped = null);
        unknown("inactive", t -> t.context.sims.sim = null);
        unknown("wrong SIM", t -> t.context.sims.sim.id = 8);
        unknown("missing slot", t -> t.context.sims.sim.slot = -1);
        unknown("default differs", t -> SubscriptionManager.defaultData = 8);
        unknown("active differs", t -> SubscriptionManager.activeData = 8);
        unknown("manager differs", t -> t.phone.id = 8);
        unknown("SIM locked", t -> t.phone.simState = 2);
        unknown("SIM changed", t -> t.phone.switchSim = true);
        unknown("no data", t -> t.phone.data = 0);
        unknown("unknown radio", t -> t.phone.radio = 0);
        unknown("unrecognized radio", t -> t.phone.radio = 99);
        unknown("IWLAN", t -> t.phone.radio = 18);
        unknown("no default route", t -> t.context.connections.active = null);
        unknown("route changed", t -> t.context.connections.switchRoute = true);
        unknown("lost capabilities", t -> t.context.connections.caps = null);
        unknown("no cellular", t -> t.caps.cellular = false);
        unknown("suspended route", t -> t.caps.suspended = true);
        unknown("Wi-Fi", t -> t.caps.extraTransport = 1);
        unknown("VPN", t -> t.caps.extraTransport = 4);
        unknown("satellite", t -> t.caps.extraTransport = 10);
        unknown("other SIM route", t -> t.caps.ids = Collections.singleton(8));
        unknown("multiple SIM route", t -> t.caps.ids = new HashSet<>(Arrays.asList(7, 8)));
        unknown("no service state", t -> t.phone.service = null);
        unknown("out of service", t -> t.phone.service.state = 1);
        unknown("emergency only", t -> t.phone.service.state = 2);
        unknown("radio off", t -> t.phone.service.state = 3);
        unknown("no registration", t -> t.phone.service.records.clear());
        unknown("duplicate packet registration", t -> t.phone.service.records.add(t.packet));
        unknown("voice only", t -> t.packet.domain = 1);
        unknown("WLAN only", t -> t.packet.transport = 2);
        unknown("unregistered", t -> t.packet.registered = false);
        unknown("network unregistered", t -> t.packet.networkRegistered = false);
        unknown("satellite registration", t -> t.packet.satellite = true);
        unknown("phone roaming", t -> t.phone.roaming = true);
        unknown("service roaming", t -> t.phone.service.roaming = true);
        unknown("data roaming", t -> t.packet.roaming = true);
        unknown("network roaming", t -> t.packet.networkRoaming = true);
        unknown("route roaming", t -> t.caps.notRoaming = false);
        unknown("false phone result", t -> { t.roam(); t.phone.roaming = false; });
        System.out.println("PASS MmsNetwork " + checks + " host checks");
    }
}
