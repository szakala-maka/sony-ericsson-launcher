package dev.k770.nativeui.jme.midp.lcdui;
import java.util.ArrayList;
public final class ChoiceGroup extends Item {
    private final ArrayList<String> values=new ArrayList<>();
    private int selected;
    public ChoiceGroup(String label,int type){setLabel(label);}
    public int getSelectedIndex(){return values.isEmpty()?-1:selected;}
    public void insert(int index,String s,Image image){values.add(index,s);}
    String text(){return label+(values.isEmpty()?"":" < "+values.get(selected)+" >");}
    void key(int key){
        int n=values.size();
        if(n>0&&(key==-3||key==-4||key==-5))selected=(selected+n+(key==-3?-1:1))%n;
    }
}
