package com.zxh.official.saver;

import android.app.DownloadManager;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.res.ColorStateList;
import android.graphics.Color;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.Environment;
import android.view.Gravity;
import android.view.View;
import android.view.WindowManager;
import android.widget.ArrayAdapter;
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
import android.widget.LinearLayout;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import androidx.media3.common.C;
import androidx.media3.common.MediaItem;
import androidx.media3.common.MimeTypes;
import androidx.media3.exoplayer.ExoPlayer;
import androidx.media3.ui.PlayerView;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import org.json.JSONArray;
import org.json.JSONObject;
import java.net.URLEncoder;
import java.util.ArrayList;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class PlayerActivity extends AppCompatActivity {
    private static final int INK=0xFF242C3D, MUTED=0xFF5A657D, CORAL=0xFFE47259, BG=0xFFEEF2F7, WHITE=0xFFF8FAFD, BLUE=0xFF4A5D8C;
    private ExoPlayer player;
    private PlayerView playerView;
    private String title,url,slug,subjectId;
    private JSONObject detail;
    private JSONArray seasons=new JSONArray();
    private int selectedSeason=1, selectedEpisode=1;
    private boolean spinnerReady=false, fullscreen=false, isSaved=false;
    private MaterialButton downloadButton, saveButton, fullscreenButton;
    private TextView episodeLabel, seasonLabel;
    private LinearLayout episodeRow, sidePanel;
    private final ExecutorService io=Executors.newSingleThreadExecutor();

    @Override protected void onCreate(Bundle state){
        super.onCreate(state);
        title=getIntent().getStringExtra("title");
        url=getIntent().getStringExtra("url");
        slug=getIntent().getStringExtra("slug");
        subjectId=getIntent().getStringExtra("subject_id");
        try { detail=new JSONObject(getIntent().getStringExtra("detail_json")); } catch(Exception ignored){detail=new JSONObject();}
        JSONObject data=detail.optJSONObject("data");
        JSONObject resource=data==null?null:data.optJSONObject("resource");
        if(resource!=null) seasons=resource.optJSONArray("seasons")==null?new JSONArray():resource.optJSONArray("seasons");
        selectedSeason=getIntent().getIntExtra("season",1);
        selectedEpisode=getIntent().getIntExtra("episode",1);
        SharedPreferences prefs=getSharedPreferences("zxh_saver",MODE_PRIVATE);
        isSaved=prefs.getBoolean("saved_"+slug,false);
        getWindow().setStatusBarColor(BG);getWindow().setNavigationBarColor(BG);
        getWindow().getDecorView().setSystemUiVisibility(View.SYSTEM_UI_FLAG_LIGHT_STATUS_BAR|View.SYSTEM_UI_FLAG_LIGHT_NAVIGATION_BAR);
        buildUi();
        player=new ExoPlayer.Builder(this).build();
        playerView.setPlayer(player);
        loadEpisode(selectedSeason,selectedEpisode,false);
    }

    private int dp(float n){return (int)(n*getResources().getDisplayMetrics().density+.5f);}
    private GradientDrawable shape(int color,int radius){
        GradientDrawable d=new GradientDrawable();d.setColor(color);d.setCornerRadius(dp(radius));return d;
    }
    private TextView text(String value,int size,int color,boolean bold){
        TextView t=new TextView(this);t.setText(value);t.setTextSize(size);t.setTextColor(color);
        if(bold)t.setTypeface(Typeface.DEFAULT,Typeface.BOLD);return t;
    }
    private MaterialButton action(String label,boolean primary){
        MaterialButton b=new MaterialButton(this);b.setText(label);b.setTextSize(11);b.setCornerRadius(dp(17));
        b.setInsetTop(0);b.setInsetBottom(0);b.setAllCaps(false);
        b.setBackgroundTintList(ColorStateList.valueOf(primary?CORAL:Color.WHITE));
        b.setTextColor(primary?Color.WHITE:INK);return b;
    }
    private MaterialCardView card(){
        MaterialCardView c=new MaterialCardView(this);c.setRadius(dp(22));c.setCardElevation(dp(3));
        c.setCardBackgroundColor(WHITE);c.setStrokeColor(Color.WHITE);c.setStrokeWidth(dp(1));return c;
    }
    private void buildUi(){
        LinearLayout root=new LinearLayout(this);root.setOrientation(LinearLayout.VERTICAL);root.setBackgroundColor(BG);
        LinearLayout toolbar=new LinearLayout(this);toolbar.setGravity(Gravity.CENTER_VERTICAL);toolbar.setPadding(dp(12),dp(7),dp(12),dp(7));
        MaterialButton back=action("‹  BACK",false);toolbar.addView(back,new LinearLayout.LayoutParams(dp(88),dp(40)));
        TextView heading=text(title==null?"ZXH SAVER":title,16,INK,true);heading.setSingleLine(true);heading.setEllipsize(android.text.TextUtils.TruncateAt.END);
        LinearLayout.LayoutParams hp=new LinearLayout.LayoutParams(0,dp(40),1);hp.leftMargin=dp(10);toolbar.addView(heading,hp);
        saveButton=action(isSaved?"♥  MY LIST":"♡  MY LIST",false);toolbar.addView(saveButton,new LinearLayout.LayoutParams(dp(104),dp(40)));
        fullscreenButton=action("⛶",false);LinearLayout.LayoutParams fp=new LinearLayout.LayoutParams(dp(44),dp(40));fp.leftMargin=dp(6);toolbar.addView(fullscreenButton,fp);
        root.addView(toolbar);
        back.setOnClickListener(v->finish());
        saveButton.setOnClickListener(v->toggleSaved());
        fullscreenButton.setOnClickListener(v->toggleFullscreen());

        ScrollView scroll=new ScrollView(this);scroll.setFillViewport(true);
        LinearLayout body=new LinearLayout(this);body.setOrientation(LinearLayout.VERTICAL);body.setPadding(dp(12),dp(6),dp(12),dp(22));
        FrameLayout stage=new FrameLayout(this);stage.setBackground(shape(Color.BLACK,20));stage.setClipToOutline(true);
        playerView=new PlayerView(this);playerView.setUseController(true);playerView.setShowBuffering(PlayerView.SHOW_BUFFERING_WHEN_PLAYING);
        playerView.setResizeMode(androidx.media3.ui.AspectRatioFrameLayout.RESIZE_MODE_FIT);
        stage.addView(playerView,new FrameLayout.LayoutParams(-1,-1));
        body.addView(stage,new LinearLayout.LayoutParams(-1,dp(228)));

        MaterialCardView playbackCard=card();LinearLayout playback=vertical();playback.setPadding(dp(14),dp(12),dp(14),dp(12));
        playback.addView(text("PLAYBACK",10,BLUE,true));
        playback.addView(text("Auto quality  ·  Original audio when available",12,MUTED,false));
        playbackCard.addView(playback);LinearLayout.LayoutParams pcp=new LinearLayout.LayoutParams(-1,-2);pcp.topMargin=dp(10);body.addView(playbackCard,pcp);

        if(seasons.length()>0) buildEpisodePicker(body);
        else {
            MaterialCardView info=card();LinearLayout box=vertical();box.setPadding(dp(14),dp(13),dp(14),dp(13));
            box.addView(text("MOVIE DETAILS",10,BLUE,true));
            JSONObject s=detail.optJSONObject("data")==null?null:detail.optJSONObject("data").optJSONObject("subject");
            if(s!=null){box.addView(text(s.optString("title",title),15,INK,true));box.addView(text(s.optString("genre","Movie")+"  ·  "+s.optString("releaseDate",""),12,MUTED,false));}
            info.addView(box);LinearLayout.LayoutParams ip=new LinearLayout.LayoutParams(-1,-2);ip.topMargin=dp(10);body.addView(info,ip);
        }

        MaterialCardView downloadCard=card();LinearLayout downloadBox=vertical();downloadBox.setPadding(dp(14),dp(12),dp(14),dp(12));
        downloadBox.addView(text("SAVE VIDEO",10,BLUE,true));
        downloadBox.addView(text("Download the selected movie or episode to your device.",12,MUTED,false));
        downloadButton=action("↓  DOWNLOAD",true);LinearLayout.LayoutParams dbp=new LinearLayout.LayoutParams(-1,dp(42));dbp.topMargin=dp(10);downloadBox.addView(downloadButton,dbp);
        downloadCard.addView(downloadBox);LinearLayout.LayoutParams dcp=new LinearLayout.LayoutParams(-1,-2);dcp.topMargin=dp(10);body.addView(downloadCard,dcp);
        downloadButton.setOnClickListener(v->downloadVideo());
        scroll.addView(body);root.addView(scroll,new LinearLayout.LayoutParams(-1,0,1));
        setContentView(root);
    }
    private LinearLayout vertical(){LinearLayout l=new LinearLayout(this);l.setOrientation(LinearLayout.VERTICAL);return l;}

    private void buildEpisodePicker(LinearLayout body){
        MaterialCardView picker=card();LinearLayout box=vertical();box.setPadding(dp(14),dp(13),dp(14),dp(13));
        LinearLayout titleRow=new LinearLayout(this);titleRow.setGravity(Gravity.CENTER_VERTICAL);
        titleRow.addView(text("SEASON & EPISODES",11,BLUE,true));
        titleRow.addView(new View(this),new LinearLayout.LayoutParams(0,1,1));
        seasonLabel=text("Choose season",11,MUTED,false);titleRow.addView(seasonLabel);box.addView(titleRow);
        Spinner spinner=new Spinner(this);ArrayList<String> names=new ArrayList<>();
        for(int i=0;i<seasons.length();i++){JSONObject season=seasons.optJSONObject(i);if(season!=null)names.add("Season "+season.optInt("se",i+1));}
        ArrayAdapter<String> adapter=new ArrayAdapter<>(this,android.R.layout.simple_spinner_dropdown_item,names);
        spinner.setAdapter(adapter);box.addView(spinner);
        episodeLabel=text("Select an episode",12,INK,true);episodeLabel.setPadding(0,dp(12),0,dp(7));box.addView(episodeLabel);
        HorizontalScrollView hs=new HorizontalScrollView(this);hs.setHorizontalScrollBarEnabled(false);
        episodeRow=new LinearLayout(this);episodeRow.setGravity(Gravity.CENTER_VERTICAL);hs.addView(episodeRow);box.addView(hs);
        picker.addView(box);LinearLayout.LayoutParams pp=new LinearLayout.LayoutParams(-1,-2);pp.topMargin=dp(10);body.addView(picker,pp);
        spinner.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener(){
            @Override public void onItemSelected(android.widget.AdapterView<?> parent,View view,int position,long id){
                JSONObject s=seasons.optJSONObject(position);if(s==null)return;
                selectedSeason=s.optInt("se",position+1);selectedEpisode=1;renderEpisodes(s);if(spinnerReady)loadEpisode(selectedSeason,1,true);
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> parent){}
        });
        spinnerReady=true;
        int initial=0;for(int i=0;i<seasons.length();i++)if(seasons.optJSONObject(i)!=null&&seasons.optJSONObject(i).optInt("se",i+1)==selectedSeason)initial=i;
        spinner.setSelection(initial);
        JSONObject s=seasons.optJSONObject(initial);if(s!=null)renderEpisodes(s);
    }
    private void renderEpisodes(JSONObject season){
        episodeRow.removeAllViews();int count=Math.max(1,Math.min(100,season.optInt("maxEp",1)));
        episodeLabel.setText("Season "+selectedSeason+"  ·  "+count+" episodes");
        for(int ep=1;ep<=count;ep++){
            final int number=ep;MaterialButton chip=action("EP "+ep,ep==selectedEpisode);
            chip.setBackgroundTintList(ColorStateList.valueOf(ep==selectedEpisode?CORAL:Color.WHITE));
            chip.setTextColor(ep==selectedEpisode?Color.WHITE:INK);
            LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(dp(68),dp(38));cp.rightMargin=dp(7);episodeRow.addView(chip,cp);
            chip.setOnClickListener(v->{selectedEpisode=number;for(int i=0;i<episodeRow.getChildCount();i++){MaterialButton b=(MaterialButton)episodeRow.getChildAt(i);boolean active=i==number-1;b.setBackgroundTintList(ColorStateList.valueOf(active?CORAL:Color.WHITE));b.setTextColor(active?Color.WHITE:INK);}loadEpisode(selectedSeason,selectedEpisode,true);});
        }
    }
    private void loadEpisode(int season,int episode,boolean showToast){
        if(subjectId==null||slug==null)return;
        downloadButton.setEnabled(false);downloadButton.setText("LOADING…");
        io.execute(()->{
            try{
                String base=MainActivity.apiBase()+"/api/stream/"+URLEncoder.encode(subjectId,"UTF-8")+"?detail_path="+URLEncoder.encode(slug,"UTF-8")+"&se="+season+"&ep="+episode;
                JSONObject stream=ApiClient.get(base);JSONArray sources=stream.optJSONArray("sources");
                if(!stream.optBoolean("has_resource")||sources==null||sources.length()==0)throw new Exception("No playable source for this episode");
                String nextUrl=MainActivity.apiBase()+"/api/stream/"+URLEncoder.encode(subjectId,"UTF-8")+"/proxy?detail_path="+URLEncoder.encode(slug,"UTF-8")+"&se="+season+"&ep="+episode+"&res=best";
                ArrayList<MediaItem.SubtitleConfiguration> subtitles=new ArrayList<>();
                try{
                    JSONObject captions=ApiClient.get(MainActivity.apiBase()+"/api/stream/"+URLEncoder.encode(subjectId,"UTF-8")+"/captions?detail_path="+URLEncoder.encode(slug,"UTF-8")+"&se="+season+"&ep="+episode);
                    JSONArray list=captions.optJSONArray("captions");
                    if(list!=null)for(int i=0;i<list.length();i++){JSONObject c=list.optJSONObject(i);if(c==null)continue;String lang=c.optString("lan","");if(lang.isEmpty())continue;
                        String sub=MainActivity.apiBase()+"/api/stream/"+URLEncoder.encode(subjectId,"UTF-8")+"/subtitles/"+URLEncoder.encode(lang,"UTF-8")+"?detail_path="+URLEncoder.encode(slug,"UTF-8")+"&se="+season+"&ep="+episode;
                        subtitles.add(new MediaItem.SubtitleConfiguration.Builder(Uri.parse(sub)).setMimeType(MimeTypes.TEXT_VTT).setLanguage(lang).setSelectionFlags(C.SELECTION_FLAG_DEFAULT).build());}
                }catch(Exception ignored){}
                MediaItem item=new MediaItem.Builder().setUri(Uri.parse(nextUrl)).setSubtitleConfigurations(subtitles).build();
                runOnUiThread(()->{url=nextUrl;if(player!=null){player.setMediaItem(item);player.prepare();player.play();}downloadButton.setEnabled(true);downloadButton.setText("↓  DOWNLOAD");if(showToast)Toast.makeText(this,"Season "+season+" · Episode "+episode,Toast.LENGTH_SHORT).show();});
            }catch(Exception e){runOnUiThread(()->{downloadButton.setEnabled(true);downloadButton.setText("↓  DOWNLOAD");Toast.makeText(this,e.getMessage(),Toast.LENGTH_LONG).show();});}
        });
    }
    private void toggleSaved(){
        SharedPreferences prefs=getSharedPreferences("zxh_saver",MODE_PRIVATE);isSaved=!isSaved;
        prefs.edit().putBoolean("saved_"+slug,isSaved).apply();saveButton.setText(isSaved?"♥  MY LIST":"♡  MY LIST");
        Toast.makeText(this,isSaved?"Added to My List":"Removed from My List",Toast.LENGTH_SHORT).show();
    }
    private void toggleFullscreen(){
        fullscreen=!fullscreen;
        if(fullscreen){getWindow().addFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);fullscreenButton.setText("✕");}
        else{getWindow().clearFlags(WindowManager.LayoutParams.FLAG_FULLSCREEN);fullscreenButton.setText("⛶");}
    }
    private void downloadVideo(){
        try{
            if(url==null||url.isEmpty())throw new Exception("Video is not ready");
            DownloadManager.Request request=new DownloadManager.Request(Uri.parse(url));
            String safe=(title==null?"ZXH-SAVER":title).replaceAll("[^a-zA-Z0-9._ -]","").trim();
            String file=seasons.length()>0?safe+"-S"+selectedSeason+"E"+selectedEpisode+".mp4":safe+".mp4";
            request.setTitle(file);request.setDescription("Downloading with ZXH SAVER");request.setMimeType("video/mp4");
            request.setNotificationVisibility(DownloadManager.Request.VISIBILITY_VISIBLE_NOTIFY_COMPLETED);
            request.setDestinationInExternalPublicDir(Environment.DIRECTORY_DOWNLOADS,"ZXH-SAVER/"+file);
            request.addRequestHeader("User-Agent","ZXH-SAVER/1.0 Android");
            DownloadManager manager=(DownloadManager)getSystemService(Context.DOWNLOAD_SERVICE);manager.enqueue(request);
            Toast.makeText(this,"Download queued. Check Downloads.",Toast.LENGTH_LONG).show();
        }catch(Exception e){Toast.makeText(this,"Download could not start: "+e.getMessage(),Toast.LENGTH_LONG).show();}
    }
    @Override protected void onStop(){super.onStop();if(player!=null)player.pause();}
    @Override protected void onDestroy(){super.onDestroy();if(player!=null){player.release();player=null;}io.shutdown();}
}
