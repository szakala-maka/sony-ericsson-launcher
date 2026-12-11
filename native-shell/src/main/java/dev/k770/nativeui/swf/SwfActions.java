package dev.k770.nativeui.swf;

/** Names for action records in the original corpus. This is metadata, not an interpreter. */
public final class SwfActions {
    private SwfActions(){}
    public static String name(int code){
        switch(code){
            case 0x06:return "Play";case 0x07:return "Stop";
            case 0x0a:return "Add";case 0x0b:return "Subtract";case 0x0c:return "Multiply";case 0x0d:return "Divide";
            case 0x0e:return "Equals";case 0x0f:return "Less";case 0x12:return "Not";case 0x13:return "StringEquals";
            case 0x17:return "Pop";case 0x18:return "ToInteger";case 0x1c:return "GetVariable";case 0x1d:return "SetVariable";
            case 0x20:return "SetTarget2";case 0x21:return "StringAdd";case 0x22:return "GetProperty";case 0x23:return "SetProperty";
            case 0x24:return "CloneSprite";case 0x25:return "RemoveSprite";case 0x26:return "Trace";
            case 0x30:return "RandomNumber";case 0x81:return "GotoFrame";case 0x8b:return "SetTarget";case 0x8c:return "GotoLabel";
            case 0x96:return "Push";case 0x99:return "Jump";case 0x9a:return "GetURL2";case 0x9d:return "If";
            case 0x9e:return "Call";case 0x9f:return "GotoFrame2";
            default:return "Unclassified_0x"+Integer.toHexString(code);
        }
    }
}
