package dev.k770.nativeui.phone;

import java.util.IdentityHashMap;
import java.util.Map;
import java.util.UUID;

/** Main-thread, identity-scoped capabilities for a user's notification actions. */
final class CallActionTokens<T> {
    private final Map<T,String> tokens=new IdentityHashMap<>();
    String issue(T call){
        String token=tokens.get(call);
        if(token==null){token=UUID.randomUUID().toString();tokens.put(call,token);}
        return token;
    }
    T take(String token){
        if(token==null)return null;
        T target=null;for(Map.Entry<T,String> entry:tokens.entrySet())if(token.equals(entry.getValue())){target=entry.getKey();break;}
        if(target!=null)tokens.remove(target);
        return target;
    }
    void forget(T call){tokens.remove(call);}
    void clear(){tokens.clear();}
}
