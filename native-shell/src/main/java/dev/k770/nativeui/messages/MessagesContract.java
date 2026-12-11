package dev.k770.nativeui.messages;

import android.content.Context;
import android.content.Intent;
import android.net.Uri;
import android.os.Bundle;

public final class MessagesContract {
    public static final String OPEN_APP="dev.k770.OPEN_APP";
    public static final String ENTRY="entry_id", ARGUMENTS="arguments";
    public static final String MESSAGE_ID="message_id", THREAD_ID="thread_id", ADDRESS="address", BODY="body";
    private MessagesContract(){}
    public static Intent launch(Context context,String entry,Bundle args) {
        return new Intent(OPEN_APP).setClassName(context,"dev.k770.nativeui.NativeLauncherActivity")
                .putExtra(ENTRY,entry).putExtra(ARGUMENTS,args)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK|Intent.FLAG_ACTIVITY_SINGLE_TOP|Intent.FLAG_ACTIVITY_CLEAR_TOP);
    }
    /** External SMS intents only prefill an editor. The app always requires an explicit Send. */
    public static Bundle composeArguments(Intent intent) {
        Bundle b=new Bundle();
        if(intent==null)return b;
        Uri uri=intent.getData();
        if(uri!=null){String scheme=uri.getScheme();if("sms".equals(scheme)||"smsto".equals(scheme)||"mms".equals(scheme)||"mmsto".equals(scheme)){
            String s=uri.getSchemeSpecificPart();int question=s==null?-1:s.indexOf('?');
            if(question>=0)s=s.substring(0,question);
            b.putString(ADDRESS,s==null?"":s.length()>64?s.substring(0,64):s);
            // URI body is permitted as untrusted editor content, never as a send command.
            String query=uri.getEncodedQuery();
            if(query==null&&question>=0)query=uri.getSchemeSpecificPart().substring(question+1);
            if(query!=null)for(String item:query.split("&")){int eq=item.indexOf('=');if(eq>=0&&"body".equals(Uri.decode(item.substring(0,eq))))b.putString(BODY,Uri.decode(item.substring(eq+1)));}
        }}
        String body=intent.getStringExtra("sms_body");
        if(body==null)body=intent.getStringExtra(Intent.EXTRA_TEXT);
        if(body!=null)b.putString(BODY,body.length()>4000?body.substring(0,4000):body);
        String content=b.getString(BODY);if(content!=null&&content.length()>4000)b.putString(BODY,content.substring(0,4000));
        return b;
    }
}
