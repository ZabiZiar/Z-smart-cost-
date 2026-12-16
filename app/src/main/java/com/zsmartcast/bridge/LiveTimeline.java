package com.zsmartcast.bridge;
import java.io.File;
import java.util.*;

/** Monotonic live HLS timeline. Media files are private to the selected cast. */
final class LiveTimeline {
 static final int TARGET=10, WINDOW=6, RETAIN=24;
 static final class Entry {
  final long seq; final File file; final double seconds; final boolean discontinuity; final long discBefore;
  Entry(long n,File f,double d,boolean cut,long before){seq=n;file=f;seconds=d;discontinuity=cut;discBefore=before;}
 }
 private final ArrayDeque<Entry> entries=new ArrayDeque<>();
 private long next=0, discs=0;
 synchronized void add(File f,double seconds,boolean cut){
  if(!Double.isFinite(seconds)||seconds<=0||Math.round(seconds)>TARGET)throw new IllegalArgumentException("Unsupported segment duration");
  entries.addLast(new Entry(next++,f,seconds,cut,discs));if(cut)discs++;
  while(entries.size()>RETAIN)entries.removeFirst();
 }
 synchronized long edge(){return next;}
 synchronized int size(){return entries.size();}
 synchronized String manifest(){
  List<Entry> all=new ArrayList<>(entries);int from=Math.max(0,all.size()-WINDOW);
  if(all.isEmpty())return "#EXTM3U\n#EXT-X-VERSION:3\n#EXT-X-TARGETDURATION:"+TARGET+"\n#EXT-X-MEDIA-SEQUENCE:0\n";
  Entry first=all.get(from);
  StringBuilder b=new StringBuilder("#EXTM3U\n#EXT-X-VERSION:3\n#EXT-X-TARGETDURATION:"+TARGET+"\n#EXT-X-MEDIA-SEQUENCE:"+first.seq+"\n#EXT-X-DISCONTINUITY-SEQUENCE:"+first.discBefore+"\n");
  for(int n=from;n<all.size();n++){
   Entry e=all.get(n);if(e.discontinuity)b.append("#EXT-X-DISCONTINUITY\n");
   b.append(String.format(Locale.US,"#EXTINF:%.3f,\npart%d.ts\n",e.seconds,e.seq));
  }
  return b.toString();
 }
 synchronized File file(long seq){for(Entry e:entries)if(e.seq==seq)return e.file;return null;}
 synchronized boolean uses(File dir){for(Entry e:entries)if(dir.equals(e.file.getParentFile()))return true;return false;}
}
