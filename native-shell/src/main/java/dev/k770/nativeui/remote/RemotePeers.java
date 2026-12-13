package dev.k770.nativeui.remote;

import android.Manifest;
import android.app.Activity;
import android.bluetooth.BluetoothAdapter;
import android.bluetooth.BluetoothDevice;
import android.bluetooth.BluetoothManager;
import android.content.Context;
import android.content.Intent;
import android.content.pm.PackageManager;
import android.os.Build;
import android.provider.Settings;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

/** A single read of existing bonds. Never request discovery, pairing or adapter changes. */
class RemotePeers {
    static final int REQUEST=7904;
    enum State { READY, DENIED, OFF, MISSING, OLD, FAILED }
    static final class Peer {
        final String name,address;
        Peer(String name,String address){
            String clean=name==null?"":name.replaceAll("[\\p{Cc}\\p{Cf}]"," ").trim();
            this.name=clean.isEmpty()?"Computer":clean.substring(0,clean.offsetByCodePoints(0,
                    Math.min(28,clean.codePointCount(0,clean.length()))));
            this.address=address;
        }
    }
    static final class Result {
        final State state;
        final List<Peer> peers;
        Result(State state){this(state,Collections.emptyList());}
        Result(State state,List<Peer> peers){this.state=state;this.peers=peers;}
    }
    private final Activity host;
    RemotePeers(Activity host){this.host=host;}
    @android.annotation.SuppressLint("MissingPermission")
    Result read(){
        if(Build.VERSION.SDK_INT<28)return new Result(State.OLD);
        try{
            Context c=host.getApplicationContext();
            BluetoothManager manager=c.getSystemService(BluetoothManager.class);
            BluetoothAdapter adapter=manager==null?null:manager.getAdapter();
            if(adapter==null)return new Result(State.MISSING);
            if(Build.VERSION.SDK_INT>=31&&c.checkSelfPermission(Manifest.permission.BLUETOOTH_CONNECT)
                    !=PackageManager.PERMISSION_GRANTED)return new Result(State.DENIED);
            if(!adapter.isEnabled())return new Result(State.OFF);
            List<Peer> rows=new ArrayList<>();
            for(BluetoothDevice device:adapter.getBondedDevices()){
                if(device.getBondState()!=BluetoothDevice.BOND_BONDED
                        ||device.getType()==BluetoothDevice.DEVICE_TYPE_LE)continue;
                rows.add(new Peer(device.getName(),device.getAddress()));
            }
            rows.sort((a,b)->{
                int order=a.name.compareToIgnoreCase(b.name);
                return order==0?a.address.compareTo(b.address):order;
            });
            return new Result(State.READY,rows);
        }catch(RuntimeException e){return new Result(State.FAILED);}
    }
    boolean settings(){
        try{
            host.startActivity(new Intent(Settings.ACTION_BLUETOOTH_SETTINGS));
            return true;
        }catch(RuntimeException e){return false;}
    }
    boolean permission(){
        if(Build.VERSION.SDK_INT<31)return false;
        try{
            host.requestPermissions(new String[]{Manifest.permission.BLUETOOTH_CONNECT},REQUEST);
            return true;
        }catch(RuntimeException e){return false;}
    }
    RemoteLink link(){
        if(Build.VERSION.SDK_INT<28)throw new IllegalStateException("Android 9 required");
        return new AndroidRemoteLink(host);
    }
}
