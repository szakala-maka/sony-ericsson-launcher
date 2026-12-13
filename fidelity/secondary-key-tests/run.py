"""Compile all secondary key handlers from source, then exercise their bytecode on the host."""
import os
from pathlib import Path
import re
import subprocess
import tempfile

here = Path(__file__).resolve().parent
main = here.parents[1] / "native-shell/src/main/java"
ui = main / "dev/k770/nativeui"
android = Path(os.environ.get("ANDROID_HOME") or os.environ["ANDROID_SDK_ROOT"]) / "platforms/android-35/android.jar"
sources = [ui / (name + ".java") for name in (
    "phone/NativeCallActivity", "organizer/AlarmActivity", "media/SonyVideoActivity",
    "videodj/VideoDjPreviewActivity", "imaging/ImagingActivity", "jme/JmeActivity", "demo/DemoActivity")]

# Only shadow framework constructors and the endpoints that would perform real actions.
doubles = {
    "android.content.Context": """
        public static android.content.SharedPreferences prefs;
        public SharedPreferences getSharedPreferences(String name, int mode) { return prefs; }""",
    "android.app.Activity": """
        public int finishes;
        public void finish() { finishes++; }
        public boolean dispatchKeyEvent(android.view.KeyEvent e) { return false; }
        public void runOnUiThread(Runnable r) { r.run(); }""",
    "android.os.Handler": """
        public Handler(Looper l) {}
        public boolean post(Runnable r) { r.run(); return true; }""",
    "android.os.Looper": "public static Looper getMainLooper() { return null; }",
    "android.os.HandlerThread": "public HandlerThread(String s) {}",
    "android.util.SparseIntArray": """
        private final java.util.Map<Integer,Integer> map=new java.util.HashMap<>();
        public int get(int k) { return map.getOrDefault(k,0); }
        public void put(int k,int v) { map.put(k,v); }
        public void delete(int k) { map.remove(k); }""",
    "android.graphics.Rect": "public Rect(int x,int y,int r,int b) {}",
    "android.media.AudioAttributes": """
        public static class Builder {
            public Builder setUsage(int i) { return this; }
            public Builder setContentType(int i) { return this; }
            public AudioAttributes build() { return null; }
        }""",
    "android.telecom.Call": "public int getState() { return 2; }",
    "dev.k770.nativeui.phone.SonyInCallService": """
        public static int answered, ended;
        public static boolean hasCalls() { return true; }
        public static android.telecom.Call primary() { return new android.telecom.Call(); }
        public static String answer() { answered++; return null; }
        public static String end() { ended++; return null; }""",
    "dev.k770.nativeui.organizer.OrganizerAlarms": """
        public boolean snoozed;
        public boolean finish(int id,long at,boolean snooze) { snoozed=snooze; return true; }""",
    "dev.k770.nativeui.jme.JmeRuntime": """
        public interface Host {}
        public String events="";
        public void key(int key,int action) { events+=key+"/"+action+" "; }""",
}

with tempfile.TemporaryDirectory(dir=here) as folder:
    out = Path(folder)
    javac = ["javac", "--release", "8", "-encoding", "UTF-8"]
    path = os.pathsep.join(map(str, (main, here.parents[1] / "app/src/main/java")))
    # The video app picker now reaches the launcher bridge. The keys suite has
    # no recent-app history or launcher Activity (and thus no Shizuku binder).
    recent = out / "api-source" / "RecentApps.java"
    recent.parent.mkdir()
    recent.write_text("package dev.k770.nativeui.activity; public final class RecentApps { "
                      "public static void record(android.app.Activity activity,String id) { throw new AssertionError(); }}")
    subprocess.run([*javac, "-cp", android, "-sourcepath", path, "-d", out / "api", recent, *sources], check=True)
    api = subprocess.check_output(["javap", "-constants", "-classpath", android, "android.view.KeyEvent"], text=True)
    constants = re.findall(r"public static final int \w+ = -?\d+;", api)
    event = (here.parent / "hardware-keys-tests/KeyEvent.java.in").read_text()
    (out / "KeyEvent.java").write_text(event.replace("// SDK constants", "\n".join(constants) + """
        public int getUnicodeChar() {
            return code>=KEYCODE_0 && code<=KEYCODE_9 ? '0'+code-KEYCODE_0 : 0;
        }"""))
    for qualified, body in doubles.items():
        package, name = qualified.rsplit(".", 1)
        base = " extends android.content.Context" if name == "Activity" else ""
        (out / (name + ".java")).write_text(f"package {package}; public class {name}{base} {{ {body} }}")
    cp = os.pathsep.join(map(str, (out / "host", out / "api", android)))
    subprocess.run([*javac, "-d", out / "host", "-cp", cp, *out.glob("*.java"), here / "SecondaryKeys.java"], check=True)
    subprocess.run(["java", "-cp", cp, "dev.k770.nativeui.imaging.SecondaryKeys"], check=True)
