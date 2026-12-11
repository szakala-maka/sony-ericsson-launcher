package dev.k770.nativeui;

import java.util.*;

/**
 * Native reconstruction of recovered DesktopTopMenuGFX2 navigation.
 * Evidence: MAIN TopmenuWFX key callback 0x45450f2c. The generic Desktop
 * callback 0x4544b340 corroborates the rule but is not the enum13 renderer.
 * Original visibility/replacement predicates must resolve the entry list first.
 */
public final class OriginalDesktopState {
    public enum Direction { LEFT, RIGHT, UP, DOWN }
    private final List<OriginalMenu.Entry> visible;
    public final int columns;
    private int selected;

    public OriginalDesktopState(List<OriginalMenu.Entry> resolvedVisible,int columns,int originalInitialIndex){
        if(resolvedVisible==null||resolvedVisible.isEmpty()||columns<1||resolvedVisible.size()%columns!=0)
            throw new IllegalArgumentException("Resolved original complete-grid entries and columns required");
        if(originalInitialIndex<0||originalInitialIndex>=resolvedVisible.size())throw new IllegalArgumentException("Original highlight out of range");
        visible=Collections.unmodifiableList(new ArrayList<>(resolvedVisible));this.columns=columns;selected=originalInitialIndex;
    }
    public int count(){return visible.size();}
    public int selectedIndex(){return selected;}
    public OriginalMenu.Entry selectedEntry(){return visible.get(selected);}
    public List<OriginalMenu.Entry> visibleEntries(){return visible;}
    public void move(Direction direction){
        int delta;
        switch(direction){case LEFT:delta=-1;break;case RIGHT:delta=1;break;case UP:delta=-columns;break;case DOWN:delta=columns;break;default:throw new AssertionError(direction);}
        selected=(selected+delta+visible.size())%visible.size();
    }
    /** Original numeric keypad's row-major 1..9,*0# positions, after MapToKeypad resolution. */
    public boolean selectKeypad(char key){
        int index=key>='1'&&key<='9'?key-'1':key=='*'?9:key=='0'?10:key=='#'?11:-1;
        if(index<0||index>=visible.size())return false;selected=index;return true;
    }
}
