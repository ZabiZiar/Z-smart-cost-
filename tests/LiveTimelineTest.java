package com.zsmartcast.bridge;
import java.io.File;
public final class LiveTimelineTest {
 private static void check(boolean v){if(!v)throw new AssertionError();}
 public static void main(String[] args){
  LiveTimeline t=new LiveTimeline();File f=new File("one/clip.ts");
  for(int i=0;i<40;i++)t.add(f,2,i%3==0);
  String m=t.manifest();
  check(m.contains("#EXT-X-MEDIA-SEQUENCE:34\n"));
  check(m.contains("#EXT-X-DISCONTINUITY-SEQUENCE:12\n"));
  check(m.contains("part39.ts"));check(!m.contains("#EXT-X-ENDLIST"));
  check(t.file(0)==null&&t.file(39).equals(f)&&t.uses(f.getParentFile()));
  check(m.split("#EXTINF:",-1).length==7);
  try{t.add(f,20,false);throw new AssertionError();}catch(IllegalArgumentException expected){}
  System.out.println("Live timeline tests passed");
 }
}
