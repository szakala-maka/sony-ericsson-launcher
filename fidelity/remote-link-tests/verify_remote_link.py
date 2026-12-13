"""Run AndroidRemoteLink against a queued, offline HID profile. Use --api35 to also check public APIs."""
import argparse
import os
from pathlib import Path
import subprocess
import tempfile

HERE = Path(__file__).resolve().parent
REMOTE = HERE.parents[1] / "native-shell/src/main/java/dev/k770/nativeui/remote"
SOURCES = [REMOTE / (name + ".java") for name in
           ("AndroidRemoteLink", "RemoteLink", "RemoteReports", "RemoteProfile")]

# No discovery, bonding, radio settings, hardware or network APIs in this host fixture.
STUBS = {
    "android.annotation.TargetApi": "@interface TargetApi { int value(); }",
    "android.annotation.SuppressLint": "@interface SuppressLint { String[] value(); }",
    "android.os.Build": "class Build { public static class VERSION { public static int SDK_INT=35; } }",
    "android.os.Looper": "class Looper { public static Looper getMainLooper(){return new Looper();} }",
    "android.os.Handler": """class Handler {
        private static final Queue<Runnable> work = new ArrayDeque<>();
        public Handler(Looper main) { assert main != null; }
        public boolean post(Runnable action){return work.add(action);}
        public static void drain(){while(!work.isEmpty())work.remove().run();}
    }""",
    "android.Manifest": """class Manifest { public static class permission {
        public static final String BLUETOOTH_CONNECT="connect", BLUETOOTH="legacy";
    }}""",
    "android.content.pm.PackageManager": "class PackageManager { public static final int PERMISSION_GRANTED=0; }",
    "android.content.Context": """class Context {
        public final android.bluetooth.BluetoothManager manager = new android.bluetooth.BluetoothManager();
        public boolean allowed=true;
        public String checked;
        public Context getApplicationContext(){return this;}
        public int checkSelfPermission(String p){checked=p;return allowed?0:-1;}
        public <T> T getSystemService(Class<T> c){return c.cast(manager);}
    }""",
    "android.bluetooth.BluetoothManager": """class BluetoothManager {
        public final BluetoothAdapter adapter = new BluetoothAdapter();
        public BluetoothAdapter getAdapter(){return adapter;}
    }""",
    "android.bluetooth.BluetoothDevice": """class BluetoothDevice {
        public static final int BOND_BONDED=12;
        public boolean bonded=true;
        private final String address;
        public BluetoothDevice(String address){this.address=address;}
        public int getBondState(){return bonded?BOND_BONDED:10;}
        public String getAddress(){return address;}
    }""",
    "android.bluetooth.BluetoothProfile": """interface BluetoothProfile {
        int HID_DEVICE=19, STATE_DISCONNECTED=0, STATE_CONNECTING=1, STATE_CONNECTED=2, STATE_DISCONNECTING=3;
        interface ServiceListener {
            void onServiceConnected(int profile,BluetoothProfile proxy);
            void onServiceDisconnected(int profile);
        }
    }""",
    "android.bluetooth.BluetoothAdapter": """class BluetoothAdapter {
        public boolean enabled=true, accept=true;
        public int requests;
        public final Set<BluetoothDevice> bonds=new HashSet<>();
        public BluetoothProfile.ServiceListener service;
        public Set<BluetoothDevice> getBondedDevices(){return bonds;}
        public boolean isEnabled(){return enabled;}
        public boolean getProfileProxy(android.content.Context c,BluetoothProfile.ServiceListener l,int p){
            assert p==BluetoothProfile.HID_DEVICE;
            requests++; service=l; return accept;
        }
        public void closeProfileProxy(int p,BluetoothProfile proxy){
            assert p==BluetoothProfile.HID_DEVICE; ((BluetoothHidDevice)proxy).closed++;
        }
    }""",
    "android.bluetooth.BluetoothHidDeviceAppSdpSettings": """class BluetoothHidDeviceAppSdpSettings {
        public final byte[] descriptor;
        public BluetoothHidDeviceAppSdpSettings(String n,String d,String p,byte subclass,byte[] desc){
            assert subclass==BluetoothHidDevice.SUBCLASS1_COMBO; descriptor=desc;
        }
    }""",
    "android.bluetooth.BluetoothHidDevice": """final class BluetoothHidDevice implements BluetoothProfile {
        public static final byte SUBCLASS1_COMBO=-64, REPORT_TYPE_INPUT=1, PROTOCOL_REPORT_MODE=1,
            ERROR_RSP_INVALID_RPT_ID=2, ERROR_RSP_UNSUPPORTED_REQ=3, ERROR_RSP_INVALID_PARAM=4;
        public abstract static class Callback {
            public void onAppStatusChanged(BluetoothDevice d,boolean registered){}
            public void onConnectionStateChanged(BluetoothDevice d,int s){}
            public void onVirtualCableUnplug(BluetoothDevice d){}
            public void onGetReport(BluetoothDevice d,byte t,byte id,int len){}
            public void onSetReport(BluetoothDevice d,byte t,byte id,byte[] bytes){}
            public void onSetProtocol(BluetoothDevice d,byte p){}
        }
        public BluetoothDevice expected;
        public Callback callback;
        public java.util.concurrent.Executor executor;
        public int registrations,unregisters,connects,disconnects,closed,sends,replies,errors,state;
        public byte[] descriptor,last;
        public int lastId,error;
        public boolean register=true,connect=true,send=true,throwOnClose;
        public final List<BluetoothDevice> busy=new ArrayList<>();
        public List<BluetoothDevice> getDevicesMatchingConnectionStates(int[] states){
            assert Arrays.equals(states,new int[]{1,2,3});
            return busy;
        }
        public int getConnectionState(BluetoothDevice d){assert d==expected; return state;}
        public boolean registerApp(BluetoothHidDeviceAppSdpSettings s,Object in,Object out,
                                   java.util.concurrent.Executor e,Callback cb){
            registrations++; descriptor=s.descriptor; executor=e; callback=cb; return register;
        }
        public boolean unregisterApp(){
            unregisters++; if(throwOnClose)throw new SecurityException(); return true;
        }
        public boolean connect(BluetoothDevice d){assert d==expected; connects++; return connect;}
        public boolean disconnect(BluetoothDevice d){
            assert d==expected; disconnects++; if(throwOnClose)throw new SecurityException(); return true;
        }
        public boolean sendReport(BluetoothDevice d,int id,byte[] data){
            assert d==expected && state==STATE_CONNECTED; sends++; lastId=id; last=data; return send;
        }
        public boolean replyReport(BluetoothDevice d,byte type,byte id,byte[] data){
            assert d==expected && type==REPORT_TYPE_INPUT; replies++; lastId=id; last=data; return true;
        }
        public boolean reportError(BluetoothDevice d,byte code){
            assert d==expected; errors++; error=code; return true;
        }
    }""",
}


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--api35", action="store_true")
    args = parser.parse_args()
    flags = ["javac", "--release", "8", "-encoding", "UTF-8", "-Xlint:all"]
    with tempfile.TemporaryDirectory(dir=HERE) as folder:
        root = Path(folder)
        if args.api35:
            sdk = Path(os.environ.get("ANDROID_SDK_ROOT") or os.environ["ANDROID_HOME"])
            android = sdk / "platforms/android-35/android.jar"
            if not android.is_file():
                raise RuntimeError("Need Android SDK platform 35 for --api35")
            subprocess.run([*flags, "-cp", android, "-d", root / "api35", *SOURCES], check=True)
            print("API 35 javac PASS", flush=True)
        doubles = []
        for fqcn, declaration in STUBS.items():
            package, name = fqcn.rsplit(".", 1)
            source = root / (name + ".java")
            source.write_text(f"package {package}; import java.util.*; public {declaration}", encoding="utf-8")
            doubles.append(source)
        output = root / "host"
        subprocess.run([*flags, "-d", output, *doubles, *SOURCES, HERE / "RemoteLinkHostTest.java"], check=True)
        subprocess.run(["java", "-ea", "-cp", output, "dev.k770.nativeui.remote.RemoteLinkHostTest"], check=True)


if __name__ == "__main__":
    main()
