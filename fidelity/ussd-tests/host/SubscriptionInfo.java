package android.telephony;

public class SubscriptionInfo {
    private final int id,slot;
    private final String label;
    public SubscriptionInfo(int id,int slot,String label){this.id=id;this.slot=slot;this.label=label;}
    public int getSubscriptionId(){return id;}
    public int getSimSlotIndex(){return slot;}
    public CharSequence getDisplayName(){return label;}
}
