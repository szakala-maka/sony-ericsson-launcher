package dev.k770.nativeui;

import android.content.SharedPreferences;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

/** Ordered launcher component IDs. Each Sony menu has its own preference. */
public final class AppMenuPins {
    private final SharedPreferences prefs;

    public AppMenuPins(SharedPreferences prefs) { this.prefs = prefs; }

    private static String key(boolean games) {
        return games ? "android-menu-games" : "android-menu-applications";
    }

    // The folder validator rejects newlines and invalid XML characters. Leave
    // unreadable preferences untouched instead of replacing them with a partial list.
    private Set<String> read(boolean games) {
        String value;
        try {
            value = prefs.getString(key(games), "");
        } catch (ClassCastException invalid) {
            return null;
        }
        Set<String> ids = new LinkedHashSet<>();
        if (!value.isEmpty()) {
            for (String id : value.split("\n", -1))
                if (!AppFolderStore.component(id) || !ids.add(id)) return null;
        }
        return ids;
    }

    public List<String> components(boolean games) {
        Set<String> ids = read(games);
        return ids == null ? Collections.emptyList() : new ArrayList<>(ids);
    }

    public boolean contains(boolean games, String componentId) {
        Set<String> ids = read(games);
        return ids != null && ids.contains(componentId);
    }

    public boolean toggle(boolean games, String componentId) {
        if (!AppFolderStore.component(componentId)) return false;
        Set<String> ids = read(games);
        if (ids == null) return false;
        if (!ids.add(componentId)) ids.remove(componentId);
        prefs.edit().putString(key(games), String.join("\n", ids)).apply();
        return true;
    }
}
