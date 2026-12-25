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
import android.widget.FrameLayout;
import android.widget.HorizontalScrollView;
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
        loadHome();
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
        b.setBackgroundTintList(android.content.res.ColorStateList.valueOf(Color.rgb(228,114,89)));
        b.setTextColor(Color.WHITE); return b;
    }

    private void buildUi() {
        root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.rgb(238,242,247));
        setContentView(root);
        LinearLayout header = new LinearLayout(this); header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(18),dp(12),dp(18),dp(12));
        header.setBackground(shape(Color.rgb(246,248,252),30));
        header.setElevation(dp(5));
        LinearLayout.LayoutParams headerParams=new LinearLayout.LayoutParams(-1,-2);
        headerParams.setMargins(dp(12),dp(12),dp(12),dp(10));
        TextView logo=text("ZXH",25,Color.rgb(36,44,61),true);
        TextView brand=text(" CINEBOX",16,Color.rgb(228,114,89),true);
        header.addView(logo); header.addView(brand);
        View gap=new View(this); header.addView(gap,new LinearLayout.LayoutParams(0,1,1));
        MaterialButton myList=button("MY LIST"); header.addView(myList,new LinearLayout.LayoutParams(dp(92),dp(36)));
        myList.setOnClickListener(v->selectTab("saved"));
        root.addView(header,headerParams);

        LinearLayout searchRow=new LinearLayout(this); searchRow.setGravity(Gravity.CENTER_VERTICAL);
        searchRow.setPadding(dp(18),0,dp(18),dp(8));
        search=new EditText(this); search.setSingleLine(true); search.setTextSize(14);
        search.setHint("Search movies, series & anime"); search.setPadding(dp(15),0,dp(12),0);
        search.setBackground(shape(Color.rgb(232,237,245),24)); search.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        searchRow.addView(search,new LinearLayout.LayoutParams(0,dp(46),1));
        MaterialButton go=button("SEARCH"); LinearLayout.LayoutParams gp=new LinearLayout.LayoutParams(dp(86),dp(44));gp.leftMargin=dp(8);
        searchRow.addView(go,gp);go.setOnClickListener(v->doSearch());
        search.setOnEditorActionListener((v,a,e)->{if(a==EditorInfo.IME_ACTION_SEARCH){doSearch();return true;}return false;});
        root.addView(searchRow);

        HorizontalScrollView filterScroll=new HorizontalScrollView(this);
        filterScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout filters=new LinearLayout(this);
        filters.setGravity(Gravity.CENTER_VERTICAL);
        filters.setPadding(dp(16),dp(2),dp(16),dp(10));
        String[][] filterTabs={{"All","home"},{"Movies","movies"},{"Series","tv-series"},{"Anime","animation"}};
        for(String[] tab:filterTabs){MaterialButton chip=button(tab[0]);chip.setCornerRadius(dp(22));LinearLayout.LayoutParams chipParams=new LinearLayout.LayoutParams(-2,dp(36));chipParams.rightMargin=dp(8);filters.addView(chip,chipParams);chip.setOnClickListener(v->selectTab(tab[1]));}
        filterScroll.addView(filters);root.addView(filterScroll);

        progress=new ProgressBar(this);progress.setVisibility(View.GONE);
        LinearLayout.LayoutParams pp=new LinearLayout.LayoutParams(-2,dp(3));pp.gravity=Gravity.CENTER;
        root.addView(progress,pp);
        ScrollView scroller=new ScrollView(this);scroller.setFillViewport(true);
        content=new LinearLayout(this);content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(0,dp(4),0,dp(18));scroller.addView(content);
        root.addView(scroller,new LinearLayout.LayoutParams(-1,0,1));

        LinearLayout bottom=new LinearLayout(this);bottom.setGravity(Gravity.CENTER);
        bottom.setPadding(dp(8),dp(8),dp(8),dp(10));bottom.setBackground(shape(Color.rgb(246,248,252),28));bottom.setElevation(dp(8));
        String[][] tabs={{"⌂\nHOME","home"},{"▣\nMOVIES","movies"},{"▤\nSERIES","tv-series"},{"✦\nANIME","animation"},{"♡\nLIST","saved"}};
        for(String[] tab:tabs){TextView item=text(tab[0],10,Color.rgb(90,101,125),true);item.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(48),1);bottom.addView(item,p);
            item.setOnClickListener(v->selectTab(tab[1]));}
        LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(-1,-2);bp.setMargins(dp(12),dp(4),dp(12),dp(8));root.addView(bottom,bp);
    }

    private void selectTab(String tab) {
        activeTab=tab;
        if(tab.equals("saved")) { showSaved(); return; }
        if(tab.equals("home")) { loadHome(); return; }
        String path="/"+tab+"?page=1";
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
    private void loadHome() {
        activeTab="home";
        progress.setVisibility(View.VISIBLE);
        content.removeAllViews();
        showMessage("Discover something great","Loading the latest movies, series and anime…");
        io.execute(()->{
            JSONArray trending=new JSONArray(), movies=new JSONArray(), series=new JSONArray(), anime=new JSONArray();
            try { trending=ApiClient.get(API+"/home/all").optJSONArray("items"); } catch(Exception ignored) {}
            try { movies=ApiClient.get(API+"/movies?page=1").optJSONArray("items"); } catch(Exception ignored) {}
            try { series=ApiClient.get(API+"/tv-series?page=1").optJSONArray("items"); } catch(Exception ignored) {}
            try { anime=ApiClient.get(API+"/animation?page=1").optJSONArray("items"); } catch(Exception ignored) {}
            JSONArray t=trending==null?new JSONArray():trending;
            JSONArray m=movies==null?new JSONArray():movies;
            JSONArray tv=series==null?new JSONArray():series;
            JSONArray a=anime==null?new JSONArray():anime;
            runOnUiThread(()->{
                progress.setVisibility(View.GONE);
                imageRequests=0;
                content.removeAllViews();
                if(t.length()==0 && m.length()==0 && tv.length()==0 && a.length()==0) {
                    showMessage("Unable to load CineBox","Check your connection and try again.");
                    return;
                }
                currentItems=t;
                if(t.length()>0) addFeatured(t.optJSONObject(0));
                addHomeSection("Trending Now","The titles everyone is talking about.",t,8);
                addHomeSection("Movies","Big-screen stories to watch next.",m,8);
                addHomeSection("Series","Your next series obsession starts here.",tv,8);
                addHomeSection("Anime","Animation, action and new worlds.",a,8);
                TextView footer=text("ZXH SAVER  •  MOVIES, SERIES & ANIME",10,Color.rgb(126,145,132),true);
                footer.setGravity(Gravity.CENTER);
                footer.setPadding(0,dp(24),0,dp(18));
                content.addView(footer);
            });
        });
    }
    private void addHomeSection(String title,String subtitle,JSONArray items,int limit) {
        if(items==null || items.length()==0) return;
        LinearLayout heading=new LinearLayout(this);
        heading.setOrientation(LinearLayout.VERTICAL);
        heading.setPadding(dp(18),dp(22),dp(18),dp(12));
        heading.addView(text(title,21,Color.rgb(36,44,61),true));
        TextView desc=text(subtitle,12,Color.rgb(90,101,125),false);
        desc.setPadding(0,dp(4),0,0); heading.addView(desc);
        content.addView(heading);
        int cardWidth=(getResources().getDisplayMetrics().widthPixels-dp(52))/2;
        LinearLayout gridRow=null;
        for(int i=0;i<Math.min(items.length(),limit);i++) {
            JSONObject item=items.optJSONObject(i);
            if(item==null) continue;
            if(i%2==0){gridRow=new LinearLayout(this);gridRow.setPadding(dp(16),0,dp(16),dp(12));gridRow.setGravity(Gravity.TOP);content.addView(gridRow);}
            addPosterCard(gridRow,item,cardWidth);
        }
    }
        private void render(JSONArray items) {
        imageRequests=0;content.removeAllViews();
        if(items.length()==0){showMessage("Nothing here yet","Try another category or search.");return;}
        if(activeTab.equals("home")) { addFeatured(items.optJSONObject(0)); addHomeSection("Trending Now","The titles everyone is talking about.",items,12); return; }
        TextView heading=text(activeTab.replace("-"," ").toUpperCase(),19,Color.rgb(36,44,61),true);
        heading.setPadding(dp(18),dp(18),0,dp(10));content.addView(heading);
        HorizontalScrollView rail=new HorizontalScrollView(this);rail.setHorizontalScrollBarEnabled(false);
        LinearLayout row=new LinearLayout(this);row.setPadding(dp(16),0,dp(16),dp(8));
        for(int i=0;i<Math.min(items.length(),24);i++){JSONObject item=items.optJSONObject(i);if(item!=null)addPosterCard(row,item);}
        rail.addView(row);content.addView(rail);
    }
    private void addFeatured(JSONObject item) {
        if(item==null) return;
        String title=item.optString("name",item.optString("title","Featured"));
        String poster=item.optString("backdrop_url",item.optString("poster_url",""));
        FrameLayout hero=new FrameLayout(this);
        hero.setBackground(shape(Color.rgb(36,44,61),28));
        hero.setClipToOutline(true);
        ImageView image=new ImageView(this);image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        hero.addView(image,new FrameLayout.LayoutParams(-1,dp(340)));
        if(!poster.isEmpty()&&imageRequests<30){imageRequests++;loadImage(poster,image);}
        View shade=new View(this);
        android.graphics.drawable.GradientDrawable overlay=new android.graphics.drawable.GradientDrawable(
            android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
            new int[]{0x22303B55,0xEE202A40});
        shade.setBackground(overlay);
        hero.addView(shade,new FrameLayout.LayoutParams(-1,-1));
        LinearLayout details=new LinearLayout(this);details.setOrientation(LinearLayout.VERTICAL);
        details.setGravity(Gravity.BOTTOM);details.setPadding(dp(18),dp(20),dp(18),dp(20));
        TextView eyebrow=text("FEATURED  •  ZXH SAVER",10,Color.WHITE,true);details.addView(eyebrow);
        TextView name=text(title,25,Color.WHITE,true);name.setPadding(0,dp(7),0,dp(5));details.addView(name);
        String meta=item.optString("year","");String rating=item.optString("rating","");
        details.addView(text((meta.isEmpty()?"":meta+"   ")+(rating.isEmpty()?"":"★ "+rating),12,Color.WHITE,false));
        LinearLayout actions=new LinearLayout(this);actions.setPadding(0,dp(14),0,0);
        MaterialButton watch=button("▶  WATCH");actions.addView(watch,new LinearLayout.LayoutParams(dp(126),dp(42)));
        MaterialButton trailer=button("TRAILER");LinearLayout.LayoutParams tp=new LinearLayout.LayoutParams(dp(104),dp(42));tp.leftMargin=dp(8);actions.addView(trailer,tp);
        watch.setOnClickListener(v->openItem(item));
        trailer.setOnClickListener(v->{String url=item.optString("trailer_url",item.optString("trailer",""));if(url.startsWith("http")){Intent i=new Intent(Intent.ACTION_VIEW,Uri.parse(url));startActivity(i);}else toast("Trailer is not available for this title");});
        details.addView(actions);
        FrameLayout.LayoutParams dpms=new FrameLayout.LayoutParams(-1,-2,Gravity.BOTTOM);
        hero.addView(details,dpms);
        LinearLayout.LayoutParams hp=new LinearLayout.LayoutParams(-1,-2);hp.setMargins(dp(14),dp(8),dp(14),dp(4));content.addView(hero,hp);
    }
        private void addPosterCard(LinearLayout parent,JSONObject item) {
        int width=(getResources().getDisplayMetrics().widthPixels-dp(52))/2;
        addPosterCard(parent,item,width);
    }
    private void addPosterCard(LinearLayout parent,JSONObject item,int width) {
        String title=item.optString("name",item.optString("title","Untitled"));
        String poster=item.optString("poster_url","");
        MaterialCardView card=new MaterialCardView(this);card.setRadius(dp(22));card.setCardElevation(dp(2));
        card.setCardBackgroundColor(Color.rgb(255,255,255));card.setStrokeColor(Color.rgb(255,255,255));card.setStrokeWidth(dp(1));
        LinearLayout column=new LinearLayout(this);column.setOrientation(LinearLayout.VERTICAL);
        ImageView image=new ImageView(this);image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        image.setBackground(shape(Color.rgb(232,237,245),18));
        column.addView(image,new LinearLayout.LayoutParams(width-dp(18),(int)((width-dp(18))*1.42f)));
        if(!poster.isEmpty()&&imageRequests<30){imageRequests++;loadImage(poster,image);}
        TextView label=text(title,13,Color.rgb(36,44,61),true);label.setMaxLines(2);label.setPadding(dp(9),dp(9),dp(9),dp(3));
        column.addView(label,new LinearLayout.LayoutParams(width-dp(18),-2));
        String year=item.optString("year","");String rating=item.optString("rating","");
        TextView meta=text((year.isEmpty()?"":year)+(rating.isEmpty()?"":"   ★ "+rating),11,Color.rgb(90,101,125),false);
        meta.setPadding(dp(9),dp(3),dp(9),dp(10));column.addView(meta);
        card.addView(column);
        LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(width,-2);p.rightMargin=dp(10);parent.addView(card,p);
        card.setOnClickListener(v->openItem(item));
    }
        private void addItem(JSONObject item) {
        String title=item.optString("name",item.optString("title","Untitled"));
        String slug=item.optString("slug",""); String id=item.optString("subject_id","");
        String poster=item.optString("poster_url","");
        MaterialCardView card=new MaterialCardView(this); card.setRadius(dp(20)); card.setCardElevation(dp(1));
        card.setCardBackgroundColor(Color.WHITE); card.setStrokeColor(Color.rgb(255,255,255)); card.setStrokeWidth(dp(1));
        LinearLayout row=new LinearLayout(this); row.setGravity(Gravity.CENTER_VERTICAL); row.setPadding(dp(10),dp(10),dp(10),dp(10));
        ImageView image=new ImageView(this); image.setScaleType(ImageView.ScaleType.CENTER_CROP); image.setBackground(shape(Color.rgb(238,242,247),12));
        row.addView(image,new LinearLayout.LayoutParams(dp(82),dp(112)));
        if(!poster.isEmpty() && imageRequests < 18) { imageRequests++; loadImage(poster,image); }
        LinearLayout info=new LinearLayout(this); info.setOrientation(LinearLayout.VERTICAL); info.setPadding(dp(12),0,dp(6),0);
        info.addView(text(title,15,Color.rgb(45,65,52),true));
        String meta=item.optString("year",""); String rating=item.optString("rating","");
        TextView sub=text((meta.isEmpty()?"Movie":meta)+(rating.isEmpty()?"":"  •  ★ "+rating),11,Color.rgb(130,143,168),false);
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
        TextView m=text(message,13,Color.rgb(90,101,125),false);content.addView(m);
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
