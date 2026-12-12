package dev.k770.nativeui.jme.midp.lcdui;
import android.graphics.Bitmap;
import java.util.ArrayList;
public class Form extends Displayable {
    final ArrayList<Item> items=new ArrayList<>();
    int selected;
    public Form(String title){setTitle(title);}
    public int append(String s){Item item=new Item();item.value=s;return append(item);}
    public int append(Item item){items.add(item);return items.size()-1;}
    public void deleteAll(){items.clear();selected=0;}
    public Item get(int index){return items.get(index);}
    public void dispatchKey(int key,int action){
        if(action!=1&&!items.isEmpty()){
            int n=items.size();
            if(key==-1||key==-2)selected=(selected+n+(key==-1?-1:1))%n;
            else get(selected).key(key);
        }
        super.dispatchKey(key,action);
    }
    public Bitmap render(){
        Image image=Image.createImage(240,320);
        Graphics g=image.getGraphics();
        g.drawString(title==null?"":title,4,4,0);
        int y=28;
        for(int i=Math.max(0,selected-3);i<items.size()&&y<292;i++){
            Item item=get(i);
            int h=Math.max(23,item.image==null?0:item.image.getHeight());
            if(i==selected){g.setColor(0x245587);g.fillRect(0,y,240,h);g.setColor(0xffffff);}
            if(item.image!=null)g.drawImage(item.image,2,y,0);
            g.drawString(item.text(),item.image==null?4:6+item.image.getWidth(),y+2,0);
            g.setColor(0);y+=h;
        }
        g.setColor(0xffffff);g.fillRect(0,294,240,26);g.setColor(0);
        for(int key=-6;key>=-7;key--){
            Command command=command(key);
            if(command!=null)g.drawString(command.getLabel(),key==-6?3:237,297,key==-6?4:8);
        }
        return image.bitmap;
    }
}
