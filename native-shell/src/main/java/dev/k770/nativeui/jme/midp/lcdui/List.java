package dev.k770.nativeui.jme.midp.lcdui;
public final class List extends Form {
    private Command select=new Command("Select",Command.ITEM,0);
    public List(String title,int type){super(title);}
    public int append(String text,Image image){Item item=new Item();item.value=text;item.image=image;return append(item);}
    public int getSelectedIndex(){return items.isEmpty()?-1:selected;}
    public String getString(int index){return get(index).value;}
    public void setSelectCommand(Command command){select=command;}
    public void dispatchKey(int key,int action){
        if(key==-5&&action==0&&select!=null&&listener!=null)listener.commandAction(select,this);
        else super.dispatchKey(key,action);
    }
}
