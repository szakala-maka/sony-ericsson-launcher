package dev.k770.nativeui;

import android.app.Activity;
import android.content.SharedPreferences;
import android.content.pm.PackageInfo;
import android.content.pm.PackageManager;
import android.content.pm.ResolveInfo;
import android.os.Looper;
import dev.k770.nativeui.RadioApps.Entry;
import dev.k770.nativeui.activity.RecentApps;

import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.concurrent.FutureTask;

public final class RadioAppsTest {
    private static final class Prefs implements SharedPreferences, SharedPreferences.Editor {
        final Map<String, Object> values = new HashMap<>();
        boolean fail;

        public String getString(String key, String fallback) {
            return (String) values.getOrDefault(key, fallback);
        }
        public Editor edit() {
            if (fail) throw new IllegalStateException();
            return this;
        }
        public Editor putString(String key, String value) { values.put(key, value); return this; }
        public Editor remove(String key) { values.remove(key); return this; }
        public void apply() {}
    }

    private static List<Entry> catalog(RadioApps radio) throws Exception {
        FutureTask<List<Entry>> task = new FutureTask<>(radio::list);
        new Thread(task).start();
        return task.get();
    }

    public static void main(String[] args) throws Exception {
        Locale.setDefault(Locale.US);
        assert Looper.myLooper() == Looper.getMainLooper();
        Activity activity = new Activity();
        PackageManager pm = activity.pm;
        RadioApps radio = new RadioApps(activity);
        Prefs prefs = new Prefs();
        prefs.values.put("other", "preserve");
        assert pm.catalogs == 0 && pm.snapshots == 0 && pm.lookups == 0;
        assert catalog(radio).isEmpty() && pm.snapshots == 0;

        pm.add("shell", "Self", "Radio");
        pm.add("z", "Browse", "Zebra");
        pm.add("x.radio", "Tune", "Wave");
        ResolveInfo row = pm.add("one", "Main", " FM\u202eRadio ");
        ResolveInfo alias = pm.add("one", "Alias", "FM Radio");
        pm.add("a", "Mail", "Alpha");
        pm.add("disabled", "Gone", "Radio").activityInfo.enabled = false;
        pm.add("missing", "Invalid", "FM").activityInfo.applicationInfo.uid = -1;
        List<Entry> entries = catalog(radio);
        assert pm.snapshots == 1 && pm.lookups == 0 && pm.catalogs == 2;
        assert entries.size() == 5;
        assert entries.get(0).componentId.equals("one/Alias");
        Entry choice = entries.get(1);
        assert choice.componentId.equals("one/Main") && choice.label.equals("FM Radio");
        assert entries.get(2).label.equals("Wave");
        assert entries.get(3).label.equals("Alpha") && entries.get(4).label.equals("Zebra");
        assert choice.rank("36") == new AppSearch(choice.label, choice.packageName).rank("36");
        assert choice.rank("radio") > 0 && choice.rank("no-such-app") < 0;
        try {
            entries.clear();
            throw new AssertionError("mutable catalog");
        } catch (UnsupportedOperationException expected) {}
        assert !radio.configured(prefs) && radio.selected(prefs, entries) == null;
        assert !radio.save(prefs, null) && !radio.launch(null);
        assert activity.starts == 0 && prefs.values.size() == 1;

        assert radio.save(prefs, choice) && radio.configured(prefs);
        List<Entry> fresh = catalog(radio);
        assert radio.selected(prefs, fresh) == fresh.get(1) && fresh.get(1) != choice;
        assert activity.starts == 0;
        int full = pm.catalogs, targeted = pm.targeted;
        FutureTask<Boolean> background = new FutureTask<>(() -> radio.launch(choice));
        new Thread(background).start();
        assert !background.get() && pm.targeted == targeted && activity.starts == 0;
        assert radio.launch(choice);
        assert pm.catalogs == full && pm.targeted == targeted + 1;
        assert activity.last.launcher() && activity.last.component.flattenToString().equals("one/Main");
        assert RecentApps.last.equals("one/Main");

        row.label = "fm radio";
        assert radio.configured(prefs) && radio.selected(prefs, catalog(radio)) == null;
        assert !radio.save(prefs, choice) && !radio.launch(choice);
        row.label = "FM Radio";
        row.launcher = false;
        assert alias.launcher && !radio.launch(choice) && radio.selected(prefs, catalog(radio)) == null;
        row.launcher = true;
        PackageInfo info = pm.installs.get("one");
        info.firstInstallTime++;
        assert !radio.launch(choice) && !radio.save(prefs, choice);
        assert radio.selected(prefs, catalog(radio)) == null;
        info.firstInstallTime--;
        info.applicationInfo.uid++;
        assert !radio.launch(choice) && radio.selected(prefs, catalog(radio)) == null;
        info.applicationInfo.uid--;
        row.activityInfo.exported = false;
        assert !radio.launch(choice);
        row.activityInfo.exported = true;
        pm.removed = true;
        assert !radio.launch(choice);
        pm.removed = false;
        pm.disabledAtStart = true;
        assert !radio.launch(choice);
        pm.disabledAtStart = false;
        row.activityInfo.enabled = true;
        activity.failStart = true;
        assert !radio.launch(choice);
        assert activity.starts == 1 && radio.selected(prefs, fresh) == fresh.get(1);

        pm.denied = true;
        assert catalog(radio).isEmpty() && !radio.launch(choice) && !radio.save(prefs, choice);
        pm.denied = false;
        pm.failSnapshot = true;
        assert catalog(radio).isEmpty();
        pm.failSnapshot = false;
        full = pm.catalogs;
        int snapshots = pm.snapshots;
        Thread.currentThread().interrupt();
        assert radio.list().isEmpty() && Thread.interrupted() && pm.catalogs == full;
        pm.cancel = true;
        assert radio.list().isEmpty() && Thread.interrupted() && pm.snapshots == snapshots;
        pm.cancel = false;
        prefs.fail = true;
        assert !radio.save(prefs, choice);
        radio.clear(prefs);
        prefs.fail = false;
        prefs.values.replaceAll((key, value) -> key.equals("other") ? value : Integer.valueOf(9));
        assert !radio.configured(prefs) && radio.selected(prefs, fresh) == null;
        assert radio.save(prefs, choice);
        radio.clear(prefs);
        assert !radio.configured(prefs) && radio.selected(prefs, fresh) == null;
        assert prefs.values.size() == 1 && "preserve".equals(prefs.values.get("other"));
        System.out.println("PASS radio catalog, selection, stale identity, launch and failure checks");
    }
}
