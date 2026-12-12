package dev.k770.nativeui.files;

import dev.k770.nativeui.files.FilesTransfer.Info;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.Comparator;
import java.util.List;
import java.util.Locale;

/** A projection of one complete directory listing. Never used for write or conflict checks. */
final class FolderView {
    static final List<String> SORTS=Arrays.asList("File name","Date","File type","File size");
    private static final Comparator<Info> NAME=Comparator.comparing((Info i)->i.name,String.CASE_INSENSITIVE_ORDER)
            .thenComparing(i->i.name).thenComparing(i->i.identity).thenComparing(i->i.uri);
    final List<Info> entries=new ArrayList<>();
    private List<Info> unfiltered;
    private String anchor;
    int sort;
    String query="";

    static Comparator<Info> order(int sort){
        Comparator<Info> files=NAME;
        if(sort==1)files=Comparator.comparingLong((Info i)->i.modified).reversed().thenComparing(NAME);
        if(sort==2)files=Comparator.comparing(FolderView::type,String.CASE_INSENSITIVE_ORDER).thenComparing(NAME);
        if(sort==3)files=Comparator.comparingLong((Info i)->i.size).reversed().thenComparing(NAME);
        Comparator<Info> byFile=files;
        return (a,b)->a.directory!=b.directory?(a.directory?-1:1):a.directory?NAME.compare(a,b):byFile.compare(a,b);
    }

    private static String type(Info item){
        int dot=item.name.lastIndexOf('.');
        return dot>0&&dot+1<item.name.length()?item.name.substring(dot+1):item.mime;
    }

    void reset(boolean sameFolder){
        entries.clear();
        unfiltered=null;
        if(!sameFolder){query="";anchor=null;}
    }

    /** The worker already sorted the new snapshot. Apply a retained filter only to that snapshot. */
    void loaded(List<Info> rows,boolean destinations){
        for(Info row:rows)if(!destinations||row.directory)entries.add(row);
        if(!destinations&&!query.isEmpty())apply(sort,query,null);
    }

    int apply(int nextSort,String nextQuery,Info selected){
        if(selected!=null)anchor=selected.uri;
        List<Info> source=unfiltered==null?entries:unfiltered;
        if(sort!=nextSort){sort=nextSort;source.sort(order(sort));}
        query=nextQuery;
        if(!query.isEmpty()){
            if(unfiltered==null)unfiltered=new ArrayList<>(entries);
            entries.clear();
            String needle=query.toLowerCase(Locale.ROOT);
            for(Info item:unfiltered)if(item.name.toLowerCase(Locale.ROOT).contains(needle))entries.add(item);
        }else if(unfiltered!=null){
            entries.clear();entries.addAll(unfiltered);unfiltered=null;
        }
        for(int i=0;i<entries.size();i++)if(entries.get(i).uri.equals(anchor))return i;
        return 0;
    }
}
