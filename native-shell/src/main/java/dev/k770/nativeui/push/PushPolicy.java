package dev.k770.nativeui.push;

import java.util.Set;

/** Only well-formed sender fields are compared. Sender identity is not authenticated. No DNS, suffix or substring matching. */
final class PushPolicy {
    static final int ALWAYS=0, ASK=1, NEVER=2;
    static String address(String value){
        if(value==null||value.length()>15)return "";
        String[] parts=value.split("\\.",-1);
        if(parts.length!=4)return "";
        for(String part:parts){
            if(!part.matches("0|[1-9][0-9]{0,2}")||Integer.parseInt(part)>255)return "";
        }
        return value;
    }
    static String centre(String value){
        return value!=null&&value.matches("\\+?[0-9]{1,20}")?value:"";
    }
    static int decision(int mode,boolean restricted,Set<String> allowed,String serviceCentre,String gateway){
        if(mode!=ALWAYS&&mode!=ASK)return NEVER;
        String phone=centre(serviceCentre),ip=address(gateway);
        if(restricted&&(phone.isEmpty()||!allowed.contains("tel:"+phone))
                &&(ip.isEmpty()||!allowed.contains("ip:"+ip)))return NEVER;
        return mode;
    }
}
