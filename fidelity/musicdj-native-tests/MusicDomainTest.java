package dev.k770.nativeui.musicdj;

import java.io.*;
import java.nio.file.*;
import java.util.*;
import java.util.zip.CRC32;
import javax.sound.midi.*;

/** Host tests use the exact five factory resources and the independent JDK SMF decoder. */
public final class MusicDomainTest {
    private static int checks;
    private interface Checked {void run()throws Exception;}
    private static void check(boolean value,String why){checks++;if(!value)throw new AssertionError(why);}
    private static void rejects(Checked task,String why)throws Exception{checks++;try{task.run();}catch(IOException|IllegalArgumentException ex){return;}throw new AssertionError("Accepted "+why);}
    private static byte[] crc(byte[] b){CRC32 c=new CRC32();c.update(b,0,b.length-4);long n=c.getValue();for(int i=0;i<4;i++)b[b.length-1-i]=(byte)(n>>(8*i));return b;}
    private static String key(long tick,int status,byte[] body){return tick+":"+status+":"+Arrays.toString(body);}
    private static Map<String,Integer> channelEvents(MusicMidi.File midi){Map<String,Integer> map=new HashMap<>();for(List<MusicMidi.Event> track:midi.tracks)for(MusicMidi.Event e:track)if(e.status<240)map.merge(key(e.tick,e.status,e.data()),1,Integer::sum);return map;}
    public static void main(String[] args)throws Exception{
        Path assets=Paths.get(args[0]);OriginalMusicPatterns.Source source=path->Files.newInputStream(assets.resolve(path));OriginalMusicPatterns patterns=new OriginalMusicPatterns(source);
        int total=0;MusicComposition all=new MusicComposition();
        for(int lane=0;lane<4;lane++)for(int code=1;code<=32;code++){
            OriginalMusicPatterns.Pattern p=patterns.pattern(lane,code);check(p.section==(code-1)/8&&p.genre==(code-1)%8/2,"source pattern map");check(p.tracks.size()>0&&p.tracks.size()<=5,"subtrack count");total+=p.tracks.size();for(List<MusicMidi.Event> track:p.tracks){check(track.get(track.size()-1).end(),"source EOT");check(track.get(track.size()-1).tick<768,"one-bar original block");}all.place(lane,code-1,code);
            MusicComposition single=new MusicComposition();single.place(lane,0,code);byte[] midi=MusicMidi.export(single,patterns);MusicMidi.File parsed=MusicMidi.parse(midi);check(MusicMidi.composition(parsed).equals(single),"all 128 SEM1 roundtrips");Sequence independent=MidiSystem.getSequence(new ByteArrayInputStream(midi));check(independent.getResolution()==192&&independent.getTickLength()==768,"independent SMF block duration");
            Map<String,Integer> actual=channelEvents(parsed),expected=new HashMap<>();for(List<MusicMidi.Event> track:p.tracks)for(MusicMidi.Event e:track)if(e.status<240)expected.merge(key(e.tick,e.status,e.data()),1,Integer::sum);check(actual.equals(expected),"every source channel event retained");
        }
        check(total==267,"267 exact original bank subtracks");
        byte[] allMidi=MusicMidi.export(all,patterns);check(MusicMidi.composition(MusicMidi.parse(allMidi)).equals(all),"four-track 128-block roundtrip");check(MidiSystem.getSequence(new ByteArrayInputStream(allMidi)).getTickLength()==32*768,"all-bank independent MIDI duration");
        all.tempo(200);check(MusicMidi.composition(MusicMidi.parse(MusicMidi.export(all,patterns))).equals(all),"200 BPM roundtrip");all.tempo(50);check(MusicMidi.composition(MusicMidi.parse(MusicMidi.export(all,patterns))).equals(all),"50 BPM roundtrip");
        byte[] demo=OriginalMusicPatterns.demo(source);MusicMidi.File original=MusicMidi.parse(demo);MusicComposition demoModel=MusicMidi.composition(original);check(demoModel.columns()==11&&demoModel.get(0,0)==4&&demoModel.get(3,1)==3&&demoModel.tempo()==90,"factory SEM1 + original 90 BPM");
        Map<String,Integer> actualDemo=channelEvents(original),rebuilt=channelEvents(MusicMidi.parse(MusicMidi.export(demoModel,patterns)));int originalCount=0,extraCount=0;for(Map.Entry<String,Integer> event:actualDemo.entrySet()){check(rebuilt.getOrDefault(event.getKey(),0)>=event.getValue(),"every factory demo event present in recovered patterns");originalCount+=event.getValue();}for(int v:rebuilt.values())extraCount+=v;check(originalCount==2502&&extraCount-originalCount==85,"disclosed factory demo optional-voice difference");
        MusicComposition edit=new MusicComposition();edit.place(0,0,1);edit.place(0,1,2);edit.place(0,2,3);edit.insert(0,1,25);check(edit.get(0,1)==25&&edit.get(0,2)==2&&edit.get(0,3)==3,"insert shifts and retains following blocks");edit.delete(0,2);check(edit.length(0)==3&&edit.get(0,2)==3,"middle delete shifts remaining blocks");edit.move(0,0,3);check(edit.get(0,0)==25&&edit.get(0,1)==3&&edit.get(0,2)==1,"move preserves distinguishable order");MusicComposition before=edit.copy();edit.move(0,1,1);check(edit.equals(before),"same-position move");edit.place(1,5,4);check(edit.get(1,0)==0&&edit.get(1,5)==4&&edit.get(0,0)==25,"independent lanes and silent holes");MusicComposition copy=edit.copy();copy.insert(0,0,edit.get(0,1));check(edit.length(0)==3&&copy.get(0,0)==3,"copy independent of source");
        rejects(()->edit.place(4,0,1),"fifth lane");rejects(()->edit.insert(0,0,0),"empty copied block");rejects(()->edit.place(0,0,33),"fabricated pattern");rejects(()->edit.tempo(49),"tempo49");rejects(()->edit.tempo(201),"tempo201");
        MusicComposition capacity=new MusicComposition();capacity.place(0,255,1);MusicComposition full=capacity.copy();rejects(()->capacity.insert(0,0,2),"overflow insert");check(capacity.equals(full),"rejected insert atomic");rejects(()->capacity.place(0,256,1),"oversize lane");
        for(String name:new String[]{"A","My melody","Álbum \uD834\uDD1E"}){MusicStore.Entry entry=new MusicStore.Entry(name,edit);check(MusicStore.decode(MusicStore.encode(entry)).composition.equals(edit),"versioned Unicode storage roundtrip");check(MusicStore.decode(MusicStore.encode(entry)).name.equals(name),"exact name roundtrip");}
        byte[] stored=MusicStore.encode(new MusicStore.Entry("My melody",edit));for(int i=0;i<stored.length;i++){final byte[] cut=Arrays.copyOf(stored,i);rejects(()->MusicStore.decode(cut),"truncated saved melody");}byte[] unknown=stored.clone();unknown[5]=2;rejects(()->MusicStore.decode(crc(unknown)),"future storage version");byte[] corrupt=stored.clone();corrupt[9]^=1;rejects(()->MusicStore.decode(corrupt),"checksum mutation");byte[] badUtf=stored.clone();badUtf[8]=(byte)255;rejects(()->MusicStore.decode(crc(badUtf)),"malformed UTF8");byte[] overflow=stored.clone();int rowLength=10+"My melody".length();overflow[rowLength]=127;rejects(()->MusicStore.decode(crc(overflow)),"malformed row count");
        for(String bad:new String[]{"", "../song", "a/b", "a\\b", " melody", "x\n", "\uD800"})rejects(()->new MusicStore.Entry(bad,edit),"illegal name");
        Path dir=Files.createTempDirectory(Paths.get(args[1]),"store-test-");try{
            MusicStore store=new MusicStore(dir.toFile());store.save(new MusicStore.Entry("My melody",edit),false);check(store.list().equals(Collections.singletonList("My melody")),"saved melody listing");check(store.load("My melody").composition.equals(edit),"fresh storage reopen");rejects(()->store.save(new MusicStore.Entry("My melody",copy),false),"collision without replacement");check(store.load("My melody").composition.equals(edit),"collision retains old bytes");store.save(new MusicStore.Entry("My melody",copy),true);check(new MusicStore(dir.toFile()).load("My melody").composition.equals(copy),"atomic replace persists after store reopen");store.delete("My melody");check(store.list().isEmpty(),"named deletion");
        }finally{try(java.util.stream.Stream<Path> paths=Files.walk(dir)){for(Path p:(Iterable<Path>)paths.sorted(Comparator.reverseOrder())::iterator)Files.delete(p);}}
        for(int i=0;i<32;i++){final byte[] shortened=Arrays.copyOf(allMidi,i);rejects(()->MusicMidi.parse(shortened),"truncated MIDI header/chunk");}
        byte[] badChunk=allMidi.clone();badChunk[18]=127;rejects(()->MusicMidi.parse(badChunk),"oversize SEM1 chunk");byte[] badCount=allMidi.clone();badCount[11]=127;rejects(()->MusicMidi.parse(badCount),"track count mismatch");byte[] badId=allMidi.clone();badId[22]=33;rejects(()->MusicMidi.composition(MusicMidi.parse(badId)),"unknown pattern metadata");byte[] badSection=allMidi.clone();badSection[23]=3;rejects(()->MusicMidi.composition(MusicMidi.parse(badSection)),"wrong pattern section");rejects(()->new OriginalMusicPatterns(path->new ByteArrayInputStream(new byte[8])),"changed source bank");
        System.out.println("PASS MusicDJ "+checks+" domain checks; 128 exact source patterns / 267 subtracks, 2502 demo channel events, disclosed 85 optional voice events, SMF independently decoded");
    }
}
