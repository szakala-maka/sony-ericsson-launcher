package android.graphics;

public final class Bitmap {
    public final String name;
    private final int width,height;
    public Bitmap(String name,int width,int height){this.name=name;this.width=width;this.height=height;}
    public int getWidth(){return width;}
    public int getHeight(){return height;}
}
