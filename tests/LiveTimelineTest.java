package com.zsmartcast.bridge;
import java.io.File;
public final class LiveTimelineTest {
 private static void check(boolean v){if(!v)throw new AssertionError();}
 public static void main(String[] args)throws Exception{
  LiveTimeline t=new LiveTimeline();File f=new File("one/clip.ts");
  for(int i=0;i<40;i++)t.add(f,2,i%3==0);
  String m=t.manifest();
  check(m.contains("#EXT-X-MEDIA-SEQUENCE:34\n"));
  check(m.contains("#EXT-X-DISCONTINUITY-SEQUENCE:12\n"));
  check(m.contains("part39.ts"));check(!m.contains("#EXT-X-ENDLIST"));
  check(t.file(0)==null&&t.file(39).equals(f)&&t.uses(f.getParentFile()));
  check(m.split("#EXTINF:",-1).length==7);
  try{t.add(f,20,false);throw new AssertionError();}catch(IllegalArgumentException expected){}
  check(t.edge()==40);
  check(CastHttp.range("bytes=-2",10)[0]==8);
  check(CastHttp.range("bytes=10-",10)==null);
  check(CastHttp.range("bytes=4-3",10)==null);
  check(CastHttp.range("bytes=4-45",10)[1]==9);
  check(CastHttp.range("bytes=0-1,4-6",10)==null);
  CastHttp.Request q=new CastHttp.Request(new java.io.ByteArrayInputStream("GET /file?x HTTP/1.1\r\nrange: bytes=1-2\r\n\r\n".getBytes()));
  check(q.path.equals("/file")&&!q.head);
  java.io.ByteArrayOutputStream out=new java.io.ByteArrayOutputStream();
  CastHttp.send(out,new java.io.ByteArrayInputStream("abcd".getBytes()),4,"video/mp4",q.range,false);
  check(out.toString().contains("206 Partial Content")&&out.toString().endsWith("\r\n\r\nbc"));
  System.out.println("Live timeline tests passed");
 }
}
