package dev.k770.nativeui.messages;

import java.util.ArrayList;

/** Immutable settings snapshot used by exactly one explicit send. No automatic retries. */
final class MessageDispatchPolicy {
    final boolean deliveryReports;
    final String serviceCentre;
    MessageDispatchPolicy(boolean reports,String centre) {
        deliveryReports=reports;
        serviceCentre=MessageSettingsPolicy.serviceCentre(centre);
    }
    interface Transport<T> {
        void text(String address,String centre,String body,T sent,T delivered);
        void multipart(String address,String centre,ArrayList<String> parts,ArrayList<T> sent,ArrayList<T> delivered);
    }
    <T> void dispatch(Transport<T> transport,String address,ArrayList<String> parts,ArrayList<T> sent,ArrayList<T> delivered) {
        if(parts==null||parts.isEmpty()||sent==null||sent.size()!=parts.size())throw new IllegalArgumentException("Missing SMS send tracking");
        if(deliveryReports&&(delivered==null||delivered.size()!=parts.size()))throw new IllegalArgumentException("Missing SMS delivery tracking");
        if(parts.size()==1)transport.text(address,serviceCentre,parts.get(0),sent.get(0),deliveryReports?delivered.get(0):null);
        else transport.multipart(address,serviceCentre,parts,sent,deliveryReports?delivered:null);
    }
    /** Telephony.Sms status constants: no report (-1), pending (32), complete (0), failed (64). */
    static int sentStatus(boolean reports,int aggregateDelivery) {
        return !reports?-1:aggregateDelivery==0?32:aggregateDelivery>0?0:64;
    }
}
