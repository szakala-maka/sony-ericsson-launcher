package dev.k770.nativeui.files;

/** Selection changes immediately. The name follows and the page fills in decode order. */
public final class PictureMotion {
    private Object browser;
    private int first, primary, target, caption;
    private long opened, changed, last;

    public int grid(Object owner,int page,int selected,long now){
        // A comparison frame must neither restart nor consume a live transition.
        if(now<0)return selected;
        if(browser!=owner||first!=page||now<last){
            browser=owner;
            first=page;
            primary=caption=target=selected;
            opened=changed=now;
        }else{
            if(now-changed>=120)caption=target;
            if(selected!=target){
                target=selected;
                changed=now;
            }
        }
        last=now;
        return caption;
    }

    void viewer(long now){
        if(now>=0)browser=null;
    }

    // files16/retreat: first the selected picture, then the remaining pictures
    // in reading order. Directory cells already have artwork on the first frame.
    public boolean visible(int index,int rank,long now){
        if(now<0)return true;
        int order=index==primary?0:index<primary?rank+1:rank;
        return now-opened>=120+order*65;
    }

    static int sizeIcon(int w,int h){
        int major=Math.max(w,h),minor=Math.min(w,h);
        if(major==320&&minor==240)return 60411;
        if(major==640&&minor==480)return 60414;
        if(major==160&&minor==120)return 60404;
        if(major==1280&&minor==960)return 60403;
        if(major==1632&&minor==1224)return 60405;
        return 60415;
    }
}
