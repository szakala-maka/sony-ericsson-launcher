package dev.k770.nativeui;

/**
 * Native reconstruction of enum13 ListLaF_TopmenuWFX geometry.
 * MAIN 0x45450cc8 normal rectangles;0x45450d68 selected expansion;
 * 0x454515a4 header;0x45451264 parameters. Generic Desktop clamp is NOT used.
 * Rectangle bounds are right/bottom exclusive at the Android drawing boundary.
 */
public final class OriginalDesktopGeometry {
    public static final int COLUMNS=3, ROWS=4, CELL_WIDTH=73, CELL_HEIGHT=53;
    public static final int OWNER_LEFT=0, OWNER_TOP=28, OWNER_WIDTH=240, OWNER_HEIGHT=262;
    public static final int HEADER_HEIGHT=36, TITLE_INSET=7, TITLE_NOMINAL_SIZE=22;
    public static final String TITLE_FONT_DESCRIPTOR="E_22R";
    public static final class Box {
        public final int left,top,right,bottom;
        public Box(int left,int top,int right,int bottom){this.left=left;this.top=top;this.right=right;this.bottom=bottom;}
        public int width(){return right-left;}
        public int height(){return bottom-top;}
    }
    private OriginalDesktopGeometry(){}
    public static Box normal(int visibleIndex){
        if(visibleIndex<0||visibleIndex>=12)throw new IllegalArgumentException("Original twelve-cell index required");
        int x=OWNER_LEFT+9+(visibleIndex%COLUMNS)*75,y=OWNER_TOP+HEADER_HEIGHT+(visibleIndex/COLUMNS)*55;
        return new Box(x,y,x+CELL_WIDTH,y+CELL_HEIGHT);
    }
    /** Original selected box can extend beyond x240 and is clipped by the display. */
    public static Box selectedBox(int visibleIndex){Box b=normal(visibleIndex);return new Box(b.left-9,b.top-8,b.right+9,b.bottom+8);}
    /** Position original variant artwork in the recovered selection box, preserving its size. */
    public static Box artwork(int visibleIndex,boolean selected,int originalWidth,int originalHeight){
        if(originalWidth<1||originalHeight<1)throw new IllegalArgumentException("Original image dimensions required");
        Box box=selected?selectedBox(visibleIndex):normal(visibleIndex);
        int x=box.left+(box.width()-originalWidth)/2,y=box.top+(box.height()-originalHeight)/2;
        return new Box(x,y,x+originalWidth,y+originalHeight);
    }
}
