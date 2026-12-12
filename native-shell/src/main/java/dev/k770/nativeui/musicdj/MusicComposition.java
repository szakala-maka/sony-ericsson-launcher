package dev.k770.nativeui.musicdj;

import java.util.*;

/** Four original MusicDJ lanes. Zero is an empty bar; 1..32 are SEM0 bank indices. */
public final class MusicComposition {
    public static final int TRACKS=4, MIN_TEMPO=50, MAX_TEMPO=200;
    /** Defensive storage/input bound, not a measured firmware capacity. */
    public static final int MAX_COLUMNS=256;
    public static final String[] TRACK_NAMES={"Drums","Basses","Chords","Accents"};
    public static final String[] SECTIONS={"Intro","Verse","Chorus","Break"};
    public static final String[] STYLES={"Groove 1","Groove 2","Salsa 1","Salsa 2","Reggae 1","Reggae 2","Techno 1","Techno 2"};
    private final List<List<Integer>> rows=new ArrayList<>();
    private int tempo=80;
    public MusicComposition(){for(int i=0;i<TRACKS;i++)rows.add(new ArrayList<>());}
    public int tempo(){return tempo;}
    public void tempo(int bpm){if(bpm<MIN_TEMPO||bpm>MAX_TEMPO)throw new IllegalArgumentException("Tempo must be 50 - 200 BPM");tempo=bpm;}
    public int length(int track){lane(track);return rows.get(track).size();}
    public int columns(){int n=0;for(List<Integer> r:rows)n=Math.max(n,r.size());return n;}
    public boolean empty(){for(List<Integer> r:rows)for(int v:r)if(v!=0)return false;return true;}
    public int get(int track,int column){lane(track);column(column);List<Integer> r=rows.get(track);return column<r.size()?r.get(column):0;}
    /** Insert before the cursor, retaining and shifting every following block in this lane. */
    public void insert(int track,int column,int code){lane(track);column(column);code(code,false);List<Integer> r=rows.get(track);if(Math.max(column,r.size())>=MAX_COLUMNS)throw new IllegalArgumentException("Melody is full");while(r.size()<column)r.add(0);r.add(column,code);}
    /** Exact placement for decoded original metadata and empty timeline cells. */
    public void place(int track,int column,int code){lane(track);column(column);code(code,true);List<Integer> r=rows.get(track);while(r.size()<=column)r.add(0);r.set(column,code);}
    public void delete(int track,int column){lane(track);column(column);List<Integer> r=rows.get(track);if(column<r.size())r.remove(column);}
    /** Model operation only: the observed original More menu has no Move command. */
    public void move(int track,int from,int to){lane(track);column(from);column(to);List<Integer> r=rows.get(track);if(from>=r.size())throw new IllegalArgumentException("No source block");if(from==to)return;int v=r.get(from);if(v==0)throw new IllegalArgumentException("No source block");MusicComposition next=copy();next.delete(track,from);next.insert(track,to>from?to-1:to,v);rows.set(track,next.rows.get(track));}
    public MusicComposition copy(){MusicComposition c=new MusicComposition();c.tempo=tempo;for(int t=0;t<TRACKS;t++)c.rows.get(t).addAll(rows.get(t));return c;}
    static void lane(int t){if(t<0||t>=TRACKS)throw new IllegalArgumentException("Invalid track");}
    static void column(int c){if(c<0||c>=MAX_COLUMNS)throw new IllegalArgumentException("Invalid bar");}
    static void code(int c,boolean empty){if(c<(empty?0:1)||c>32)throw new IllegalArgumentException("Invalid original pattern");}
    @Override public boolean equals(Object other){return other instanceof MusicComposition&&tempo==((MusicComposition)other).tempo&&rows.equals(((MusicComposition)other).rows);}
    @Override public int hashCode(){return rows.hashCode()*31+tempo;}
}
