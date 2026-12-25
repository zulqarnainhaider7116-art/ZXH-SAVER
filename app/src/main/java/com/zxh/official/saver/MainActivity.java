package com.zxh.official.saver;

import android.app.DownloadManager;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.graphics.Color;
import android.graphics.Bitmap;
import android.graphics.BitmapFactory;
import android.util.LruCache;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.view.Gravity;
import android.view.View;
import android.view.inputmethod.EditorInfo;
import android.widget.EditText;
import android.widget.ImageView;
import android.widget.LinearLayout;
import android.widget.ProgressBar;
import android.widget.ScrollView;
import android.widget.TextView;
import android.widget.Toast;
import androidx.appcompat.app.AppCompatActivity;
import com.google.android.material.button.MaterialButton;
import com.google.android.material.card.MaterialCardView;
import org.json.JSONArray;
import org.json.JSONObject;
import java.net.HttpURLConnection;
import java.net.URL;
import java.net.URLEncoder;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

public class MainActivity extends AppCompatActivity {
    private static final String API = "https://zxh-moviebox-api.vercel.app";
    private final ExecutorService io = Executors.newFixedThreadPool(2);
    private final ExecutorService imageIo = Executors.newSingleThreadExecutor();
    private final LruCache<String, Bitmap> imageCache = new LruCache<String, Bitmap>(8 * 1024 * 1024) {
        @Override protected int sizeOf(String key, Bitmap value) { return value.getByteCount(); }
    };
    private int imageRequests = 0;
    private LinearLayout content, root;
    private EditText search;
    private ProgressBar progress;
    private String activeTab = "home";
    private JSONArray currentItems = new JSONArray();
    private SharedPreferences prefs;

    @Override protected void onCreate(Bundle state) {
        super.onCreate(state);
        prefs = getSharedPreferences("zxh_saver", MODE_PRIVATE);
        buildUi();
        load("/home/all", "items");
    }

