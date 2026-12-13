package dev.k770.nativeui.mms;

import android.Manifest;
import android.content.Context;
import android.content.pm.PackageManager;
import android.net.ConnectivityManager;
import android.net.Network;
import android.net.NetworkCapabilities;
import android.os.Build;
import android.telephony.AccessNetworkConstants;
import android.telephony.NetworkRegistrationInfo;
import android.telephony.ServiceState;
import android.telephony.SubscriptionInfo;
import android.telephony.SubscriptionManager;
import android.telephony.TelephonyManager;

import java.util.Set;

/** Passive, uncached sample for automatic MMS retrieval. UNKNOWN must leave the message pending. */
final class MmsNetwork {
    static final int UNKNOWN = -1, HOME = 0, ROAMING = 1;

    private MmsNetwork() {}

    @android.annotation.SuppressLint("MissingPermission") // No location access. Missing reads fail closed.
    static int state(Context context, int subscription) {
        if (context == null || subscription < 0 || subscription == Integer.MAX_VALUE) return UNKNOWN;
        try {
            if (context.checkSelfPermission(Manifest.permission.READ_PHONE_STATE) != PackageManager.PERMISSION_GRANTED
                    || context.checkSelfPermission(Manifest.permission.ACCESS_NETWORK_STATE) != PackageManager.PERMISSION_GRANTED)
                return UNKNOWN;

            SubscriptionManager sims = context.getSystemService(SubscriptionManager.class);
            TelephonyManager phones = context.getSystemService(TelephonyManager.class);
            ConnectivityManager connections = context.getSystemService(ConnectivityManager.class);
            if (sims == null || phones == null || connections == null) return UNKNOWN;
            SubscriptionInfo sim = sims.getActiveSubscriptionInfo(subscription);
            if (sim == null || sim.getSubscriptionId() != subscription || sim.getSimSlotIndex() < 0
                    || (Build.VERSION.SDK_INT < 30 && sim.getSimSlotIndex() != 0))
                return UNKNOWN;
            TelephonyManager phone = phones.createForSubscriptionId(subscription);
            if (phone == null || !dataSim(phone, subscription)
                    || phone.getSimState() != TelephonyManager.SIM_STATE_READY
                    || phone.getDataState() != TelephonyManager.DATA_CONNECTED) return UNKNOWN;
            int radio = phone.getDataNetworkType();
            if (radio < TelephonyManager.NETWORK_TYPE_GPRS || radio > TelephonyManager.NETWORK_TYPE_NR
                    || radio == TelephonyManager.NETWORK_TYPE_IWLAN)
                return UNKNOWN;

            Network network = connections.getActiveNetwork();
            if (network == null) return UNKNOWN;
            NetworkCapabilities caps = connections.getNetworkCapabilities(network);
            if (caps == null || !caps.hasTransport(NetworkCapabilities.TRANSPORT_CELLULAR)
                    || caps.hasTransport(NetworkCapabilities.TRANSPORT_VPN)
                    || caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI)) return UNKNOWN;
            if (Build.VERSION.SDK_INT >= 35) {
                if (caps.hasTransport(NetworkCapabilities.TRANSPORT_SATELLITE)) return UNKNOWN;
                // Android may redact this set. Reject any visible conflict with the scoped data SIM.
                Set<Integer> ids = caps.getSubscriptionIds();
                if (!ids.isEmpty() && (ids.size() != 1 || !ids.contains(subscription))) return UNKNOWN;
            }

            ServiceState service = Build.VERSION.SDK_INT >= 33
                    ? phone.getServiceState(TelephonyManager.INCLUDE_LOCATION_DATA_NONE)
                    : phone.getServiceState();
            if (service == null || service.getState() != ServiceState.STATE_IN_SERVICE) return UNKNOWN;
            boolean roaming = service.getRoaming();
            if (phone.isNetworkRoaming() != roaming) return UNKNOWN;
            if (Build.VERSION.SDK_INT >= 28) {
                if (!caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_SUSPENDED)) return UNKNOWN;
                boolean routeHome = caps.hasCapability(NetworkCapabilities.NET_CAPABILITY_NOT_ROAMING);
                if (routeHome == roaming) return UNKNOWN;
            }
            if (Build.VERSION.SDK_INT >= 30 && !packetService(service, roaming)) return UNKNOWN;

            // A SIM or default route can change while the services are being queried.
            if (!dataSim(phone, subscription) || !network.equals(connections.getActiveNetwork()))
                return UNKNOWN;
            return roaming ? ROAMING : HOME;
        } catch (RuntimeException unavailable) {
            return UNKNOWN;
        }
    }

    @SuppressWarnings("deprecation") // Before API 30 there is no public active data subscription ID.
    private static boolean dataSim(TelephonyManager phone, int subscription) {
        if (SubscriptionManager.getDefaultDataSubscriptionId() != subscription) return false;
        if (Build.VERSION.SDK_INT < 30) return phone.getPhoneCount() == 1;
        return SubscriptionManager.getActiveDataSubscriptionId() == subscription
                && phone.getSubscriptionId() == subscription;
    }

    @android.annotation.TargetApi(30)
    @SuppressWarnings("deprecation") // API 34 distinguishes network registration from carrier overrides.
    private static boolean packetService(ServiceState service, boolean roaming) {
        boolean found = false;
        for (NetworkRegistrationInfo info : service.getNetworkRegistrationInfoList()) {
            if (info.getTransportType() != AccessNetworkConstants.TRANSPORT_TYPE_WWAN
                    || (info.getDomain() & NetworkRegistrationInfo.DOMAIN_PS) == 0) continue;
            if (found || !info.isRegistered() || info.isRoaming() != roaming) return false;
            if (Build.VERSION.SDK_INT >= 34
                    && (!info.isNetworkRegistered() || info.isNetworkRoaming() != roaming)) return false;
            if (Build.VERSION.SDK_INT >= 35 && info.isNonTerrestrialNetwork()) return false;
            found = true;
        }
        return found;
    }
}
