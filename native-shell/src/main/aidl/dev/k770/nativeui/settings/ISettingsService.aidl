package dev.k770.nativeui.settings;
import android.os.Bundle;

/** Private Shizuku user-service contract. No caller-supplied commands or executable paths. */
interface ISettingsService {
    Bundle readValues() = 0;
    Bundle writeSetting(String name, String value) = 1;
    Bundle setRadio(String radio, boolean enabled) = 2;
    Bundle setClock(long epochMillis) = 3;
    Bundle setTimeZone(String zoneId) = 4;
    Bundle apnCount() = 5;
    void destroy() = 16777114;
}