    private int dp(float n) { return (int)(n * getResources().getDisplayMetrics().density + .5f); }
    private GradientDrawable shape(int color, int radius) {
        GradientDrawable d = new GradientDrawable(); d.setColor(color); d.setCornerRadius(dp(radius)); return d;
    }
    private TextView text(String value, int size, int color, boolean bold) {
        TextView t = new TextView(this); t.setText(value); t.setTextSize(size); t.setTextColor(color);
        if (bold) t.setTypeface(Typeface.DEFAULT, Typeface.BOLD); return t;
    }
    private MaterialButton button(String label) {
        MaterialButton b = new MaterialButton(this); b.setText(label); b.setTextSize(12);
        b.setCornerRadius(dp(18)); b.setInsetTop(0); b.setInsetBottom(0);
        b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(Color.rgb(225,235,228)));
        b.setTextColor(Color.rgb(54,83,68)); return b;
    }

    private void buildUi() {
        root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL);
        root.setPadding(dp(18), dp(18), dp(18), 0); root.setBackgroundColor(Color.rgb(244,247,243));
        setContentView(root);
        LinearLayout header = new LinearLayout(this); header.setGravity(Gravity.CENTER_VERTICAL);
        TextView logo = text("ZXH", 27, Color.rgb(49,77,63), true);
        TextView saver = text(" SAVER", 18, Color.rgb(105,130,115), true);
        header.addView(logo); header.addView(saver);
        View spacer = new View(this); header.addView(spacer, new LinearLayout.LayoutParams(0,1,1));
        TextView live = text("●  LIVE API", 10, Color.rgb(66,125,88), true);
        live.setPadding(dp(10),dp(7),dp(10),dp(7)); live.setBackground(shape(Color.rgb(226,239,228),30));
        header.addView(live); root.addView(header);

        TextView headline = text("Your next watch\nis one tap away.", 26, Color.rgb(42,62,51), true);
        headline.setPadding(0,dp(22),0,dp(14)); root.addView(headline);
        LinearLayout searchRow = new LinearLayout(this); searchRow.setGravity(Gravity.CENTER_VERTICAL);
        search = new EditText(this); search.setSingleLine(true); search.setTextSize(14);
        search.setHint("Search movies, series & anime"); search.setPadding(dp(14),0,dp(12),0);
        search.setBackground(shape(Color.WHITE,18)); search.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        searchRow.addView(search,new LinearLayout.LayoutParams(0,dp(50),1));
        MaterialButton go=button("SEARCH"); LinearLayout.LayoutParams gp=new LinearLayout.LayoutParams(dp(94),dp(48)); gp.leftMargin=dp(8);
        searchRow.addView(go,gp); go.setOnClickListener(v -> doSearch());
        search.setOnEditorActionListener((v,action,event)->{ if(action==EditorInfo.IME_ACTION_SEARCH){doSearch();return true;} return false;});
        root.addView(searchRow);

        ScrollView navScroll = new ScrollView(this); navScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout nav = new LinearLayout(this); nav.setPadding(0,dp(14),0,dp(12));
        String[][] tabs={{"Home","home"},{"Movies","movies"},{"Series","tv-series"},{"Anime","animation"},{"Saved","saved"}};
        for(String[] tab:tabs){ MaterialButton b=button(tab[0]); LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(-2,dp(38)); p.rightMargin=dp(8); nav.addView(b,p);
            b.setOnClickListener(v->selectTab(tab[1])); }
        navScroll.addView(nav); root.addView(navScroll);
        progress=new ProgressBar(this); progress.setVisibility(View.GONE); root.addView(progress);
        ScrollView scroller=new ScrollView(this); scroller.setFillViewport(true);
        content=new LinearLayout(this); content.setOrientation(LinearLayout.VERTICAL); content.setPadding(0,dp(4),0,dp(24));
        scroller.addView(content); root.addView(scroller,new LinearLayout.LayoutParams(-1,0,1));
        TextView footer=text("ZXH-OFFICIAL  •  Made for your screen",10,Color.rgb(132,148,137),false);
        footer.setGravity(Gravity.CENTER); footer.setPadding(0,dp(8),0,dp(12)); root.addView(footer);
    }

    private void selectTab(String tab) {
        activeTab=tab;
        if(tab.equals("saved")) { showSaved(); return; }
        String path=tab.equals("home")?"/home/all":"/"+tab+"?page=1";
        load(path,"items");
    }
    private void doSearch() {
        String q=search.getText().toString().trim(); if(q.isEmpty()) return;
        try { load("/search?q="+URLEncoder.encode(q,"UTF-8")+"&page=1","items"); }
        catch(Exception e){ toast("Search could not start"); }
    }
    private void load(String path,String key) {
        progress.setVisibility(View.VISIBLE);
        String cacheKey = "api_cache_" + path.hashCode();
        String cached = prefs.getString(cacheKey, null);
        if (cached != null) {
            try {
                JSONArray oldItems = new JSONObject(cached).optJSONArray(key);
                if (oldItems != null) { currentItems = oldItems; render(oldItems); }
            } catch (Exception ignored) {}
        } else {
            content.removeAllViews();
        }
        io.execute(()->{
            try {
                JSONObject result=ApiClient.get(API+path);
                String raw = result.toString();
                if (raw.length() < 300000) prefs.edit().putString(cacheKey, raw).apply();
                JSONArray items=result.optJSONArray(key);
                if(items==null) items=new JSONArray();
                JSONArray finalItems=items;
                runOnUiThread(()->{progress.setVisibility(View.GONE); currentItems=finalItems; render(finalItems);});
            } catch(Exception e){ runOnUiThread(()->{progress.setVisibility(View.GONE); if (cached == null) showMessage("Connection issue","No cached results. Check connection and retry."); else toast("Showing saved results — refresh failed");}); }
        });
    }
    private void render(JSONArray items) {
        imageRequests = 0;
        content.removeAllViews();
        if(items.length()==0){showMessage("Nothing here yet","Try another category or search.");return;}
        TextView section=text(activeTab.equals("home")?"Picked for you":activeTab.replace("-"," ").toUpperCase(),15,Color.rgb(56,79,64),true);
        section.setPadding(dp(2),dp(8),0,dp(12)); content.addView(section);
        for(int i=0;i<items.length();i++){ JSONObject item=items.optJSONObject(i); if(item!=null) addItem(item); }
    }
    private void addItem(JSONObject item) {
        String title=item.optString("name",item.optString("title","Untitled"));
        String slug=item.optString("slug",""); String id=item.optString("subject_id","");
        String poster=item.optString("poster_url","");
        MaterialCardView card=new MaterialCardView(this); card.setRadius(dp(20)); card.setCardElevation(dp(1));
        card.setCardBackgroundColor(Color.WHITE); card.setStrokeColor(Color.rgb(231,238,231)); card.setStrokeWidth(dp(1));
        LinearLayout row=new LinearLayout(this); row.setGravity(Gravity.CENTER_VERTICAL); row.setPadding(dp(10),dp(10),dp(10),dp(10));
        ImageView image=new ImageView(this); image.setScaleType(ImageView.ScaleType.CENTER_CROP); image.setBackground(shape(Color.rgb(231,238,232),12));
        row.addView(image,new LinearLayout.LayoutParams(dp(82),dp(112)));
        if(!poster.isEmpty() && imageRequests < 18) { imageRequests++; loadImage(poster,image); }
        LinearLayout info=new LinearLayout(this); info.setOrientation(LinearLayout.VERTICAL); info.setPadding(dp(12),0,dp(6),0);
        info.addView(text(title,15,Color.rgb(45,65,52),true));
        String meta=item.optString("year",""); String rating=item.optString("rating","");
        TextView sub=text((meta.isEmpty()?"Movie":meta)+(rating.isEmpty()?"":"  •  ★ "+rating),11,Color.rgb(125,143,130),false);
        sub.setPadding(0,dp(6),0,dp(9)); info.addView(sub);
        LinearLayout actions=new LinearLayout(this);
        MaterialButton play=button("OPEN"); actions.addView(play,new LinearLayout.LayoutParams(dp(84),dp(36)));
        MaterialButton save=button(prefs.getBoolean("saved_"+slug,false)?"SAVED":"SAVE");
        LinearLayout.LayoutParams sp=new LinearLayout.LayoutParams(dp(76),dp(36)); sp.leftMargin=dp(6); actions.addView(save,sp);
        info.addView(actions); row.addView(info,new LinearLayout.LayoutParams(0,-2,1)); card.addView(row);
        LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-1,-2); cp.bottomMargin=dp(12); content.addView(card,cp);
        play.setOnClickListener(v->openItem(item));
        save.setOnClickListener(v->{boolean now=!prefs.getBoolean("saved_"+slug,false);prefs.edit().putBoolean("saved_"+slug,now).putString("item_"+slug,item.toString()).apply();save.setText(now?"SAVED":"SAVE");toast(now?"Saved to your library":"Removed from saved");});
    }
    private void openItem(JSONObject item) {
        String slug=item.optString("slug",""); String id=item.optString("subject_id","");
        if(slug.isEmpty()||id.isEmpty()){toast("This title has no playable ID");return;}
        progress.setVisibility(View.VISIBLE);
        io.execute(()->{
            try {
                String detailUrl=API+"/detail/"+URLEncoder.encode(slug,"UTF-8");
                JSONObject detail=ApiClient.get(detailUrl);
                String path=API+"/api/stream/"+URLEncoder.encode(id,"UTF-8")+"?detail_path="+URLEncoder.encode(slug,"UTF-8")+"&se=1&ep=1";
                JSONObject stream=ApiClient.get(path); JSONArray sources=stream.optJSONArray("sources");
                if(!stream.optBoolean("has_resource")||sources==null||sources.length()==0) throw new Exception("No playable source available");
                String proxy=API+"/api/stream/"+URLEncoder.encode(id,"UTF-8")+"/proxy?detail_path="+URLEncoder.encode(slug,"UTF-8")+"&se=1&ep=1&res=best";
                prefs.edit().putString("last_title",item.optString("name","ZXH SAVER")).putString("last_slug",slug).putString("last_id",id).apply();
                runOnUiThread(()->{progress.setVisibility(View.GONE);Intent intent=new Intent(this,PlayerActivity.class);intent.putExtra("title",item.optString("name","Now playing"));intent.putExtra("url",proxy);intent.putExtra("slug",slug);intent.putExtra("subject_id",id);startActivity(intent);});
            } catch(Exception e){runOnUiThread(()->{progress.setVisibility(View.GONE);toast("Playback unavailable: "+e.getMessage());});}
        });
    }
    private void showSaved() {
        content.removeAllViews(); int count=0;
        for(String key:prefs.getAll().keySet()) if(key.startsWith("item_")) {
            try {JSONObject item=new JSONObject(prefs.getString(key,"{}"));addItem(item);count++;}catch(Exception ignored){}
        }
        if(count==0) showMessage("Your library is empty","Tap SAVE on any title to keep it here.");
    }
    private void showMessage(String title,String message) {
        content.removeAllViews(); TextView t=text(title,18,Color.rgb(54,78,63),true); t.setPadding(dp(4),dp(35),0,dp(8));content.addView(t);
        TextView m=text(message,13,Color.rgb(119,139,124),false);content.addView(m);
    }
    private void loadImage(String url,ImageView target) {
        Bitmap cached = imageCache.get(url);
        if (cached != null) { target.setImageBitmap(cached); return; }
        target.setTag(url);
        imageIo.execute(()->{
            HttpURLConnection connection = null;
            try {
                connection=(HttpURLConnection)new URL(url).openConnection();
                connection.setConnectTimeout(5000); connection.setReadTimeout(7000);
                connection.setInstanceFollowRedirects(true);
                connection.setRequestProperty("User-Agent","ZXH-SAVER/1.0 Android");
                Bitmap bitmap;
                try (java.io.InputStream in = connection.getInputStream()) {
                    BitmapFactory.Options options = new BitmapFactory.Options();
                    options.inSampleSize = 2;
                    bitmap = BitmapFactory.decodeStream(in, null, options);
                }
                if(bitmap!=null) {
                    imageCache.put(url, bitmap);
                    runOnUiThread(()->{if(url.equals(target.getTag())) target.setImageBitmap(bitmap);});
                }
            } catch(Exception ignored) {
            } finally { if(connection!=null) connection.disconnect(); }
        });
    }

    @Override protected void onDestroy() {
        super.onDestroy();
        io.shutdown();
        imageIo.shutdown();
    }
    private void toast(String s){Toast.makeText(this,s,Toast.LENGTH_SHORT).show();}
    static String apiBase(){return API;}
}
