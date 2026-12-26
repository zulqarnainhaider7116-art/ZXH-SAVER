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
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(Color.rgb(238,242,247));
        setContentView(root);

        LinearLayout header = new LinearLayout(this);
        header.setGravity(Gravity.CENTER_VERTICAL);
        header.setPadding(dp(14),dp(9),dp(12),dp(9));
        header.setBackground(shape(Color.rgb(246,248,252),30));
        header.setElevation(dp(7));
        LinearLayout.LayoutParams headerParams = new LinearLayout.LayoutParams(-1,-2);
        headerParams.setMargins(dp(12),dp(12),dp(12),dp(10));

        TextView mark = text("▶",15,Color.WHITE,true);
        mark.setGravity(Gravity.CENTER);
        mark.setBackground(shape(Color.rgb(228,114,89),dp(15)));
        header.addView(mark,new LinearLayout.LayoutParams(dp(36),dp(36)));
        LinearLayout brand = new LinearLayout(this);
        brand.setGravity(Gravity.CENTER_VERTICAL);
        TextView cine = text("Cine",19,Color.rgb(36,44,61),true);
        TextView box = text("Box",19,Color.rgb(228,114,89),true);
        brand.addView(cine); brand.addView(box);
        LinearLayout.LayoutParams brandParams=new LinearLayout.LayoutParams(-2,-2);
        brandParams.leftMargin=dp(8);
        header.addView(brand,brandParams);

        search = new EditText(this);
        search.setSingleLine(true);
        search.setTextSize(11);
        search.setHint("Search...");
        search.setPadding(dp(10),0,dp(8),0);
        search.setBackground(shape(Color.rgb(232,237,245),24));
        search.setImeOptions(EditorInfo.IME_ACTION_SEARCH);
        LinearLayout.LayoutParams searchParams=new LinearLayout.LayoutParams(0,dp(38),1);
        searchParams.leftMargin=dp(9);
        searchParams.rightMargin=dp(7);
        header.addView(search,searchParams);
        search.setOnEditorActionListener((v,a,e)->{if(a==EditorInfo.IME_ACTION_SEARCH){doSearch();return true;}return false;});

        MaterialButton myList=button("♡");
        myList.setTextSize(15);
        LinearLayout.LayoutParams listParams=new LinearLayout.LayoutParams(dp(42),dp(38));
        header.addView(myList,listParams);
        myList.setOnClickListener(v->selectTab("saved"));
        root.addView(header,headerParams);

        progress=new ProgressBar(this);
        progress.setVisibility(View.GONE);
        LinearLayout.LayoutParams pp=new LinearLayout.LayoutParams(-2,dp(3));
        pp.gravity=Gravity.CENTER;
        root.addView(progress,pp);

        ScrollView scroller=new ScrollView(this);
        scroller.setFillViewport(true);
        content=new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(0,dp(4),0,dp(24));
        scroller.addView(content);
        root.addView(scroller,new LinearLayout.LayoutParams(-1,0,1));

        LinearLayout bottom=new LinearLayout(this);
        bottom.setGravity(Gravity.CENTER);
        bottom.setPadding(dp(7),dp(8),dp(7),dp(10));
        bottom.setBackground(shape(Color.rgb(246,248,252),30));
        bottom.setElevation(dp(8));
        String[][] tabs={{"◉\nAll","home"},{"▣\nMovies","movies"},{"▤\nSeries","tv-series"},{"✦\nAnime","animation"},{"♡\nList","saved"}};
        for(String[] tab:tabs){
            TextView item=text(tab[0],10,Color.rgb(90,101,125),true);
            item.setGravity(Gravity.CENTER);
            LinearLayout.LayoutParams p=new LinearLayout.LayoutParams(0,dp(46),1);
            bottom.addView(item,p);
            item.setOnClickListener(v->selectTab(tab[1]));
        }
        LinearLayout.LayoutParams bp=new LinearLayout.LayoutParams(-1,-2);
        bp.setMargins(dp(12),dp(4),dp(12),dp(8));
        root.addView(bottom,bp);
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
        showMessage("Trending Now","Loading movies, series and anime…");
        io.execute(()->{
            JSONArray items=new JSONArray();
            try {
                JSONObject response=ApiClient.get(API+"/home/all");
                items=response.optJSONArray("items");
                if(items==null) items=new JSONArray();
            } catch(Exception ignored) {}
            JSONArray result=items;
            runOnUiThread(()->{
                progress.setVisibility(View.GONE);
                currentItems=result;
                render(result);
            });
        });
    }
    private void addHomeSection(String title,String subtitle,JSONArray items,int limit) {
        addCatalogGrid(items,limit);
    }
    private void addCatalogGrid(JSONArray items,int limit) {
        if(items==null || items.length()==0) return;
        int screen=getResources().getDisplayMetrics().widthPixels;
        int cardWidth=(screen-dp(48))/2;
        LinearLayout row=null;
        int shown=0;
        for(int i=0;i<items.length() && shown<limit;i++){
            JSONObject item=items.optJSONObject(i);
            if(item==null) continue;
            if(shown%2==0){
                row=new LinearLayout(this);
                row.setGravity(Gravity.TOP);
                row.setPadding(dp(16),0,dp(16),dp(14));
                content.addView(row);
            }
            addPosterCard(row,item,cardWidth);
            shown++;
        }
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
        imageRequests=0;
        content.removeAllViews();
        if(items.length()==0){
            showMessage("No results found","Try another movie, series or anime title.");
            return;
        }
        JSONObject featured=items.optJSONObject(0);
        if(!activeTab.equals("saved") && featured!=null) addFeatured(featured);

        LinearLayout catalogHead=new LinearLayout(this);
        catalogHead.setOrientation(LinearLayout.VERTICAL);
        catalogHead.setPadding(dp(18),dp(18),dp(18),dp(10));
        String heading=activeTab.equals("home")?"Trending Now":activeTab.replace("-"," ").equals("tv series")?"Series":activeTab.replace("-"," ").toUpperCase();
        catalogHead.addView(text(heading,24,Color.rgb(36,44,61),true));
        TextView sub=text("Movies, series and anime to watch next.",12,Color.rgb(90,101,125),false);
        sub.setPadding(0,dp(4),0,dp(12));
        catalogHead.addView(sub);
        content.addView(catalogHead);

        HorizontalScrollView filtersScroll=new HorizontalScrollView(this);
        filtersScroll.setHorizontalScrollBarEnabled(false);
        LinearLayout filters=new LinearLayout(this);
        filters.setPadding(dp(16),0,dp(16),dp(16));
        String[][] choices={{"All","home"},{"Movies","movies"},{"Series","tv-series"},{"Anime","animation"}};
        for(String[] choice:choices){
            MaterialButton chip=button(choice[0]);
            chip.setCornerRadius(dp(22));
            chip.setTextColor(activeTab.equals(choice[1])?Color.WHITE:Color.rgb(90,101,125));
            chip.setBackgroundTintList(android.content.res.ColorStateList.valueOf(activeTab.equals(choice[1])?Color.rgb(74,93,140):Color.rgb(246,248,252)));
            LinearLayout.LayoutParams cp=new LinearLayout.LayoutParams(-2,dp(38));
            cp.rightMargin=dp(9);
            filters.addView(chip,cp);
            chip.setOnClickListener(v->selectTab(choice[1]));
        }
        filtersScroll.addView(filters);
        content.addView(filtersScroll);

        addCatalogGrid(items,Math.min(items.length(),24));
    }
    private void addFeatured(JSONObject item) {
        if(item==null) return;
        String title=item.optString("name",item.optString("title","Featured"));
        String poster=item.optString("backdrop_url",item.optString("poster_url",""));
        String year=item.optString("year","");
        String rating=item.optString("rating","");
        String overview=item.optString("overview",item.optString("description","Discover this title on ZXH SAVER."));
        MaterialCardView shell=new MaterialCardView(this);
        shell.setRadius(dp(32));
        shell.setCardElevation(dp(5));
        shell.setCardBackgroundColor(Color.rgb(246,248,252));
        shell.setStrokeColor(Color.rgb(255,255,255));
        shell.setStrokeWidth(dp(1));
        shell.setContentPadding(dp(9),dp(9),dp(9),dp(9));

        FrameLayout hero=new FrameLayout(this);
        hero.setBackground(shape(Color.rgb(36,44,61),25));
        hero.setClipToOutline(true);
        int heroHeight=dp(390);
        ImageView image=new ImageView(this);
        image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        hero.addView(image,new FrameLayout.LayoutParams(-1,heroHeight));
        if(!poster.isEmpty()&&imageRequests<45){imageRequests++;loadImage(poster,image);}

        View leftShade=new View(this);
        android.graphics.drawable.GradientDrawable leftGradient=new android.graphics.drawable.GradientDrawable(
            android.graphics.drawable.GradientDrawable.Orientation.LEFT_RIGHT,
            new int[]{0xE61E293B,0x8C1E293B,0x001E293B});
        leftShade.setBackground(leftGradient);
        hero.addView(leftShade,new FrameLayout.LayoutParams(-1,-1));
        View bottomShade=new View(this);
        android.graphics.drawable.GradientDrawable bottomGradient=new android.graphics.drawable.GradientDrawable(
            android.graphics.drawable.GradientDrawable.Orientation.TOP_BOTTOM,
            new int[]{0x001E293B,0x991E293B});
        bottomShade.setBackground(bottomGradient);
        hero.addView(bottomShade,new FrameLayout.LayoutParams(-1,-1));

        LinearLayout details=new LinearLayout(this);
        details.setOrientation(LinearLayout.VERTICAL);
        details.setGravity(Gravity.BOTTOM);
        details.setPadding(dp(17),dp(20),dp(17),dp(19));
        TextView badge=text(item.optString("badge","FEATURED").toUpperCase()+"  ·  FEATURED",10,Color.rgb(228,114,89),true);
        badge.setPadding(dp(10),dp(6),dp(10),dp(6));
        badge.setBackground(shape(Color.WHITE,18));
        LinearLayout.LayoutParams badgeParams=new LinearLayout.LayoutParams(-2,-2);
        badgeParams.bottomMargin=dp(10);
        details.addView(badge);
        TextView name=text(title,27,Color.WHITE,true);
        name.setMaxLines(2);
        details.addView(name);
        TextView meta=text((year.isEmpty()?"":year+"     ")+(rating.isEmpty()?"":"★  "+rating),12,Color.WHITE,true);
        meta.setPadding(0,dp(7),0,0);
        details.addView(meta);
        TextView desc=text(overview,12,Color.WHITE,false);
        desc.setMaxLines(3);
        desc.setPadding(0,dp(8),0,0);
        details.addView(desc);

        LinearLayout actions=new LinearLayout(this);
        actions.setGravity(Gravity.CENTER_VERTICAL);
        actions.setPadding(0,dp(15),0,0);
        MaterialButton watch=button("▶  WATCH");
        actions.addView(watch,new LinearLayout.LayoutParams(dp(122),dp(42)));
        MaterialButton save=button(prefs.getBoolean("saved_"+item.optString("slug",""),false)?"♥  SAVED":"♡  MY LIST");
        save.setBackgroundTintList(android.content.res.ColorStateList.valueOf(Color.WHITE));
        save.setTextColor(Color.rgb(36,44,61));
        LinearLayout.LayoutParams saveParams=new LinearLayout.LayoutParams(dp(112),dp(42));
        saveParams.leftMargin=dp(9);
        actions.addView(save,saveParams);
        watch.setOnClickListener(v->openItem(item));
        save.setOnClickListener(v->{
            String slug=item.optString("slug","");
            boolean now=!prefs.getBoolean("saved_"+slug,false);
            prefs.edit().putBoolean("saved_"+slug,now).putString("item_"+slug,item.toString()).apply();
            save.setText(now?"♥  SAVED":"♡  MY LIST");
            toast(now?"Added to My List":"Removed from My List");
        });
        details.addView(actions);
        FrameLayout.LayoutParams detailParams=new FrameLayout.LayoutParams(-1,-1,Gravity.BOTTOM);
        hero.addView(details,detailParams);
        shell.addView(hero);
        LinearLayout.LayoutParams shellParams=new LinearLayout.LayoutParams(-1,-2);
        shellParams.setMargins(dp(14),dp(8),dp(14),dp(7));
        content.addView(shell,shellParams);
    }
    private void addPosterCard(LinearLayout parent,JSONObject item) {
        int width=(getResources().getDisplayMetrics().widthPixels-dp(48))/2;
        addPosterCard(parent,item,width);
    }
    private void addPosterCard(LinearLayout parent,JSONObject item,int width) {
        String title=item.optString("name",item.optString("title","Untitled"));
        String poster=item.optString("poster_url","");
        String slug=item.optString("slug","");
        MaterialCardView card=new MaterialCardView(this);
        card.setRadius(dp(24));
        card.setCardElevation(dp(5));
        card.setCardBackgroundColor(Color.rgb(246,248,252));
        card.setStrokeColor(Color.rgb(255,255,255));
        card.setStrokeWidth(dp(1));

        LinearLayout column=new LinearLayout(this);
        column.setOrientation(LinearLayout.VERTICAL);
        column.setPadding(dp(7),dp(7),dp(7),dp(8));
        FrameLayout posterFrame=new FrameLayout(this);
        posterFrame.setBackground(shape(Color.rgb(232,237,245),18));
        posterFrame.setClipToOutline(true);
        ImageView image=new ImageView(this);
        image.setScaleType(ImageView.ScaleType.CENTER_CROP);
        posterFrame.addView(image,new FrameLayout.LayoutParams(-1,-1));
        if(!poster.isEmpty() && imageRequests<45){imageRequests++;loadImage(poster,image);}

        TextView category=text(item.optString("badge","FEATURED").toUpperCase(),9,Color.rgb(74,93,140),true);
        category.setPadding(dp(8),dp(5),dp(8),dp(5));
        category.setBackground(shape(Color.rgb(255,255,255),14));
        FrameLayout.LayoutParams badgeParams=new FrameLayout.LayoutParams(-2,-2,Gravity.TOP|Gravity.LEFT);
        badgeParams.setMargins(dp(7),dp(7),0,0);
        posterFrame.addView(category,badgeParams);

        TextView save=text(prefs.getBoolean("saved_"+slug,false)?"♥":"＋",17,Color.rgb(228,114,89),true);
        save.setGravity(Gravity.CENTER);
        save.setBackground(shape(Color.rgb(255,255,255),18));
        FrameLayout.LayoutParams saveParams=new FrameLayout.LayoutParams(dp(32),dp(32),Gravity.TOP|Gravity.RIGHT);
        saveParams.setMargins(0,dp(7),dp(7),0);
        posterFrame.addView(save,saveParams);
        save.setOnClickListener(v->{
            boolean now=!prefs.getBoolean("saved_"+slug,false);
            prefs.edit().putBoolean("saved_"+slug,now).putString("item_"+slug,item.toString()).apply();
            save.setText(now?"♥":"＋");
            toast(now?"Added to My List":"Removed from My List");
        });

        column.addView(posterFrame,new LinearLayout.LayoutParams(width-dp(14),(int)((width-dp(14))*1.42f)));
        TextView name=text(title,13,Color.rgb(36,44,61),true);
        name.setMaxLines(2);
        name.setPadding(dp(5),dp(9),dp(5),dp(3));
        column.addView(name);
        String year=item.optString("year","");
        String rating=item.optString("rating","");
        TextView meta=text((year.isEmpty()?"":year)+(rating.isEmpty()?"":"   ★ "+rating),11,Color.rgb(90,101,125),false);
        meta.setPadding(dp(5),dp(2),dp(5),dp(2));
        column.addView(meta);
        card.addView(column);
        LinearLayout.LayoutParams params=new LinearLayout.LayoutParams(width,-2);
        params.rightMargin=dp(12);
        parent.addView(card,params);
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
