package com.zxh.official.saver;

import android.app.DownloadManager;
import android.content.Context;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.view.Gravity;
import android.widget.LinearLayout;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.ui.PlayerView;
import com.google.android.material.button.MaterialButton;
import org.json.JSONArray;
import org.json.JSONObject;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class PlayerActivity extends AppCompatActivity {
    private ExoPlayer player;
    private String title,url,slug,subjectId;
    private final ExecutorService io=Executors.newSingleThreadExecutor();
    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        title=getIntent().getStringExtra("title");url=getIntent().getStringExtra("url");
        slug=getIntent().getStringExtra("slug");subjectId=getIntent().getStringExtra("subject_id");
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(0xFF101712);
        TextView heading=new TextView(this);heading.setText(title==null?"ZXH SAVER":title);heading.setTextColor(0xFFFFFFFF);heading.setTextSize(16);heading.setPadding(18,16,18,12);
        root.addView(heading);
        PlayerView view=new PlayerView(this);root.addView(view,new LinearLayout.LayoutParams(-1,0,1));
        LinearLayout actions=new LinearLayout(this);actions.setPadding(14,12,14,18);actions.setGravity(Gravity.CENTER);
        MaterialButton download=new MaterialButton(this);download.setText("DOWNLOAD");download.setCornerRadius(18);actions.addView(download);
        MaterialButton close=new MaterialButton(this);close.setText("CLOSE");close.setCornerRadius(18);LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-2,-2);p.leftMargin=10;actions.addView(close,p);
        root.addView(actions);setContentView(root);
        close.setOnClickListener(v->finish());
        download.setOnClickListener(v->downloadVideo());
        player=new ExoPlayer.Builder(this).build();view.setPlayer(player);
        loadMedia();
    }
    private void loadMedia(){
        io.execute(()->{
            ArrayList<MediaItem.SubtitleConfiguration> subtitles=new ArrayList<>();
            try{
                String endpoint=MainActivity.apiBase()+"/api/stream/"+URLEncoder.encode(subjectId,"UTF-8")+"/captions?detail_path="+URLEncoder.encode(slug,"UTF-8")+"&se=1&ep=1";
                JSONObject response=ApiClient.get(endpoint);JSONArray captions=response.optJSONArray("captions");
                if(captions!=null)for(int i=0;i<captions.length();i++){
                    JSONObject c=captions.optJSONObject(i);if(c==null)continue;
                    String lang=c.optString("lan","");if(lang.isEmpty())continue;
                    String sub=MainActivity.apiBase()+"/api/stream/"+URLEncoder.encode(subjectId,"UTF-8")+"/subtitles/"+URLEncoder.encode(lang,"UTF-8")+"?detail_path="+URLEncoder.encode(slug,"UTF-8")+"&se=1&ep=1";
                    subtitles.add(new MediaItem.SubtitleConfiguration.Builder(Uri.parse(sub)).setMimeType(MimeTypes.TEXT_VTT).setLanguage(lang).setSelectionFlags(C.SELECTION_FLAG_DEFAULT).build());
                }
            }catch(Exception ignored){}
            MediaItem item=new MediaItem.Builder().setUri(Uri.parse(url)).setSubtitleConfigurations(subtitles).build();
            runOnUiThread(()->{if(player!=null){player.setMediaItem(item);player.prepare();player.play();}});
        });
    }
    private void downloadVideo(){
        try{
            DownloadManager.Request request=new DownloadManager.Request(Uri.parse(url));
            String safe=(title==null?"ZXH-SAVER":title).replaceAll("[^a-zA-Z0-9._ -]","").trim();
            request.setTitle(safe);request.setDescription("Downloading with ZXH SAVER");
            request.setMimeType("video/mp4");request.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS,"ZXH-SAVER/"+safe+".mp4");
            request.addRequestHeader("User-Agent","ZXH-SAVER/1.0 Android");
            DownloadManager manager=(DownloadManager)getSystemService(Context.DOWNLOAD_SERVICE);
            manager.enqueue(request);Toast.makeText(this,"Download queued. Check Downloads.",Toast.LENGTH_LONG).show();
        }catch(Exception e){Toast.makeText(this,"Download could not start: "+e.getMessage(),Toast.LENGTH_LONG).show();}
    }
    @Override protected void onStop(){super.onStop();if(player!=null)player.pause();}
    @Override protected void onDestroy(){super.onDestroy();if(player!=null){player.release();player=null;}io.shutdown();}
}
