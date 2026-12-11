package dev.k770.launcher;

import android.app.Activity;
import android.content.ActivityNotFoundException;
import android.content.ComponentName;
import android.content.Context;
import android.content.Intent;
import android.content.pm.ActivityInfo;
import android.content.pm.ApplicationInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.graphics.drawable.Drawable;
import android.widget.Toast;

import java.text.Collator;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

/** The current user's visible, enabled MAIN/LAUNCHER activities. */
public final class AppCatalog {
    private AppCatalog() {
    }

    public static List<Entry> load(Context context) {
        final List<Entry> entries = new ArrayList<>();
        PackageManager manager = context.getPackageManager();
        List<ResolveInfo> matches;
        try {
            matches = manager.queryIntentActivities(new Intent(Intent.ACTION_MAIN)
                    .addCategory(Intent.CATEGORY_LAUNCHER), 0);
        } catch (SecurityException ignored) {
            return entries;
        }
        Set<String> seen = new HashSet<>();
        for (ResolveInfo match : matches) {
            ActivityInfo info = match.activityInfo;
            if (info == null || info.packageName == null || info.name == null
                    || context.getPackageName().equals(info.packageName) || !info.exported) {
                continue;
            }
            ComponentName component = new ComponentName(info.packageName, info.name);
            try {
                if (!available(manager, info, component)) {
                    continue;
                }
            } catch (SecurityException | IllegalArgumentException ignored) {
                continue;
            }
            if (!seen.add(component.flattenToString())) {
                continue;
            }
            String label = info.packageName;
            try {
                CharSequence loaded = match.loadLabel(manager);
                if (loaded != null && !loaded.toString().trim().isEmpty()) {
                    label = loaded.toString().trim();
                }
            } catch (RuntimeException ignored) {
                // Apps can disappear or update while the catalog is being read.
            }
            entries.add(new Entry(label, info.packageName, info.name));
        }
        final Collator collator = Collator.getInstance(Locale.getDefault());
        collator.setStrength(Collator.PRIMARY);
        Collections.sort(entries, new Comparator<Entry>() {
            @Override
            public int compare(Entry left, Entry right) {
                int labels = collator.compare(left.label, right.label);
                return labels != 0 ? labels : left.id.compareTo(right.id);
            }
        });
        return entries;
    }

    private static boolean available(PackageManager manager, ActivityInfo info,
            ComponentName component) {
        ApplicationInfo app = info.applicationInfo;
        return app != null && info.exported
                && (app.flags & ApplicationInfo.FLAG_SUSPENDED) == 0
                && enabled(app.enabled, manager.getApplicationEnabledSetting(info.packageName))
                && enabled(info.enabled, manager.getComponentEnabledSetting(component));
    }

    private static boolean enabled(boolean manifestValue, int override) {
        return override == PackageManager.COMPONENT_ENABLED_STATE_ENABLED
                || (override == PackageManager.COMPONENT_ENABLED_STATE_DEFAULT && manifestValue);
    }

    public static final class Entry {
        public final String label;
        public final String packageName;
        public final String className;
        /** Stable across label changes and catalog sorting; unique per launchable component. */
        public final String id;

        private Entry(String label, String packageName, String className) {
            this.label = label;
            this.packageName = packageName;
            this.className = className;
            this.id = new ComponentName(packageName, className).flattenToString();
        }

        public String id() {
            return id;
        }

        public Drawable icon(Context context) {
            PackageManager manager = context.getPackageManager();
            try {
                return manager.getActivityIcon(new ComponentName(packageName, className));
            } catch (PackageManager.NameNotFoundException | RuntimeException ignored) {
                return manager.getDefaultActivityIcon();
            }
        }

        public void launch(Activity activity) {
            if (activity == null) {
                return;
            }
            ComponentName component = new ComponentName(packageName, className);
            try {
                PackageManager manager = activity.getPackageManager();
                ActivityInfo current = manager.getActivityInfo(component, 0);
                if (!available(manager, current, component)) {
                    unavailable(activity);
                    return;
                }
                activity.startActivity(new Intent(Intent.ACTION_MAIN)
                        .addCategory(Intent.CATEGORY_LAUNCHER).setComponent(component)
                        .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK | Intent.FLAG_ACTIVITY_RESET_TASK_IF_NEEDED));
            } catch (PackageManager.NameNotFoundException | ActivityNotFoundException
                    | SecurityException | IllegalArgumentException ignored) {
                unavailable(activity);
            }
        }

        private void unavailable(Activity activity) {
            Toast.makeText(activity, label + " is no longer available", Toast.LENGTH_SHORT).show();
        }
    }
}
