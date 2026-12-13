package dev.k770.nativeui.connections;

import dev.k770.nativeui.SonyUi;

public final class ConnectionFixture implements SonyConnectionsApp.Backend {
    public SystemPage last;
    public int opens;
    public volatile int reads;
    public volatile boolean fail;
    public SonyConnectionsApp create(SonyUi ui){return new SonyConnectionsApp(ui,this);}
    public NetworkSnapshot read(){
        reads++;
        if(fail)throw new SecurityException();
        return new NetworkSnapshot("Operator: Test network\nCountry: SE\nSIM: Ready\nService: In service\nRoaming: No\nRadio: LTE\nDefault: Mobile",
                "Default: Mobile\nMetered: Yes\nValidated: Yes","USB charging: Yes\nHost devices: 0","Wi-Fi transport: No");
    }
    public boolean open(SystemPage page){opens++;last=page;return !fail;}
}
