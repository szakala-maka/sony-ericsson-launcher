package dev.k770.nativeui.jme.midp.lcdui;
public class Item {
    String label="",value="";
    Image image;
    public void setLabel(String s){label=s==null?"":s;}
    public void setLayout(int layout){}
    String text(){return label+value;}
    void key(int key){}
}
