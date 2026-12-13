package dev.k770.nativeui.remote;

/** Bluetooth HID report protocol. Android supplies the ID separately from the input bytes. */
final class RemoteReports {
    private RemoteReports() {}
    static final int KEYBOARD=1, MOUSE=2;

    static byte[] descriptor() {
        return new byte[]{
            // Keyboard: modifiers, reserved byte, six key slots. No host configuration reports.
            0x05,1, 0x09,6, (byte)0xa1,1, (byte)0x85,KEYBOARD,
            0x05,7, 0x19,(byte)0xe0, 0x29,(byte)0xe7, 0x15,0, 0x25,1,
            0x75,1, (byte)0x95,8, (byte)0x81,2,
            0x75,8, (byte)0x95,1, (byte)0x81,1,
            0x19,0, 0x29,0x65, 0x25,0x65, (byte)0x95,6, (byte)0x81,0, (byte)0xc0,
            // Mouse: left and right buttons, six padding bits and two signed relative axes.
            0x05,1, 0x09,2, (byte)0xa1,1, (byte)0x85,MOUSE, 0x09,1, (byte)0xa1,0,
            0x05,9, 0x19,1, 0x29,2, 0x15,0, 0x25,1, (byte)0x95,2, 0x75,1, (byte)0x81,2,
            (byte)0x95,1, 0x75,6, (byte)0x81,1,
            0x05,1, 0x09,0x30, 0x09,0x31, 0x15,(byte)0x81, 0x25,0x7f,
            0x75,8, (byte)0x95,2, (byte)0x81,6, (byte)0xc0, (byte)0xc0
        };
    }

    /** Fixed Sony actions are individual taps. Nothing waits on delivery of a key-up event. */
    static boolean tap(RemoteLink link,int profile,int key) {
        if(!RemoteProfile.mapped(profile,key))return false;
        byte[] report=new byte[8];
        report[0]=(byte)RemoteProfile.modifiers(profile,key);
        report[2]=(byte)RemoteProfile.usage(profile,key);
        return link.send(KEYBOARD,report)&&link.send(KEYBOARD,new byte[8]);
    }
    static boolean pointer(RemoteLink link,int button,int dx,int dy) {
        if(button<0||button>2||dx < -24||dx>24||dy < -24||dy>24)return false;
        return link.send(MOUSE,new byte[]{(byte)button,(byte)dx,(byte)dy})
                &&(button==0||link.send(MOUSE,new byte[3]));
    }
}
