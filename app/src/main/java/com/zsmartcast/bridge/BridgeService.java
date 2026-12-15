package com.zsmartcast.bridge;
import android.app.*;
import android.content.*;
import android.os.IBinder;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import java.util.concurrent.*;
public class BridgeService extends Service {
 static volatile String status="Stopped",url="";static volatile boolean ready=false;
 private volatile boolean running=false;private volatile Process proc;private volatile ServerSocket server;private ExecutorService clients;private Thread worker;
 @Override public IBinder onBind(Intent i){return null;}
 @Override public int onStartCommand(Intent i,int flags,int id){
  if(i==null||"STOP".equals(i.getAction())){stopSelf();return START_NOT_STICKY;}
  NotificationManager nm=getSystemService(NotificationManager.class);nm.createNotificationChannel(new NotificationChannel("cast","Local cast",NotificationManager.IMPORTANCE_LOW));
  PendingIntent stop=PendingIntent.getService(this,1,new Intent(this,BridgeService.class).setAction("STOP"),PendingIntent.FLAG_IMMUTABLE);
  startForeground(42,new Notification.Builder(this,"cast").setSmallIcon(android.R.drawable.ic_media_play).setContentTitle("Z Smart Cast is sharing on LAN").setContentText("Stop when finished").addAction(new Notification.Action.Builder(android.R.drawable.ic_menu_close_clear_cancel,"Stop",stop).build()).setOngoing(true).build());
  if(running)return START_NOT_STICKY;
  running=true;ready=false;status="Starting bridge...";url="";
  final String src=i.getStringExtra("source");final boolean audio=i.getBooleanExtra("audio",true);
  final android.net.Uri video=i.getData();worker=new Thread(()->runBridge(src,audio,video),"cast-worker");worker.start();return START_NOT_STICKY;
 }
 private void runBridge(String src,boolean audio,android.net.Uri video){
  File dir=null;
  try{
   URI uri=new URI(src);InetAddress ip=InetAddress.getByName(uri.getHost());
   if(!ip.isSiteLocalAddress()||NetworkInterface.getByInetAddress(ip)==null)throw new IOException("Wi-Fi IP changed; use current ScreenStream address");
   dir=new File(getCacheDir(),"hls-"+System.nanoTime());if(!dir.mkdirs())throw new IOException("Cannot create HLS folder");
   File bin=new File(getApplicationInfo().nativeLibraryDir,"libffmpeg_exec.so");if(!bin.canExecute())throw new IOException("FFmpeg binary missing or not executable");
   if(!running)return;
   ServerSocket s=new ServerSocket();s.setReuseAddress(true);s.bind(new InetSocketAddress(ip,8090));server=s;
   clients=new ThreadPoolExecutor(2,4,10,TimeUnit.SECONDS,new ArrayBlockingQueue<>(12));
   final File served=dir;new Thread(()->{while(running){try{Socket c=s.accept();try{clients.execute(()->serve(c,served));}catch(RejectedExecutionException ex){c.close();}}catch(IOException ex){break;}}},"hls-http").start();
   url="http://"+ip.getHostAddress()+":8090/screen.m3u8";
   List<String> args=new ArrayList<>(Arrays.asList(bin.getAbsolutePath(),"-hide_banner","-loglevel","warning","-nostdin","-y"));
   File input=null;
   if(video==null)Collections.addAll(args,"-rtsp_transport","tcp","-i",src);
   else{
    status="Preparing selected local video...";
    if(!"content".equals(video.getScheme()))throw new IOException("Choose a local video using the Android picker");
    android.media.MediaExtractor extractor=new android.media.MediaExtractor();
    boolean compatible=false;
    try{extractor.setDataSource(this,video,null);for(int n=0;n<extractor.getTrackCount();n++){String mime=extractor.getTrackFormat(n).getString(android.media.MediaFormat.KEY_MIME);if("video/avc".equals(mime))compatible=true;else if(mime!=null&&mime.startsWith("video/"))throw new IOException("Direct mode requires H.264 video");}}finally{extractor.release();}
    if(!compatible)throw new IOException("Direct mode requires H.264 video");
    input=new File(dir,"input.video");
    long max=Math.min(1024L*1024*1024,Math.max(0L,(dir.getUsableSpace()-128L*1024*1024)/3));
    try(InputStream in=getContentResolver().openInputStream(video);OutputStream out=new FileOutputStream(input)){
     if(in==null)throw new IOException("Cannot open selected video");
     byte[] buffer=new byte[65536];long total=0;int count;
     while(running&&(count=in.read(buffer))!=-1){total+=count;if(total>max)throw new IOException("Video too large or insufficient storage (max 1 GB in this beta)");out.write(buffer,0,count);}
    }
    if(!running)return;
    Collections.addAll(args,"-i",input.getAbsolutePath());
   }
   Collections.addAll(args,"-map","0:v:0","-c:v","copy");
   if(audio)Collections.addAll(args,"-map","0:a:0?","-c:a","aac","-b:a",video==null?"96k":"192k");else args.add("-an");
   Collections.addAll(args,"-f","hls","-hls_time","2");
   if(video==null)Collections.addAll(args,"-hls_list_size","5","-hls_delete_threshold","2","-hls_flags","delete_segments+temp_file");
   else Collections.addAll(args,"-hls_playlist_type","vod","-hls_flags","temp_file");
   Collections.addAll(args,"-hls_segment_filename","seg%06d.ts","screen.m3u8");
   if(!running)return;
   proc=new ProcessBuilder(args).directory(dir).redirectErrorStream(true).start();
   if(!running){proc.destroy();return;}
   final Process p=proc;final StringBuilder errors=new StringBuilder();new Thread(()->{try(BufferedReader b=new BufferedReader(new InputStreamReader(p.getInputStream()))){String line;while((line=b.readLine())!=null){synchronized(errors){errors.append(line).append('\n');if(errors.length()>1500)errors.delete(0,errors.length()-1500);}}}catch(IOException ignored){}},"ffmpeg-log").start();
   status=video==null?"Waiting for HLS segments (keep ScreenStream running)...":"Preparing video and AAC audio for TV...";File manifest=new File(dir,"screen.m3u8");
   while(running&&p.isAlive()){if(video==null&&manifest.isFile()&&manifest.length()>0){ready=true;status="HLS ready — test in VLC, then import M3U on TV.";}Thread.sleep(500);}
   if(running&&video!=null&&p.exitValue()==0&&manifest.isFile()&&manifest.length()>0){
    if(input!=null)input.delete();ready=true;status="Video ready — play Z Smart Cast on TV from beginning.";
    while(running)Thread.sleep(500);
    return;
   }
   if(running){String log;synchronized(errors){log=errors.toString();}throw new IOException("FFmpeg stopped. "+log);}
  }catch(Exception e){if(running)status="Error: "+e.getMessage();}
  finally{running=false;ready=false;url="";closeResources();if(dir!=null){File[] fs=dir.listFiles();if(fs!=null)for(File f:fs)f.delete();dir.delete();}stopSelf();}
 }
 private static void serve(Socket socket,File dir){
  try(Socket c=socket){c.setSoTimeout(5000);BufferedReader r=new BufferedReader(new InputStreamReader(c.getInputStream(),StandardCharsets.US_ASCII));String line=r.readLine();if(line==null)return;String[] parts=line.split(" ");if(parts.length<2)return;boolean head=parts[0].equals("HEAD");if(!head&&!parts[0].equals("GET"))return;
   String path=parts[1].split("\\?",2)[0];String name=path.startsWith("/")?path.substring(1):"";File f=new File(dir,name);boolean valid=name.equals("screen.m3u8")||name.matches("seg[0-9]{6,}\\.ts");byte[] data;
   try{if(!valid||!f.isFile())throw new IOException();data=Files.readAllBytes(f.toPath());}catch(IOException e){byte[] msg="Not ready".getBytes(StandardCharsets.US_ASCII);c.getOutputStream().write(("HTTP/1.1 404 Not Found\r\nContent-Length: "+msg.length+"\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));if(!head)c.getOutputStream().write(msg);return;}
   String type=name.endsWith(".m3u8")?"application/vnd.apple.mpegurl":"video/mp2t";OutputStream o=c.getOutputStream();o.write(("HTTP/1.1 200 OK\r\nContent-Type: "+type+"\r\nContent-Length: "+data.length+"\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));if(!head)o.write(data);o.flush();
  }catch(IOException ignored){}
 }
 private void closeResources(){Process p=proc;if(p!=null){p.destroy();proc=null;}ServerSocket s=server;if(s!=null)try{s.close();}catch(IOException ignored){}if(clients!=null)clients.shutdownNow();}
 @Override public void onDestroy(){boolean was=running;running=false;ready=false;url="";closeResources();if(worker!=null)worker.interrupt();if(was)status="Stopped";stopForeground(STOP_FOREGROUND_REMOVE);super.onDestroy();}
}
