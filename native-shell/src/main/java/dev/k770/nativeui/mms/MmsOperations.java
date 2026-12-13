package dev.k770.nativeui.mms;

import java.io.*;
import java.util.UUID;

/** Durable one-shot dispatch seam; tests inject a transport with zero modem access. */
public final class MmsOperations {
    public interface Transport {void send(MmsMessage message,byte[] pdu)throws Exception;void download(MmsMessage message,String location)throws Exception;}
    private final MmsStore store;private final Transport transport;
    public MmsOperations(MmsStore store,Transport transport){this.store=store;this.transport=transport;}
    public void abandon(String id)throws IOException{synchronized(MmsBackendLock.LOCK){MmsMessage m=store.load(id);if(!m.pending)return;m.pending=false;m.token="";m.status="Result unknown (closed locally)";m.error="Closing local tracking does not cancel a carrier operation. Never retry automatically.";store.save(m);}}
    public void send(String id)throws IOException{send(id,0);}
    public void send(String id,long expirySeconds)throws IOException{ synchronized(MmsBackendLock.LOCK){MmsMessage m=store.load(id);if(m.incoming||m.pending||!m.status.equals("Draft"))throw new IOException("Message is not an unsent draft; copy it to a new draft for an explicit new send");String token=UUID.randomUUID().toString();byte[] pdu=MmsPdu.send(m,token,expirySeconds);m.token=token;m.transaction=token;m.pending=true;m.status="Send result unknown";m.error="";store.save(m);try{transport.send(m,pdu);}catch(Exception failed){m.error="Android transport did not complete. Result unknown; do not retry automatically.";store.save(m);throw new IOException(m.error);}}}
    public void download(String id)throws IOException{synchronized(MmsBackendLock.LOCK){MmsMessage m=store.load(id);if(!m.incoming||m.pending||!m.status.equals("Download available"))throw new IOException("Download is not available");if(m.declaredSize<1||m.declaredSize>MmsMessage.MAX_BYTES)throw new IOException("Declared MMS size exceeds 600 KB safety limit");String location=MmsLocation.check(m.location);m.token=UUID.randomUUID().toString();m.pending=true;m.status="Download result unknown";m.error="";store.save(m);try{transport.download(m,location);}catch(Exception failed){m.error="Android download did not complete. Result unknown; no automatic retry.";store.save(m);throw new IOException(m.error);}}}
    public boolean complete(String id,String token,boolean success,byte[] payload,int result)throws IOException{synchronized(MmsBackendLock.LOCK){MmsMessage m=store.load(id);if(!m.pending||!m.token.equals(token)||!MmsMessage.validId(token))return false;m.pending=false;m.token="";m.error="";
        if(!success){m.status=m.incoming?"Download available":"Send failed";m.error="Android MMS transport result "+result;}
        else if(m.incoming){m.raw=payload;try{MmsPdu.Decoded d=MmsPdu.decode(payload);if(d.type!=MmsPdu.RETRIEVE)throw new IOException("Expected retrieve-confirm");if(d.retrieve>128)throw new IOException("MMSC retrieve status "+d.retrieve);MmsPdu.presentation(d,m);m.status="Received";}catch(IOException invalid){m.status="Download payload error";m.error=invalid.getMessage();}}
        else{m.status="Sent to MMSC";if(payload.length>0){try{MmsPdu.Decoded d=MmsPdu.decode(payload);if(d.type!=MmsPdu.SEND_CONF||!m.transaction.equals(d.transaction))throw new IOException("Send-confirm transaction mismatch");if(d.response!=128){m.status="Send rejected";m.error="MMSC response status "+d.response;}}catch(IOException invalid){m.status="Send result unknown";m.error=invalid.getMessage();}m.raw=payload;}}
        store.save(m);return true;}}
}
