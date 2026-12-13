"""Check SDK compatibility, then exercise the SDK-compiled service against host doubles."""
import os
from pathlib import Path
import re
import subprocess
import tempfile

here = Path(__file__).resolve().parent
package = "dev.k770.nativeui.activity"
source = here.parents[1] / "native-shell/src/main/java" / package.replace(".", "/")
service = source / "AppAlertService.java"
sdk = Path(os.environ.get("ANDROID_SDK_ROOT") or os.environ["ANDROID_HOME"])
jar = sdk / "platforms/android-35/android.jar"
if not jar.is_file():
    raise SystemExit(f"Android SDK platform 35 required at {jar}")

with tempfile.TemporaryDirectory(dir=here) as out:
    javac = ["javac", "--release", "8", "-encoding", "UTF-8", "-Xlint:all", "-Werror", "-d", out]
    subprocess.run([*javac, "-cp", jar, service, here / "SonyEventsApp.java"], check=True)
    print("PASS AppAlertService API 35 compile", flush=True)
    # Check every branch, even if a future test misses a new path through the reader.
    code = subprocess.check_output(
        ["javap", "-classpath", out, "-c", "-p", package + ".AppAlertService"], text=True)
    for owner, allowed in {
        "android/app/Notification": {"flags", "visibility"},
        "android/service/notification/StatusBarNotification": {
            "getPackageName", "getUser", "isClearable", "isOngoing", "getKey", "getNotification"},
        "android/app/NotificationManager": {"isNotificationListenerAccessGranted"},
        "android/content/SharedPreferences": {
            "getBoolean", "getStringSet", "registerOnSharedPreferenceChangeListener",
            "unregisterOnSharedPreferenceChangeListener"},
    }.items():
        members = set(re.findall(re.escape(owner) + r"\.(\w+):", code))
        if not members or members - allowed:
            raise SystemExit(f"Unexpected {owner} API surface {members}")
    print("PASS notification and preferences API restrictions", flush=True)
    subprocess.run([*javac, "-cp", out, *sorted((here / "host-stubs").rglob("*.java")),
                    here / "AppAlertTest.java"], check=True)
    subprocess.run(["java", "-cp", out, package + ".AppAlertTest"], check=True)
