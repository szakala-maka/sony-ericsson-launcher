package android.graphics;

public final class Bitmap {
    public final int id, width, height;
    public final int[] pixels;

    public Bitmap(int width,int height){this(0,width,height,null);}
    public Bitmap(int id,int width,int height,int[] pixels){
        this.id=id;this.width=width;this.height=height;this.pixels=pixels;
    }
    public int getWidth(){return width;}
    public int getHeight(){return height;}
}
