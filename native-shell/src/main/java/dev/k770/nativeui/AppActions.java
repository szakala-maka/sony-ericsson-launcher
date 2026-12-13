package dev.k770.nativeui;

import android.content.ComponentName;
import android.content.Context;
import android.content.pm.LauncherApps;
import android.content.pm.LauncherApps.ShortcutQuery;
import android.content.pm.ShortcutInfo;
import android.os.Process;
import android.os.UserHandle;

import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/** Current user's published shortcuts for a single Android launcher entry. */
final class AppActions {
    private static final int LIMIT = 16;
    private static final int FLAGS = ShortcutQuery.FLAG_MATCH_DYNAMIC
            | ShortcutQuery.FLAG_MATCH_MANIFEST | ShortcutQuery.FLAG_MATCH_PINNED;

    private AppActions() {}

    static final class Item {
        final String id, label, detail;
        final int rank;
        private final String componentId;

        Item(String id, String label, String detail, int rank) {
            this(id, label, detail, rank, null);
        }

        private Item(String id, String label, String detail, int rank, String componentId) {
            this.id = id;
            this.label = label;
            this.detail = detail;
            this.rank = rank;
            this.componentId = componentId;
        }
    }

    static List<Item> query(Context context, String componentId)
            throws SecurityException, IllegalStateException {
        try {
            ComponentName component = component(componentId);
            if (component == null) return Collections.emptyList();
            UserHandle user = Process.myUserHandle();
            List<Item> items = new ArrayList<>();
            for (ShortcutInfo info : read(service(context), component, user, null)) {
                Item item = item(info, component, user);
                if (item != null) items.add(item);
            }
            items.sort(Comparator.comparingInt((Item i) -> i.rank)
                    .thenComparing(i -> i.label).thenComparing(i -> i.id).thenComparing(i -> i.detail));
            Set<String> seen = new HashSet<>();
            List<Item> result = new ArrayList<>();
            for (Item item : items) {
                if (seen.add(item.id)) result.add(item);
                if (result.size() == LIMIT) break;
            }
            return Collections.unmodifiableList(result);
        } catch (SecurityException | IllegalStateException failure) {
            throw failure;
        } catch (RuntimeException failure) {
            throw new IllegalStateException("Cannot read app shortcuts", failure);
        }
    }

    /** Main thread. Only launch a fresh match for the action the user saw. */
    static boolean start(Context context, String componentId, Item selected) {
        try {
            ComponentName component = component(componentId);
            if (component == null || selected == null || selected.id == null
                    || (selected.componentId != null && !selected.componentId.equals(componentId))) {
                return false;
            }
            LauncherApps apps = service(context);
            UserHandle user = Process.myUserHandle();
            for (ShortcutInfo info : read(apps, component, user, selected.id)) {
                Item fresh = item(info, component, user);
                if (fresh == null || !fresh.id.equals(selected.id)) continue;
                if (!fresh.label.equals(selected.label) || !fresh.detail.equals(selected.detail)
                        || !apps.hasShortcutHostPermission()) return false;
                apps.startShortcut(info, null, null);
                return true;
            }
        } catch (RuntimeException unavailable) {
            // Host access, package state or the shortcut can change during launch.
            return false;
        }
        return false;
    }

    private static ComponentName component(String id) {
        if (id == null) return null;
        ComponentName name = ComponentName.unflattenFromString(id);
        return name != null && !name.getPackageName().isEmpty() && id.equals(name.flattenToString())
                ? name : null;
    }

    private static LauncherApps service(Context context) {
        LauncherApps apps = context.getSystemService(LauncherApps.class);
        if (apps == null) throw new IllegalStateException("Launcher service unavailable");
        return apps;
    }

    private static List<ShortcutInfo> read(LauncherApps apps, ComponentName component,
                                           UserHandle user, String id) {
        if (!apps.hasShortcutHostPermission()) throw new SecurityException("Shortcut host required");
        if (!apps.isPackageEnabled(component.getPackageName(), user)
                || !apps.isActivityEnabled(component, user)) return Collections.emptyList();
        ShortcutQuery query = new ShortcutQuery().setPackage(component.getPackageName())
                .setActivity(component).setQueryFlags(FLAGS);
        if (id != null) query.setShortcutIds(Collections.singletonList(id));
        List<ShortcutInfo> shortcuts = apps.getShortcuts(query, user);
        if (shortcuts == null) throw new IllegalStateException("Shortcut query unavailable");
        return shortcuts;
    }

    private static Item item(ShortcutInfo info, ComponentName component, UserHandle user) {
        if (info == null || !info.isEnabled() || !user.equals(info.getUserHandle())
                || !component.getPackageName().equals(info.getPackage())
                || !component.equals(info.getActivity())
                || !(info.isDynamic() || info.isDeclaredInManifest() || info.isPinned())
                || info.getId() == null || info.getId().isEmpty()) return null;
        String label = clean(info.getShortLabel(), 64);
        if (label.isEmpty()) return null;
        return new Item(info.getId(), label, clean(info.getLongLabel(), 160),
                info.getRank(), component.flattenToString());
    }

    private static String clean(CharSequence text, int limit) {
        if (text == null) return "";
        String value = text.toString().replaceAll("[\\p{Cc}\\p{Cf}\\p{Cs}\\p{Z}]+", " ").trim();
        if (value.length() <= limit) return value;
        int end = Character.isHighSurrogate(value.charAt(limit - 1)) ? limit - 1 : limit;
        return value.substring(0, end).trim();
    }
}
