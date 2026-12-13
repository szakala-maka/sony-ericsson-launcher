package dev.k770.nativeui.media;

import java.io.*;
import java.util.*;

/** Host-only persistence contracts. No Android classes, audio, providers, or service starts. */
public final class PlaylistModelTest {
    private static int checks;
    private static void check(boolean value){checks++;if(!value)throw new AssertionError("Playlist/restore contract failed at check "+checks);}
    private static void equal(Object expected,Object actual){checks++;if(!Objects.equals(expected,actual))throw new AssertionError("Expected "+expected+", got "+actual+" at check "+checks);}
    private static void invalid(Runnable action){boolean rejected=false;try{action.run();}catch(IllegalArgumentException expected){rejected=true;}check(rejected);}
    private static TrackRef track(int id,String title){return new TrackRef("content://media/external/audio/media/"+id,title,"Artist","Album",12000);}
    private static String raw(int magic,int version,int count)throws IOException{ByteArrayOutputStream bytes=new ByteArrayOutputStream();DataOutputStream out=new DataOutputStream(bytes);out.writeInt(magic);out.writeInt(version);if(magic==0x53504c31){out.writeUTF("");out.writeInt(count);}else{out.writeInt(0);out.writeInt(0);out.writeBoolean(false);out.writeInt(0);out.writeInt(count);}return Base64.getEncoder().encodeToString(bytes.toByteArray());}
    public static void main(String[] args)throws Exception{
        PlaylistModel model=new PlaylistModel();equal(0,model.playlists().size());check(!model.malformed);
        String commute=model.create("Commute"),evening=model.create(" Evening ");check(!commute.equals(evening));equal("Evening",model.get(evening).name);
        TrackRef a=track(1,"Zulu"),b=track(2,"Alpha"),c=track(3,"Middle");
        check(model.add(commute,a));check(model.add(commute,b));check(!model.add(commute,a));check(model.add(evening,c));equal(2,model.get(commute).tracks.size());equal(1,model.get(evening).tracks.size());
        invalid(()->model.create("commute"));invalid(()->model.create("  "));invalid(()->model.rename(evening,"COMMUTE"));invalid(()->model.rename(commute,"bad\nname"));
        model.rename(commute,"Morning");equal("Morning",model.get(commute).name);equal("Evening",model.get(evening).name);
        model.move(commute,1,0);equal(b.uri,model.get(commute).tracks.get(0).uri);equal(a.uri,model.get(commute).tracks.get(1).uri);
        model.move(commute,0,1);equal(a.uri,model.get(commute).tracks.get(0).uri);model.move(commute,0,-1);equal(a.uri,model.get(commute).tracks.get(0).uri);
        model.sortByTitle(commute);equal(b.uri,model.get(commute).tracks.get(0).uri);model.select(commute);
        PlaylistModel sorted=new PlaylistModel();String sorting=sorted.create("Sort");TrackRef artistZ=new TrackRef("content://media/internal/audio/media/90","A","Zulu","Album",0),artistA=new TrackRef("content://media/internal/audio/media/91","Z","Alpha","Album",0);sorted.add(sorting,artistZ);sorted.add(sorting,artistA);sorted.sortByArtist(sorting);equal(artistA.uri,sorted.get(sorting).tracks.get(0).uri);sorted.sortByTitle(sorting);equal(artistZ.uri,sorted.get(sorting).tracks.get(0).uri);
        PlaylistModel reopened=PlaylistModel.decode(model.encode());check(!reopened.malformed);equal(commute,reopened.selected());equal("Morning",reopened.get(commute).name);equal(b.uri,reopened.get(commute).tracks.get(0).uri);equal(c.uri,reopened.get(evening).tracks.get(0).uri);
        // Existing snapshots are immutable and another named playlist never shares a mutable list.
        PlaylistModel.Playlist old=reopened.get(commute);reopened.remove(commute,0);equal(2,old.tracks.size());equal(a.uri,reopened.get(commute).tracks.get(0).uri);equal(c.uri,reopened.get(evening).tracks.get(0).uri);
        boolean immutable=false;try{old.tracks.clear();}catch(UnsupportedOperationException expected){immutable=true;}check(immutable);
        check(!reopened.delete(evening,false));check(reopened.get(evening)!=null);check(reopened.delete(evening,true));check(reopened.get(evening)==null);check(reopened.get(commute)!=null);
        check(reopened.delete(commute,true));equal("",reopened.selected());equal(0,PlaylistModel.decode(reopened.encode()).playlists().size());

        TrackRef otherVolume=new TrackRef("content://media/external_primary/audio/media/1","same ID","","",1);
        TrackRef own=new TrackRef("file:///data/user/0/dev.k770.nativeui/files/recordings/own.m4a","Own","","",100);
        model.add(evening,a);model.add(evening,otherVolume);model.add(evening,own);PlaylistModel identities=PlaylistModel.decode(model.encode());equal(otherVolume.uri,identities.get(evening).tracks.get(2).uri);equal(own.uri,identities.get(evening).tracks.get(3).uri);
        for(String bad:new String[]{"https://example.test/a.mp3","content://evil/external/audio/media/1","content://media@evil/external/audio/media/1","content://media/external/video/media/1","content://media/external/audio/media/1?redirect=x","content://media/external/audio/media/1#fragment","content://media/external/audio/media/../1","content://media/external/audio/media/%31","file://evil/audio.m4a"})invalid(()->new TrackRef(bad,"bad","","",0));
        check(TrackRef.supported("content://media/ABCD-1234/audio/media/77"));
        for(String suffix:new String[]{"wonderful","climb_message","drops_message"}){
            String uri=TrackRef.STOCK+suffix;
            TrackRef tone=new TrackRef(uri,"Stock","","",100);
            PlaybackSnapshot snapshot=new PlaybackSnapshot(java.util.Collections.singletonList(tone),0,0,false,0);
            equal(uri,PlaybackSnapshot.decode(snapshot.encode()).tracks.get(0).uri);
        }
        for(String suffix:new String[]{"wonderful/..","wonderful#foo","wonderful?foo","other","%77onderful","wonderful.m4a"})
            check(!TrackRef.supported(TrackRef.STOCK+suffix));
        check(!TrackRef.supported("android.resource://other.package/raw/alarm_wonderful"));

        PlaybackSnapshot saved=new PlaybackSnapshot(Arrays.asList(a,b,c,own),1,5400,true,PlaybackOrder.REPEAT_ONE);
        PlaybackSnapshot queue=PlaybackSnapshot.decode(saved.encode());equal(1,queue.index);equal(5400,queue.position);check(queue.shuffle);equal(PlaybackOrder.REPEAT_ONE,queue.repeat);equal(own.uri,queue.tracks.get(3).uri);check(!queue.shouldAutoPlay());
        List<String> visited=new ArrayList<>();PlaybackSnapshot resolved=queue.resolve(t->{visited.add(t.uri);return t.uri.equals(a.uri)?null:t;});
        equal(4,visited.size());equal(1,resolved.missing);equal(0,resolved.index);equal(b.uri,resolved.tracks.get(resolved.index).uri);equal(5400,resolved.position);check(!resolved.shouldAutoPlay());
        PlaybackSnapshot vanished=queue.resolve(t->t.uri.equals(b.uri)?null:t);equal(c.uri,vanished.tracks.get(vanished.index).uri);equal(0,vanished.position);check(!vanished.shouldAutoPlay());
        PlaybackSnapshot allGone=queue.resolve(t->null);equal(4,allGone.missing);equal(-1,allGone.index);equal(0,allGone.position);check(!allGone.shouldAutoPlay());
        PlaybackSnapshot redirected=queue.resolve(t->otherVolume);equal(4,redirected.missing);equal(-1,redirected.index);check(!redirected.shouldAutoPlay());
        PlaybackSnapshot lastGone=new PlaybackSnapshot(Arrays.asList(a,b,c),2,999,false,0).resolve(t->t==c?null:t);equal(1,lastGone.index);equal(0,lastGone.position);
        PlaybackSnapshot clamped=new PlaybackSnapshot(Arrays.asList(a,b),999,-1,false,99);equal(1,clamped.index);equal(0,clamped.position);equal(0,clamped.repeat);check(!clamped.shouldAutoPlay());
        PlaybackOrder order=new PlaybackOrder(new Random(5));order.restore(queue.tracks.size(),queue.index,queue.shuffle,queue.repeat);equal(queue.index,order.current());check(order.shuffle());equal(queue.repeat,order.repeat());equal(queue.index,order.next(true));check(order.next(false)!=queue.index);
        // Fresh process reconstruction preserves queues/settings; no play intent exists in its format.
        for(int i=0;i<100;i++){queue=PlaybackSnapshot.decode(queue.encode());check(!queue.shouldAutoPlay());equal(b.uri,queue.tracks.get(queue.index).uri);equal(5400,queue.position);check(queue.shuffle);equal(2,queue.repeat);}

        for(String bad:new String[]{"!","not-base64",raw(0x53504c31,99,0),raw(0x53504c31,1,-1),raw(0x53504c31,1,1000),raw(0x53504c31,1,1)}){PlaylistModel broken=PlaylistModel.decode(bad);check(broken.malformed);equal(0,broken.playlists().size());}
        for(String bad:new String[]{"!",raw(0x53515131,99,0),raw(0x53515131,1,-1),raw(0x53515131,1,2001),raw(0x53515131,1,1)}){PlaybackSnapshot broken=PlaybackSnapshot.decode(bad);check(broken.malformed);equal(-1,broken.index);check(!broken.shouldAutoPlay());}
        byte[] listBytes=Base64.getDecoder().decode(model.encode()),queueBytes=Base64.getDecoder().decode(saved.encode());
        for(int i=0;i<listBytes.length;i++){PlaylistModel broken=PlaylistModel.decode(Base64.getEncoder().encodeToString(Arrays.copyOf(listBytes,i)));if(i>0)check(broken.malformed);equal(0,broken.playlists().size());}
        for(int i=0;i<queueBytes.length;i++){PlaybackSnapshot broken=PlaybackSnapshot.decode(Base64.getEncoder().encodeToString(Arrays.copyOf(queueBytes,i)));if(i>0)check(broken.malformed);check(!broken.shouldAutoPlay());equal(-1,broken.index);}
        check(PlaylistModel.decode(Base64.getEncoder().encodeToString(Arrays.copyOf(listBytes,listBytes.length+1))).malformed);check(PlaybackSnapshot.decode(Base64.getEncoder().encodeToString(Arrays.copyOf(queueBytes,queueBytes.length+1))).malformed);
        String tag=String.join("",java.util.Collections.nCopies(512,"\u754c"));
        List<TrackRef> heavy=new ArrayList<>();
        for(int i=1;i<=2000;i++)heavy.add(new TrackRef("content://media/external/audio/media/"+i,tag,tag,tag,i));
        String encoded=new PlaybackSnapshot(heavy,1999,500,true,0).encode();
        check(encoded.length()<3*1024*1024);
        PlaybackSnapshot compact=PlaybackSnapshot.decode(encoded);
        check(!compact.malformed);equal(1999,compact.index);equal(500,compact.position);
        for(int i=0;i<2000;i++){
            equal(heavy.get(i).uri,compact.tracks.get(i).uri);
            check(!compact.tracks.get(i).title.isEmpty()&&tag.startsWith(compact.tracks.get(i).title));
        }
        // Removed library items stay in named playlists for explicit removal, while a resolved queue drops them.
        equal(4,PlaylistModel.decode(model.encode()).get(evening).tracks.size());equal(3,resolved.tracks.size());
        Random random=new Random(770);List<String> expected=new ArrayList<>();PlaylistModel many=new PlaylistModel();String id=many.create("Order stress");for(int i=0;i<100;i++){TrackRef t=track(100+i,"T"+i);many.add(id,t);expected.add(t.uri);}
        for(int i=0;i<500;i++){int from=random.nextInt(100),to=random.nextInt(100);many.move(id,from,to);expected.add(to,expected.remove(from));many=PlaylistModel.decode(many.encode());check(!many.malformed);for(int j=0;j<100;j++)equal(expected.get(j),many.get(id).tracks.get(j).uri);}
        System.out.println("PlaylistModelTest passed: "+checks+" checks (host model only; Android lifecycle/provider validation remains separate)");
    }
}
