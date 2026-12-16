package com.zsmartcast.bridge;
import java.io.*;
import java.nio.charset.StandardCharsets;

final class CastHttp {
 static final class Request {
  final boolean head;
  final String path,range;
  Request(InputStream in)throws IOException{
   BufferedReader r=new BufferedReader(new InputStreamReader(in,StandardCharsets.US_ASCII));
   String[] fields=line(r).split(" ");
   if(fields.length!=3||!("HEAD".equals(fields[0])||"GET".equals(fields[0])))throw new IOException("Unsupported request");
   head="HEAD".equals(fields[0]);path=fields[1].split("\\?",2)[0];
   String bytes=null;
   for(int i=0;i<64;i++){
    String h=line(r);
    if(h.isEmpty()){range=bytes;return;}
    if(h.regionMatches(true,0,"Range:",0,6))bytes=h.substring(6).trim();
   }
   throw new IOException("Too many headers");
  }
  private static String line(Reader r)throws IOException{
   StringBuilder b=new StringBuilder();
   while(b.length()<4096){
    int c=r.read();if(c<0)throw new EOFException();
    if(c=='\n')return b.toString();
    if(c!='\r')b.append((char)c);
   }
   throw new IOException("Header too long");
  }
 }
 static long[] range(String value,long size){
  if(size<=0)return null;
  if(value==null)return new long[]{0,size-1};
  if(!value.matches("bytes=[0-9]*-[0-9]*"))return null;
  String[] p=value.substring(6).split("-",-1);
  try{
   long first=p[0].isEmpty()?Math.max(0,size-Long.parseLong(p[1])):Long.parseLong(p[0]);
   long last=p[0].isEmpty()||p[1].isEmpty()?size-1:Math.min(size-1,Long.parseLong(p[1]));
   return first<=last?new long[]{first,last}:null;
  }catch(NumberFormatException e){return null;}
 }
 static void send(OutputStream out,InputStream in,long size,String type,String range,boolean head)throws IOException{
  long[] span=range(range,size);
  if(span==null){
   out.write(("HTTP/1.1 416 Range Not Satisfiable\r\nContent-Range: bytes */"+size+"\r\nContent-Length: 0\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));return;
  }
  long left=span[1]-span[0]+1;
  String status=range==null?"200 OK":"206 Partial Content\r\nContent-Range: bytes "+span[0]+"-"+span[1]+"/"+size;
  out.write(("HTTP/1.1 "+status+"\r\nContent-Type: "+type+"\r\nAccept-Ranges: bytes\r\nContent-Length: "+left+"\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
  if(head)return;
  for(long pos=span[0];pos>0;){long n=in.skip(pos);if(n<=0)throw new EOFException();pos-=n;}
  byte[] b=new byte[32768];
  while(left>0){int n=in.read(b,0,(int)Math.min(left,b.length));if(n<0)throw new EOFException();out.write(b,0,n);left-=n;}
 }
}
