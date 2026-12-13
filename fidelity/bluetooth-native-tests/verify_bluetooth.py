"""Exercise the actual Bluetooth controller and backend on a host JVM, optionally javac API 35."""
import argparse
import os
from pathlib import Path
import subprocess
import tempfile

HERE = Path(__file__).resolve().parent
LAUNCHER = HERE.parents[1]
MAIN = LAUNCHER / "native-shell/src/main"
UI = MAIN / "java/dev/k770/nativeui"
SOURCES = sorted((UI / "bluetooth").glob("*.java"))

# Deliberately omit discovery, writes, permission request, hardware address and logging APIs.
STUBS = {
    "android.annotation.SuppressLint": "@interface SuppressLint { String[] value(); }",
    "android.graphics.Canvas": "class Canvas {}",
    "android.os.Bundle": """class Bundle {
        public final Map<String,Object> fields=new HashMap<>();
        public String getString(String k){return (String)fields.get(k);}
        public void putString(String k,String v){fields.put(k,v);}
        public int getInt(String k){return (Integer)fields.getOrDefault(k,0);}
        public void putInt(String k,int v){fields.put(k,v);}
    }""",
    "android.os.Build": "class Build { public static class VERSION { public static int SDK_INT=35; } }",
    "android.os.Looper": "class Looper { public static Looper getMainLooper(){return null;} }",
    "android.os.Handler": """class Handler {
        public static Runnable pending;
        public Handler(Looper l){}
        public void postDelayed(Runnable r,long delay){pending=r;}
        public void removeCallbacks(Runnable r){if(pending==r)pending=null;}
    }""",
    "android.os.ParcelUuid": """class ParcelUuid {
        public UUID getUuid(){return UUID.fromString("0000111e-0000-1000-8000-00805f9b34fb");}
    }""",
    "android.content.Intent": "class Intent { public final String action; public Intent(String a){action=a;} }",
    "android.content.pm.PackageManager": "class PackageManager { public static final int PERMISSION_GRANTED=0; }",
    "android.Manifest": """class Manifest { public static class permission {
        public static final String BLUETOOTH_CONNECT="connect", BLUETOOTH="legacy";
    }}""",
    "android.provider.Settings": """class Settings { public static final String ACTION_BLUETOOTH_SETTINGS="bt"; }""",
    "android.content.Context": """class Context {
        public int grant;
        public String checked;
        public final android.bluetooth.BluetoothManager manager=new android.bluetooth.BluetoothManager();
        public Context getApplicationContext(){return this;}
        public int checkSelfPermission(String perm){checked=perm; return grant;}
        public <T> T getSystemService(Class<T> c){return c.cast(manager);}
    }""",
    "android.app.Activity": """class Activity extends android.content.Context {
        public String action;
        public void startActivity(android.content.Intent i){action=i.action;}
    }""",
    "android.bluetooth.BluetoothManager": """class BluetoothManager {
        public BluetoothAdapter adapter=new BluetoothAdapter();
        public BluetoothAdapter getAdapter(){return adapter;}
    }""",
    "android.bluetooth.BluetoothClass": """class BluetoothClass {
        public static class Device {
            public static final int AUDIO_VIDEO_HANDSFREE=1,AUDIO_VIDEO_WEARABLE_HEADSET=2,AUDIO_VIDEO_CAR_AUDIO=3;
        }
        public int getDeviceClass(){return 3;}
    }""",
    "android.bluetooth.BluetoothDevice": """class BluetoothDevice {
        public String name;
        public BluetoothClass type;
        public android.os.ParcelUuid[] services;
        public BluetoothDevice(String name){this.name=name;}
        public String getName(){return name;}
        public BluetoothClass getBluetoothClass(){return type;}
        public android.os.ParcelUuid[] getUuids(){return services;}
    }""",
    "android.bluetooth.BluetoothProfile": """interface BluetoothProfile {
        int HEADSET=1,A2DP=2;
        interface ServiceListener {
            void onServiceConnected(int p,BluetoothProfile proxy);
            void onServiceDisconnected(int p);
        }
        List<BluetoothDevice> getConnectedDevices();
    }""",
    "android.bluetooth.BluetoothAdapter": """class BluetoothAdapter {
        public static final int SCAN_MODE_NONE=0, SCAN_MODE_CONNECTABLE=1, SCAN_MODE_CONNECTABLE_DISCOVERABLE=2;
        public boolean on=true,accepted=true;
        public int requests,closed,scans;
        public final Set<BluetoothDevice> bonded=new HashSet<>();
        public BluetoothProfile.ServiceListener callback;
        public Set<BluetoothDevice> getBondedDevices(){return bonded;}
        public int getScanMode(){scans++;return SCAN_MODE_CONNECTABLE_DISCOVERABLE;}
        public boolean isEnabled(){return on;}
        public boolean getProfileProxy(android.content.Context c,BluetoothProfile.ServiceListener l,int p){
            requests++; callback=l; return accepted;
        }
        public void closeProfileProxy(int p,BluetoothProfile proxy){closed++;}
    }""",
}


def run(*args):
    subprocess.run(list(map(str, args)), check=True)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--api35", action="store_true")
    args = parser.parse_args()
    with tempfile.TemporaryDirectory(prefix="sony-bt-") as work:
        root = Path(work)
        recorder = root / "SonyUi.java"
        recorder.write_bytes((HERE / "SonyUi.java.in").read_bytes())
        doubles = [recorder]
        for fqcn, declaration in STUBS.items():
            package, name = fqcn.rsplit(".", 1)
            source = root / (name + ".java")
            source.write_text(f"package {package}; import java.util.*; public {declaration}", encoding="utf-8")
            doubles.append(source)
        flags = ["--release", "8", "-encoding", "UTF-8", "-Xlint:all"]
        run("javac", *flags, "-d", root, *doubles, *SOURCES, UI / "SonyApp.java", UI / "OriginalLanguage.java",
            UI / "OriginalSymbolTable.java", HERE / "BluetoothHostTest.java")
        run("java", "-ea", "-cp", root, "dev.k770.nativeui.bluetooth.BluetoothHostTest", MAIN / "assets/sony")
        if args.api35:
            sdk = Path(os.environ.get("ANDROID_SDK_ROOT") or os.environ["ANDROID_HOME"])
            android = sdk / "platforms/android-35/android.jar"
            if not android.is_file():
                raise RuntimeError("Need API 35 for --api35")
            output = root / "api35"
            output.mkdir()
            run("javac", *flags, "-cp", android, "-sourcepath", MAIN / "java", "-d", output, *SOURCES)
            print("API 35 javac PASS")


if __name__ == "__main__":
    main()
