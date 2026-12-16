package com.zsmartcast.bridge;
import android.app.Activity;
import android.content.*;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.*;
import android.view.View;
import android.widget.*;
import java.nio.charset.StandardCharsets;
import java.util.*;

public class LiveCastActivity extends Activity {
 private static final int BG=0xff101820,PANEL=0xff1b2b39,BLUE=0xff1565c0,WHITE=0xfff4f7fa,MUTED=0xffb3c8d5,GREEN=0xff9be0b1;
 private TextView state,now,address,network;
 private SeekBar seek;
 private boolean dragging;
 private ArrayList<Uri> chosen=new ArrayList<>();
 private Button export,pause,next,prev,replay,start;
 private final Handler handler=new Handler(Looper.getMainLooper());
 private final Runnable refresh=new Runnable(){public void run(){
  state.setText(LiveCastService.status);now.setText(LiveCastService.media);
  address.setText(LiveCastService.url.isEmpty()?"Start channel to get the one-time TV link":LiveCastService.url);
  start.setText(LiveCastService.active?"CHANNEL ACTIVE":"START TV CHANNEL");start.setEnabled(!LiveCastService.active);
  export.setEnabled(LiveCastService.ready&&!LiveCastService.url.isEmpty());
  pause.setEnabled(LiveCastService.queueSize>0);pause.setText(LiveCastService.paused?"PLAY":"PAUSE");
  next.setEnabled(LiveCastService.queueSize>1);prev.setEnabled(LiveCastService.queueSize>1);replay.setEnabled(LiveCastService.queueSize>0);
  int pos=LiveCastService.progress;
  seek.setEnabled(pos>=0);if(!dragging)seek.setProgress(Math.max(0,pos));
  network.setText(!LiveCastService.active?"":LiveCastService.peer.isEmpty()?"Waiting for TV • open Live on StarSat":LiveCastService.peer+" • "+Math.max(0,(SystemClock.elapsedRealtime()-LiveCastService.seen)/1000)+"s ago");
  handler.postDelayed(this,700);
 }};
 private int dp(float n){return (int)(getResources().getDisplayMetrics().density*n+0.5f);}
 private GradientDrawable bg(int color,int radius){GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;}
 private TextView text(String s,int size,int color){TextView t=new TextView(this);t.setText(s);t.setTextColor(color);t.setTextSize(size);t.setPadding(0,dp(4),0,dp(4));return t;}
 private Button button(String label,int color,View.OnClickListener click){
  Button b=new Button(this);b.setText(label);b.setTextColor(WHITE);b.setTextSize(14);b.setAllCaps(false);b.setMinHeight(dp(49));b.setPadding(dp(8),dp(8),dp(8),dp(8));b.setBackground(bg(color,12));b.setOnClickListener(click);return b;
 }
 private void add(LinearLayout l,View v,int top){LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-1,-2);p.topMargin=dp(top);l.addView(v,p);}
 private LinearLayout panel(LinearLayout parent){LinearLayout p=new LinearLayout(this);p.setOrientation(1);p.setPadding(dp(16),dp(14),dp(16),dp(14));p.setBackground(bg(PANEL,16));add(parent,p,12);return p;}
 private void command(String action){try{Intent i=new Intent(this,LiveCastService.class).setAction(action);if("STOP".equals(action))stopService(i);else startForegroundService(i);}catch(Exception e){Toast.makeText(this,e.getMessage(),Toast.LENGTH_LONG).show();}}
 @Override public void onCreate(Bundle saved){super.onCreate(saved);
  ScrollView sc=new ScrollView(this);sc.setFillViewport(true);LinearLayout root=new LinearLayout(this);root.setOrientation(1);root.setPadding(dp(20),dp(26),dp(20),dp(22));root.setBackgroundColor(BG);sc.addView(root);setContentView(sc);
  TextView title=text("Z Smart Cast",32,WHITE);title.setTypeface(null,Typeface.BOLD);add(root,title,0);add(root,text("ONE TOUCH  •  PRIVATE WI-FI  •  LIVE BETA",13,GREEN),2);
  LinearLayout setup=panel(root);add(setup,text("1  |  One-time TV setup",19,WHITE),0);
  add(setup,text("Connect both devices to the same Wi-Fi. Start the channel and save its M3U. Import it once in StarSat Local IPTV, then leave that channel open.",14,MUTED),4);
  start=button("START TV CHANNEL",BLUE,v->command("START"));add(setup,start,8);
  address=text("",13,MUTED);address.setTextIsSelectable(true);add(setup,address,8);
  network=text("",14,GREEN);add(setup,network,6);
  export=button("SAVE TV M3U FILE",0xff166451,v->{Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("audio/x-mpegurl").putExtra(Intent.EXTRA_TITLE,"Z_Smart_Cast_Live.m3u");startActivityForResult(i,12);});export.setEnabled(false);add(setup,export,8);
  LinearLayout player=panel(root);add(player,text("2  |  Cast from your phone",19,WHITE),0);
  add(player,button("SELECT MEDIA  &  CAST",BLUE,v->{Intent i=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*").putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"video/*","audio/*","image/jpeg","image/png"}).putExtra(Intent.EXTRA_ALLOW_MULTIPLE,true).putExtra(Intent.EXTRA_LOCAL_ONLY,true);startActivityForResult(i,11);}),8);
  add(player,button("SAVED PLAYLISTS",0xff324a5d,v->playlists()),6);
  add(player,text("NOW PLAYING",12,GREEN),12);now=text("No video selected",17,WHITE);add(player,now,2);
  state=text("Channel stopped",14,GREEN);add(player,state,4);
  seek=new SeekBar(this);seek.setEnabled(false);seek.setMax(100);
  seek.setOnSeekBarChangeListener(new SeekBar.OnSeekBarChangeListener(){
   public void onProgressChanged(SeekBar bar,int value,boolean user){}
   public void onStartTrackingTouch(SeekBar bar){dragging=true;}
   public void onStopTrackingTouch(SeekBar bar){
    dragging=false;
    if(LiveCastService.active)startForegroundService(new Intent(LiveCastActivity.this,LiveCastService.class).setAction("SEEK").putExtra("position",bar.getProgress()));
   }
  });add(player,seek,10);
  LinearLayout controls=new LinearLayout(this);controls.setOrientation(0);
  prev=button("PREV",0xff324a5d,v->command("PREVIOUS"));pause=button("PAUSE",BLUE,v->command("TOGGLE"));next=button("NEXT",0xff324a5d,v->command("NEXT"));
  for(Button b:new Button[]{prev,pause,next}){LinearLayout.LayoutParams lp=new LinearLayout.LayoutParams(0,-2,1);lp.setMargins(dp(3),0,dp(3),0);controls.addView(b,lp);}add(player,controls,8);
  replay=button("REPLAY",0xff324a5d,v->command("REPLAY"));add(player,replay,8);
  add(player,button("STOP SHARING",0xff773b40,v->command("STOP")),8);
  add(root,text("Fallbacks • Try the MPEG-TS channel if Live stays black. For original quality with no preparation, select one file below, then open Direct HTTP on the TV.",14,MUTED),12);
  add(root,button("DIRECT HTTP  •  CHOOSE FILE",0xff324a5d,v->startActivityForResult(new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("*/*").putExtra(Intent.EXTRA_MIME_TYPES,new String[]{"video/*","audio/*","image/*"}).putExtra(Intent.EXTRA_LOCAL_ONLY,true),13)),8);
  add(root,button("Classic mode / ScreenStream mirroring",0xff324a5d,v->{command("STOP");startActivity(new Intent(this,MainActivity.class));}),12);
  add(root,text("Live beta: JPEG/PNG (10s), music and H.264 videos up to 1 GiB, AAC audio, temporary storage required. Play/Pause affects the broadcast, not the TV remote. A receiver may need to reopen the channel if it cannot handle live changes. Use a DHCP reservation for a stable phone IP. Only share your own local media on trusted Wi-Fi. No Internet needed after installation.",13,MUTED),12);
  if(saved==null)handleShare(getIntent());
 }
 @Override protected void onNewIntent(Intent i){super.onNewIntent(i);setIntent(i);handleShare(i);}
 private void handleShare(Intent i){
  if(i==null)return;ArrayList<Uri> uris=new ArrayList<>();
  if(Intent.ACTION_SEND.equals(i.getAction())){Uri u=i.getParcelableExtra(Intent.EXTRA_STREAM);if(u!=null)uris.add(u);}
  else if(Intent.ACTION_SEND_MULTIPLE.equals(i.getAction())){ArrayList<Uri> l=i.getParcelableArrayListExtra(Intent.EXTRA_STREAM);if(l!=null)uris.addAll(l);}
  if(!uris.isEmpty())new android.app.AlertDialog.Builder(this).setTitle("Cast selected media?").setMessage("They will be visible on your private TV channel.").setPositiveButton("Cast",(d,w)->sendQueue(uris)).setNegativeButton("Cancel",null).show();
 }
 private void playlists(){
  SharedPreferences prefs=getSharedPreferences("lists",MODE_PRIVATE);
  ArrayList<String> labels=new ArrayList<>();labels.add("Save last Files selection");
  labels.addAll(new TreeSet<>(prefs.getAll().keySet()));
  new android.app.AlertDialog.Builder(this).setTitle("Local playlists").setItems(labels.toArray(new String[0]),(dialog,index)->{
   if(index==0){
    if(chosen.isEmpty()){Toast.makeText(this,"Select media in Files first",Toast.LENGTH_LONG).show();return;}
    EditText name=new EditText(this);name.setHint("Playlist name");name.setSingleLine();
    new android.app.AlertDialog.Builder(this).setTitle("Save playlist").setView(name).setPositiveButton("Save",(d,w)->{
     String key=name.getText().toString().trim();
     if(key.isEmpty()||prefs.contains(key)){Toast.makeText(this,"Enter a new name",Toast.LENGTH_LONG).show();return;}
     org.json.JSONArray values=new org.json.JSONArray();
     try{
      for(Uri u:chosen){getContentResolver().takePersistableUriPermission(u,Intent.FLAG_GRANT_READ_URI_PERMISSION);values.put(u.toString());}
      prefs.edit().putString(key,values.toString()).apply();
     }catch(SecurityException e){Toast.makeText(this,"Provider cannot save access. Try local Files.",Toast.LENGTH_LONG).show();}
    }).setNegativeButton("Cancel",null).show();
   }else{
    String key=labels.get(index);
    new android.app.AlertDialog.Builder(this).setTitle(key).setPositiveButton("Cast",(d,w)->{
     try{
      org.json.JSONArray values=new org.json.JSONArray(prefs.getString(key,"[]"));ArrayList<Uri> items=new ArrayList<>();
      for(int i=0;i<values.length();i++)items.add(Uri.parse(values.getString(i)));
      sendQueue(items);
     }catch(Exception e){Toast.makeText(this,"Reselect files",Toast.LENGTH_LONG).show();}
    }).setNeutralButton("Delete list",(d,w)->prefs.edit().remove(key).apply()).setNegativeButton("Cancel",null).show();
   }
  }).show();
 }
 private void sendQueue(ArrayList<Uri> list){
  list.removeIf(u->u==null||!"content".equals(u.getScheme()));
  if(list.isEmpty())return;
  try{
   Intent i=new Intent(this,LiveCastService.class).setAction("QUEUE").putParcelableArrayListExtra("videos",list).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
   ClipData clip=ClipData.newUri(getContentResolver(),"Cast video",list.get(0));for(int n=1;n<list.size();n++)clip.addItem(new ClipData.Item(list.get(n)));i.setClipData(clip);
   startForegroundService(i);
  }catch(Exception e){Toast.makeText(this,"Cannot start cast: "+e.getMessage(),Toast.LENGTH_LONG).show();}
 }
 @Override protected void onActivityResult(int request,int result,Intent data){super.onActivityResult(request,result,data);if(result!=RESULT_OK||data==null)return;
  if(request==11){ArrayList<Uri> uris=new ArrayList<>();ClipData clip=data.getClipData();if(clip!=null){for(int n=0;n<clip.getItemCount();n++)uris.add(clip.getItemAt(n).getUri());}else if(data.getData()!=null)uris.add(data.getData());chosen=new ArrayList<>(uris);sendQueue(uris);}
  else if(request==13&&data.getData()!=null){
   startForegroundService(new Intent(this,LiveCastService.class).setAction("DIRECT").setData(data.getData()).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION));
  }
  else if(request==12&&data.getData()!=null&&!LiveCastService.url.isEmpty())try(java.io.OutputStream out=getContentResolver().openOutputStream(data.getData())){
   if(out==null)throw new java.io.IOException("No output");String base=LiveCastService.url.replace("live.m3u8","");out.write(("#EXTM3U\r\n#EXTINF:-1,Z Smart Cast Live\r\n"+LiveCastService.url+"\r\n#EXTINF:-1,Z Smart Cast MPEG-TS\r\n"+base+"live.ts\r\n#EXTINF:-1,Z Smart Cast Direct HTTP\r\n"+base+"original\r\n").getBytes(StandardCharsets.US_ASCII));Toast.makeText(this,"Saved — import once on Receiver",Toast.LENGTH_LONG).show();
  }catch(Exception e){Toast.makeText(this,"Could not save M3U",Toast.LENGTH_LONG).show();}
 }
 @Override protected void onResume(){super.onResume();handler.removeCallbacks(refresh);handler.post(refresh);}
 @Override protected void onPause(){super.onPause();handler.removeCallbacks(refresh);}
}
