package com.zsmartcast.bridge;
import android.app.Activity;
import android.content.*;
import android.graphics.Color;
import android.os.*;
import android.widget.*;
import java.net.*;
import java.nio.charset.StandardCharsets;
public class MainActivity extends Activity {
 private EditText source; private android.net.Uri selectedVideo; private TextView status,address; private Button export; private CheckBox audio;
 private final Handler handler=new Handler(Looper.getMainLooper());
 private final Runnable update=new Runnable(){public void run(){
  status.setText(BridgeService.status); address.setText(BridgeService.url.isEmpty()?"No active HLS URL":BridgeService.url);
  export.setEnabled(BridgeService.ready&&!BridgeService.url.isEmpty());handler.postDelayed(this,800);
 }};
 private int dp(int n){return (int)(n*getResources().getDisplayMetrics().density+.5f);}
 private TextView text(String s,int size,int color){TextView v=new TextView(this);v.setText(s);v.setTextSize(size);v.setTextColor(color);v.setPadding(0,dp(8),0,dp(8));return v;}
 @Override public void onCreate(Bundle state){super.onCreate(state);
  ScrollView scroll=new ScrollView(this);LinearLayout l=new LinearLayout(this);l.setOrientation(1);l.setPadding(dp(22),dp(24),dp(22),dp(24));l.setBackgroundColor(0xff101820);scroll.addView(l);setContentView(scroll);
  l.addView(text("Z Smart Cast",30,0xff8bd5ff));l.addView(text("LOCAL RTSP → HLS • BETA",14,0xffa1c5d5));
  Button choose=new Button(this);choose.setText("SELECT LOCAL VIDEO & CAST");l.addView(choose);choose.setOnClickListener(v->{
   Intent picker=new Intent(Intent.ACTION_OPEN_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("video/*").putExtra(Intent.EXTRA_LOCAL_ONLY,true);startActivityForResult(picker,11);
  });
  l.addView(text("Direct video: choose a locally stored H.264 video. Wait for HLS ready; play on TV from the beginning. No screen capture needed. Stop the current cast first.",14,0xffa1c5d5));
  l.addView(text("1. Start ScreenStream (RTSP Server, H.264).\n2. Enter its Wi-Fi RTSP address.\n3. Start bridge; wait for HLS ready.",16,Color.WHITE));
  source=new EditText(this);source.setSingleLine(true);source.setInputType(android.text.InputType.TYPE_CLASS_TEXT|android.text.InputType.TYPE_TEXT_VARIATION_URI);source.setText("rtsp://192.168.8.100:8554/screen");l.addView(source);
  audio=new CheckBox(this);audio.setText("Include audio (AAC)");audio.setChecked(true);l.addView(audio);
  Button start=new Button(this);start.setText("START BRIDGE");l.addView(start);start.setOnClickListener(v->{
   try{URI u=new URI(source.getText().toString().trim());if(!"rtsp".equals(u.getScheme())||u.getHost()==null||u.getUserInfo()!=null||!u.getHost().matches("[0-9.]+"))throw new Exception();
    InetAddress a=InetAddress.getByName(u.getHost());if(!a.isSiteLocalAddress()||NetworkInterface.getByInetAddress(a)==null)throw new Exception();
    Intent i=new Intent(this,BridgeService.class).putExtra("source",u.toString()).putExtra("audio",audio.isChecked());startForegroundService(i);
   }catch(Exception e){Toast.makeText(this,"Use the ScreenStream Wi-Fi IPv4 address on THIS phone.",Toast.LENGTH_LONG).show();}
  });
  Button stop=new Button(this);stop.setText("STOP");l.addView(stop);stop.setOnClickListener(v->stopService(new Intent(this,BridgeService.class)));
  status=text("Stopped",16,0xffb0e5bf);l.addView(status);address=text("No active HLS URL",16,0xff8bd5ff);address.setTextIsSelectable(true);l.addView(address);
  export=new Button(this);export.setText("SAVE TV M3U FILE");export.setEnabled(false);l.addView(export);export.setOnClickListener(v->{Intent i=new Intent(Intent.ACTION_CREATE_DOCUMENT).addCategory(Intent.CATEGORY_OPENABLE).setType("audio/x-mpegurl").putExtra(Intent.EXTRA_TITLE,"Z_Smart_Cast_HLS.m3u");startActivityForResult(i,10);});
  l.addView(text("Use only on trusted private Wi-Fi. Anyone on that network may view the stream. Stop sharing before showing private information. No cloud or Internet required after installation.",14,0xffa1c5d5));
 }
 @Override protected void onResume(){super.onResume();handler.removeCallbacks(update);handler.post(update);}
 @Override protected void onPause(){super.onPause();handler.removeCallbacks(update);}
 @Override protected void onActivityResult(int req,int result,Intent data){super.onActivityResult(req,result,data);if(req==11&&result==RESULT_OK&&data!=null&&data.getData()!=null){
    selectedVideo=data.getData();
    try{
     URI u=new URI(source.getText().toString().trim());if(u.getHost()==null||!u.getHost().matches("[0-9.]+"))throw new Exception();
     InetAddress ip=InetAddress.getByName(u.getHost());if(!ip.isSiteLocalAddress()||NetworkInterface.getByInetAddress(ip)==null)throw new Exception();
     Intent cast=new Intent(this,BridgeService.class).setData(selectedVideo).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION).putExtra("source",u.toString()).putExtra("audio",true);
     startForegroundService(cast);
    }catch(Exception e){Toast.makeText(this,"Enter this phone's current Wi-Fi IP in RTSP address field.",Toast.LENGTH_LONG).show();}
    return;
   }if(req==10&&result==RESULT_OK&&data!=null&&!BridgeService.url.isEmpty())try(java.io.OutputStream out=getContentResolver().openOutputStream(data.getData())){out.write(("#EXTM3U\r\n#EXTINF:-1,Z Smart Cast\r\n"+BridgeService.url+"\r\n").getBytes(StandardCharsets.US_ASCII));Toast.makeText(this,"M3U saved",Toast.LENGTH_SHORT).show();}catch(Exception e){Toast.makeText(this,"Could not save file",Toast.LENGTH_LONG).show();}}
}
