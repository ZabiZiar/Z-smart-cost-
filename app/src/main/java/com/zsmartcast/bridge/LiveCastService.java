package com.zsmartcast.bridge;
import android.app.*;
import android.content.*;
import android.database.Cursor;
import android.net.*;
import android.os.IBinder;
import android.provider.OpenableColumns;
import java.io.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.util.*;
import java.util.concurrent.*;

/** One stable LAN-only live channel. Explicit start/stop; no cloud or remote discovery. */
public class LiveCastService extends Service {
 static volatile String status="Channel stopped",url="",media="No video selected";
 static volatile boolean active=false,ready=false,paused=false,hasMedia=false;
 static volatile int queueSize=0,queuePosition=0;
 private volatile boolean running=false;
 private volatile ServerSocket server;
 private volatile Process converter;
 private volatile Thread publisher;
 private ExecutorService prep,clients;
 private File root,idle;
 private String prefix;
 private final LiveTimeline timeline=new LiveTimeline();
 private final ArrayList<Uri> queue=new ArrayList<>();
 private final ArrayList<File> retired=new ArrayList<>();
 private int index=0,part=0,epoch=0;
 private List<Segment> current=null;
 private File currentDir;
 private boolean preparing=false,hold=false,cut=true;
 private static final class Segment {
  final File file;final double seconds;
  Segment(File f,double d){file=f;seconds=d;}
 }
 @Override public IBinder onBind(Intent i){return null;}
 static InetAddress wifiAddress(Context c){
  ConnectivityManager cm=(ConnectivityManager)c.getSystemService(CONNECTIVITY_SERVICE);
  if(cm==null)return null;
  for(Network net:cm.getAllNetworks()){
   NetworkCapabilities caps=cm.getNetworkCapabilities(net);
   if(caps==null||!caps.hasTransport(NetworkCapabilities.TRANSPORT_WIFI))continue;
   LinkProperties lp=cm.getLinkProperties(net);if(lp==null)continue;
   for(LinkAddress a:lp.getLinkAddresses()){
    InetAddress ip=a.getAddress();
    if(ip instanceof Inet4Address&&ip.isSiteLocalAddress()&&!ip.isLoopbackAddress())return ip;
   }
  }
  return null;
 }
 private void notification(){
  NotificationManager nm=getSystemService(NotificationManager.class);
  nm.createNotificationChannel(new NotificationChannel("livecast","Z Smart Cast Live",NotificationManager.IMPORTANCE_LOW));
  PendingIntent open=PendingIntent.getActivity(this,21,new Intent(this,LiveCastActivity.class),PendingIntent.FLAG_IMMUTABLE|PendingIntent.FLAG_UPDATE_CURRENT);
  PendingIntent stop=PendingIntent.getService(this,22,new Intent(this,LiveCastService.class).setAction("STOP"),PendingIntent.FLAG_IMMUTABLE);
  startForeground(43,new Notification.Builder(this,"livecast").setSmallIcon(android.R.drawable.ic_media_play)
   .setContentTitle("Z Smart Cast Live").setContentText("Private Wi-Fi channel is active").setContentIntent(open)
   .addAction(new Notification.Action.Builder(android.R.drawable.ic_menu_close_clear_cancel,"Stop sharing",stop).build()).setOngoing(true).build());
 }
 @Override public int onStartCommand(Intent intent,int flags,int id){
  if(intent==null||"STOP".equals(intent.getAction())){stopSelf();return START_NOT_STICKY;}
  notification();
  if(!running){
   InetAddress ip=wifiAddress(this);
   if(ip==null){status="Connect this phone to your private Wi-Fi first.";stopSelf();return START_NOT_STICKY;}
   try{startChannel(ip);}catch(Exception e){status="Cannot start: "+e.getMessage();stopSelf();return START_NOT_STICKY;}
  }
  String action=intent.getAction();
  synchronized(this){
   if("QUEUE".equals(action)){
    ArrayList<Uri> list=intent.getParcelableArrayListExtra("videos");
    if(list!=null&&!list.isEmpty()){queue.clear();queue.addAll(list);queueSize=queue.size();select(0);}
   }else if("NEXT".equals(action)&&!queue.isEmpty())select((index+1)%queue.size());
   else if("PREVIOUS".equals(action)&&!queue.isEmpty())select((index+queue.size()-1)%queue.size());
   else if("REPLAY".equals(action)&&!queue.isEmpty())select(index);
   else if("TOGGLE".equals(action)){
    if(current!=null||preparing){hold=!hold;paused=hold;cut=true;status=hold?"Paused — TV buffer may continue briefly":preparing?"Preparing video...":"Playing — allow TV buffer delay";}
    else if(!queue.isEmpty())select(index);
   }
  }
  return START_NOT_STICKY;
 }
 private void startChannel(InetAddress ip)throws Exception{
  root=new File(getCacheDir(),"live-"+UUID.randomUUID());if(!root.mkdirs())throw new IOException("Cannot create cache");
  idle=new File(root,"idle.ts");
  try(InputStream in=getAssets().open("idle.ts");OutputStream out=new FileOutputStream(idle)){byte[] b=new byte[8192];int n;while((n=in.read(b))!=-1)out.write(b,0,n);}
  String token=getSharedPreferences("live",MODE_PRIVATE).getString("token",null);
  if(token==null){token=UUID.randomUUID().toString().replace("-","");getSharedPreferences("live",MODE_PRIVATE).edit().putString("token",token).apply();}
  prefix="/cast/"+token+"/";
  url="http://"+ip.getHostAddress()+":8091"+prefix+"live.m3u8";
  prep=Executors.newSingleThreadExecutor();
  clients=new ThreadPoolExecutor(2,4,15,TimeUnit.SECONDS,new ArrayBlockingQueue<>(16));
  ready=false;paused=false;hasMedia=false;active=running=true;queueSize=queuePosition=0;
  status="Starting private live channel...";media="No video selected";
  publisher=new Thread(()->publish(ip),"live-publisher");publisher.start();
 }
 private void publish(InetAddress ip){
  try{
   ServerSocket s=new ServerSocket();s.setReuseAddress(true);s.bind(new InetSocketAddress(ip,8091));server=s;
   if(!running){s.close();return;}
   new Thread(()->{while(running){try{Socket c=s.accept();try{clients.execute(()->serve(c));}catch(RejectedExecutionException e){c.close();}}catch(IOException e){break;}}},"live-http").start();
   while(running){
    Segment next;boolean discontinuity;
    synchronized(this){
     if(current!=null&&!hold&&part<current.size()){
      next=current.get(part++);discontinuity=cut;cut=false;
     }else{
      if(current!=null&&!hold&&part>=current.size()){
       retireCurrent();
       if(index+1<queue.size())select(index+1);
       else{hasMedia=false;status="Playlist finished — select another video or Replay";}
      }
      next=new Segment(idle,2.0);discontinuity=true;cut=true;
     }
     timeline.add(next.file,next.seconds,discontinuity);
     if(timeline.size()>=3&&!ready){ready=true;if(!preparing&&current==null)status="Channel ready — import the TV file once";}
     Iterator<File> old=retired.iterator();while(old.hasNext()){File d=old.next();if(!timeline.uses(d)){remove(d);old.remove();}}
    }
    Thread.sleep(Math.max(1L,Math.round(next.seconds*1000)));
   }
  }catch(Exception e){if(running)status="Live server error: "+e.getMessage();}
  finally{if(running)stopSelf();}
 }
 private void retireCurrent(){if(currentDir!=null)retired.add(currentDir);currentDir=null;current=null;part=0;cut=true;}
 private void select(int n){
  epoch++;int job=epoch;index=n;queuePosition=n+1;
  retireCurrent();hold=false;paused=false;hasMedia=true;preparing=true;cut=true;
  Process old=converter;if(old!=null)old.destroy();
  Uri uri=queue.get(n);media="Video "+(n+1)+" / "+queue.size();status="Preparing selected video...";
  prep.execute(()->prepare(uri,job));
 }
 private boolean valid(int job){synchronized(this){return running&&epoch==job;}}
 private void prepare(Uri uri,int job){
  File dir=null;Process process=null;boolean adopted=false;
  try{
   if(!valid(job))return;
   if(!"content".equals(uri.getScheme()))throw new IOException("Choose a local video from Gallery or Files");
   String name="Selected video";
   try(Cursor c=getContentResolver().query(uri,new String[]{OpenableColumns.DISPLAY_NAME},null,null,null)){if(c!=null&&c.moveToFirst())name=c.getString(0);}
   synchronized(this){if(!valid(job))return;media=name;}
   boolean video=false,audio=false;
   android.media.MediaExtractor ex=new android.media.MediaExtractor();
   try{ex.setDataSource(this,uri,null);for(int k=0;k<ex.getTrackCount();k++){
    String m=ex.getTrackFormat(k).getString(android.media.MediaFormat.KEY_MIME);
    if("video/avc".equals(m))video=true;
    else if(m!=null&&m.startsWith("video/"))throw new IOException("Choose an H.264 video (HEVC is not supported in Live beta)");
    if(m!=null&&m.startsWith("audio/"))audio=true;
   }}finally{ex.release();}
   if(!video)throw new IOException("No compatible H.264 video track");
   dir=new File(root,"video-"+job);if(!dir.mkdirs())throw new IOException("Cannot create video cache");
   File input=new File(dir,"input.video");
   long max=Math.min(1024L*1024*1024,Math.max(0L,(dir.getUsableSpace()-128L*1024*1024)/3));
   try(InputStream in=getContentResolver().openInputStream(uri);OutputStream out=new FileOutputStream(input)){
    if(in==null)throw new IOException("Cannot read selected video");
    byte[] b=new byte[65536];int len;long total=0;
    while(valid(job)&&(len=in.read(b))!=-1){total+=len;if(total>max)throw new IOException("Video is too large or storage is low (1 GiB maximum)");out.write(b,0,len);}
   }
   if(!valid(job))return;
   File bin=new File(getApplicationInfo().nativeLibraryDir,"libffmpeg_exec.so");
   if(!bin.canExecute())throw new IOException("FFmpeg is unavailable");
   List<String> args=new ArrayList<>(Arrays.asList(bin.getAbsolutePath(),"-hide_banner","-loglevel","error","-nostdin","-y","-i",input.getAbsolutePath()));
   if(!audio)Collections.addAll(args,"-f","lavfi","-i","anullsrc=channel_layout=stereo:sample_rate=48000");
   Collections.addAll(args,"-map","0:v:0","-map",audio?"0:a:0":"1:a:0","-c:v","copy","-c:a","aac","-ar","48000","-ac","2","-b:a","192k");
   if(!audio)args.add("-shortest");
   Collections.addAll(args,"-f","hls","-hls_time","2","-hls_playlist_type","vod","-hls_flags","temp_file","-hls_segment_filename","seg%06d.ts","source.m3u8");
   synchronized(this){if(!valid(job))return;process=new ProcessBuilder(args).directory(dir).redirectErrorStream(true).start();converter=process;}
   StringBuilder log=new StringBuilder();
   try(BufferedReader reader=new BufferedReader(new InputStreamReader(process.getInputStream()))){String line;while((line=reader.readLine())!=null){if(!valid(job)){process.destroy();break;}log.append(line).append('\n');if(log.length()>800)log.delete(0,log.length()-800);}}
   int result=process.waitFor();if(!valid(job))return;if(result!=0)throw new IOException("Video conversion failed: "+log);
   input.delete();
   List<Segment> list=new ArrayList<>();double seconds=0;
   for(String line:Files.readAllLines(new File(dir,"source.m3u8").toPath(),StandardCharsets.UTF_8)){
    if(line.startsWith("#EXTINF:"))seconds=Double.parseDouble(line.substring(8).split(",",2)[0]);
    else if(line.matches("seg[0-9]{6,}\\.ts")){
     if(!Double.isFinite(seconds)||seconds<=0||Math.round(seconds)>LiveTimeline.TARGET)throw new IOException("Video keyframes too far apart for Live mode; try another video or Classic mode");
     File f=new File(dir,line);if(!f.isFile()||f.length()==0)throw new IOException("Missing video segment");
     list.add(new Segment(f,seconds));seconds=0;
    }
   }
   if(list.isEmpty())throw new IOException("No playable HLS segments");
   synchronized(this){
    if(!valid(job))return;
    current=list;currentDir=dir;part=0;preparing=false;cut=true;adopted=true;
    status=hold?"Paused — tap Play":"Playing — TV may lag by several seconds";
   }
  }catch(Exception e){synchronized(this){if(valid(job)){preparing=false;hasMedia=false;status="Cannot play: "+e.getMessage();}}}
  finally{
   synchronized(this){if(converter==process)converter=null;}
   if(process!=null&&process.isAlive())process.destroy();
   if(!adopted&&dir!=null)remove(dir);
  }
 }
 private void serve(Socket socket){
  try(Socket c=socket){
   c.setSoTimeout(5000);
   BufferedReader r=new BufferedReader(new InputStreamReader(c.getInputStream(),StandardCharsets.US_ASCII));
   String line=r.readLine();if(line==null)return;String[] p=line.split(" ");
   if(p.length!=3)return;boolean head="HEAD".equals(p[0]);if(!head&&!"GET".equals(p[0]))return;
   String path=p[1].split("\\?",2)[0];OutputStream out=c.getOutputStream();
   if(path.equals(prefix+"live.m3u8")&&ready){
    byte[] b=timeline.manifest().getBytes(StandardCharsets.US_ASCII);headers(out,200,"application/vnd.apple.mpegurl",b.length);if(!head)out.write(b);return;
   }
   if(path.startsWith(prefix)){
    String name=path.substring(prefix.length());
    if(name.matches("part[0-9]{1,18}\\.ts")){
     File file=timeline.file(Long.parseLong(name.substring(4,name.length()-3)));
     if(file!=null&&file.isFile())try(InputStream in=new FileInputStream(file)){
      headers(out,200,"video/mp2t",file.length());
      if(!head){byte[] b=new byte[32768];int n;while((n=in.read(b))!=-1)out.write(b,0,n);}return;
     }
    }
   }
   byte[] b="Not found or not ready".getBytes(StandardCharsets.US_ASCII);headers(out,404,"text/plain",b.length);if(!head)out.write(b);
  }catch(Exception ignored){}
 }
 private static void headers(OutputStream out,int code,String type,long len)throws IOException{
  out.write(("HTTP/1.1 "+code+(code==200?" OK":" Not Found")+"\r\nContent-Type: "+type+"\r\nContent-Length: "+len+"\r\nCache-Control: no-store\r\nConnection: close\r\n\r\n").getBytes(StandardCharsets.US_ASCII));
 }
 private static void remove(File f){File[] children=f.listFiles();if(children!=null)for(File x:children)remove(x);f.delete();}
 @Override public void onDestroy(){
  synchronized(this){running=false;epoch++;Process p=converter;if(p!=null)p.destroy();}
  active=false;ready=false;paused=false;hasMedia=false;url="";queueSize=queuePosition=0;
  if(server!=null)try{server.close();}catch(IOException ignored){}
  if(publisher!=null)publisher.interrupt();
  if(prep!=null)prep.shutdownNow();if(clients!=null)clients.shutdownNow();
  File cleanup=root;ExecutorService pending=prep;Thread pub=publisher;
  if(cleanup!=null)new Thread(()->{try{if(pub!=null)pub.join(3000);if(pending!=null)pending.awaitTermination(5,TimeUnit.SECONDS);}catch(InterruptedException ignored){}remove(cleanup);},"live-cleanup").start();
  if(!status.startsWith("Cannot")&&!status.startsWith("Live server error")&&!status.startsWith("Connect"))status="Channel stopped";
  stopForeground(STOP_FOREGROUND_REMOVE);super.onDestroy();
 }
}
