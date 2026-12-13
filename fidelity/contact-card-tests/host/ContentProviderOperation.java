package android.content;

import android.net.Uri;
import java.util.HashMap;
import java.util.Map;

public final class ContentProviderOperation {
    public final String kind;
    public final Uri uri;
    public final Map<String,Object> values=new HashMap<>();
    public final Map<String,Integer> references=new HashMap<>();
    public String selection;
    public String[] args;
    public int count=-1;

    private ContentProviderOperation(String kind,Uri uri){this.kind=kind;this.uri=uri;}
    public static Builder newAssertQuery(Uri uri){return new Builder("assert",uri);}
    public static Builder newInsert(Uri uri){return new Builder("insert",uri);}
    public static Builder newUpdate(Uri uri){return new Builder("update",uri);}
    public static Builder newDelete(Uri uri){return new Builder("delete",uri);}

    public static final class Builder {
        private final ContentProviderOperation op;
        Builder(String kind,Uri uri){op=new ContentProviderOperation(kind,uri);}
        public Builder withSelection(String selection,String[] args){
            op.selection=selection;
            op.args=args;
            return this;
        }
        public Builder withExpectedCount(int count){op.count=count;return this;}
        public Builder withValue(String name,Object value){op.values.put(name,value);return this;}
        public Builder withValueBackReference(String name,int index){op.references.put(name,index);return this;}
        public ContentProviderOperation build(){return op;}
    }
}
