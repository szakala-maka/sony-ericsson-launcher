package dev.k770.nativeui.files;

import java.nio.file.*;
import java.util.*;
import dev.k770.nativeui.OriginalLanguage;

/** Records which visible actions actually exist in the original language, without invented IDs. */
public final class FilesLabelsTest {
    public static void main(String[] args) throws Exception {
        OriginalLanguage language=OriginalLanguage.parse(Files.readAllBytes(Paths.get(args[0])));
        int[] slots={1423,1094,1093,1097,1095,1390,2558};
        String[] expected={"Sort by","File name","Date","File type","File size","Search","No matches"};
        for(int i=0;i<slots.length;i++)if(!expected[i].equals(language.slot(slots[i]).text))
            throw new AssertionError("Unexpected original English slot "+slots[i]);
        Map<String,Integer> ids=new HashMap<>();
        for(int i=0;i<language.resourceCount();i++){String text=language.slot(i).text;if(!ids.containsKey(text))ids.put(text,i);}
        String[] actions={"File manager","Open","New file","New folder","Rename","Delete","Copy","Cut","Paste","Send","Details","Refresh","Choose folder",
                "More","Select","Back","Cancel","Save","OK","Yes","No","Continue","Edit","View","Add","Manage file","Move","Use as","Wallpaper","Copy to:","Move to:",
                "All files","Phone memory","Phone","Memory Stick","Delete file?","Delete folder?","New folder","Pictures","Camera album","All files access","Storage locations","Saved folder"};
        for(String action:new String[]{"Landscape","Slide show","Stop","View mode","Thumbnails","List","Information","Screen saver","Start-up screen"}){
            System.out.println((ids.containsKey(action)?"ORIGINAL "+ids.get(action):"ADAPTATION")+"\t"+action);
            if(!"Thumbnails".equals(action)&&!ids.containsKey(action))throw new AssertionError("Missing picture action: "+action);
        }
        for(String action:actions)System.out.println((ids.containsKey(action)?"ORIGINAL "+ids.get(action):"ADAPTATION")+"\t"+action);
        for(String required:new String[]{"File manager","Open","More","Select","Back","Copy","Delete","Send","Cancel","View","Add","Manage file","Move","Use as","Wallpaper","Copy to:","Move to:","Delete file?","Delete folder?"})
            if(!ids.containsKey(required))throw new AssertionError("Required original file label unavailable: "+required);
        System.out.println("PASS original file-label provenance checked against firmware LNG");
    }
}
