package com.evcar.launcher;

import android.appwidget.*;
import android.content.Context;
import android.content.pm.PackageManager;
import android.graphics.*;
import android.graphics.drawable.Drawable;
import android.text.*;
import android.view.*;
import android.view.inputmethod.InputMethodManager;
import android.widget.*;
import java.util.*;
import java.text.Normalizer;

/** Built-in EV panels and home screen widgets exposed by installed Android apps. */
final class WidgetPicker extends LinearLayout {
    interface Actions {
        void close();
        void apps();
        void clear();
        void choose(Apps.Item item);
        void bind(AppWidgetProviderInfo info);
    }
    private final Ui ui;
    private final Theme theme;
    private final Actions actions;
    private final LinearLayout sources;
    private final EditText search;
    private final GridView grid;
    private final TextView empty;
    private final List<Entry> catalog = new ArrayList<>(), visible = new ArrayList<>();
    private final Map<String,TextView> tabs = new LinkedHashMap<>();
    private final int tile, surface;
    private String selected = "EVLauncher";
    private int generation;
    private static final class Entry {
        String name, source, note, match;
        Apps.Item item;
        Drawable image;
        AppWidgetProviderInfo info;
        Entry(String label,String source,String note) {
            this.name=label; this.source=source; this.note=note;
            this.match=normalize(label+" "+note+" "+source);
        }
    }
    private static String normalize(String s) {
        return Normalizer.normalize(s.toLowerCase(Locale.ROOT),Normalizer.Form.NFD)
                .replaceAll("\\p{M}+","").replace('đ','d').trim();
    }
    private void local(Apps.Item item, String note) {
        Entry e = new Entry(item.label,"EVLauncher",note);
        e.item=item;
        catalog.add(e);
    }
    private TextView button(String label, int fg, int bg, Runnable tap) {
        TextView b = ui.text(label,15,fg);
        b.setGravity(Gravity.CENTER);
        b.setPadding(ui.dp(8),0,ui.dp(8),0);
        b.setBackground(ui.touch(bg,12));
        b.setFocusable(true);
        b.setOnClickListener(v -> tap.run());
        return b;
    }
    private LayoutParams gap(int width,int height,float weight) {
        LayoutParams p = new LayoutParams(width,height,weight);
        p.leftMargin = ui.dp(6);
        return p;
    }
    WidgetPicker(Context c, Theme t, int number, Actions listener) {
        super(c);
        theme=t; actions=listener; ui=new Ui(c,t);
        tile=Ui.mix(t.ink,t.pane,.065f);
        surface=Ui.mix(t.ink,t.pane,.04f);
        setOrientation(VERTICAL);
        setClickable(true);
        setFocusableInTouchMode(true);
        setBackground(ui.shape(t.pane,20));
        setPadding(ui.dp(12),ui.dp(6),ui.dp(12),ui.dp(10));
        LinearLayout top=new LinearLayout(c);
        top.setGravity(Gravity.CENTER_VERTICAL);
        TextView title=ui.text("Widget  ·  Ô "+number,19,t.ink);
        title.setSingleLine();
        title.setEllipsize(TextUtils.TruncateAt.END);
        title.setTypeface(Typeface.DEFAULT_BOLD);
        top.addView(title,new LayoutParams(0,-2,1));
        top.addView(button("Ứng dụng",t.onAccent,t.accent,actions::apps),gap(-2,ui.dp(42),0));
        top.addView(button("Xóa ô",t.ink,tile,actions::clear),gap(-2,ui.dp(42),0));
        TextView reload=button("↻",t.ink,tile,this::read);
        reload.setTextSize(24); reload.setContentDescription("Làm mới");
        top.addView(reload,gap(ui.dp(42),ui.dp(42),0));
        TextView x=button("×",t.ink,tile,actions::close);
        x.setTextSize(24); x.setContentDescription("Đóng");
        top.addView(x,gap(ui.dp(42),ui.dp(42),0));
        addView(top,new LayoutParams(-1,ui.dp(52)));
        LinearLayout body=new LinearLayout(c);
        addView(body,new LayoutParams(-1,0,1));
        ScrollView nav=new ScrollView(c);
        sources=new LinearLayout(c);
        sources.setOrientation(VERTICAL);
        nav.addView(sources);
        body.addView(nav,new LayoutParams(0,-1,.245f));
        LinearLayout right=new LinearLayout(c);
        right.setOrientation(VERTICAL);
        body.addView(right,gap(0,-1,.755f));
        search=new EditText(c);
        search.setTextSize(16);
        search.setTextColor(t.ink);
        search.setHint("Tìm widget…");
        search.setSingleLine();
        search.setHintTextColor(t.quiet);
        search.setBackground(ui.shape(tile,12));
        search.setPadding(ui.dp(14),0,ui.dp(14),0);
        search.setImeOptions(android.view.inputmethod.EditorInfo.IME_ACTION_SEARCH);
        search.setOnEditorActionListener((v,i,k) -> { hideKeyboard(); return true; });
        right.addView(search,new LayoutParams(-1,ui.dp(44)));
        empty=ui.text("Không tìm thấy widget",16,t.quiet);
        empty.setGravity(Gravity.CENTER);
        right.addView(empty,new LayoutParams(-1,0,1));
        grid=new GridView(c);
        grid.setNumColumns(GridView.AUTO_FIT);
        grid.setColumnWidth(ui.dp(138));
        grid.setStretchMode(GridView.STRETCH_COLUMN_WIDTH);
        grid.setHorizontalSpacing(ui.dp(8));
        grid.setVerticalSpacing(ui.dp(8));
        grid.setPadding(0,ui.dp(8),0,0);
        grid.setAdapter(adapter);
        grid.setOnItemClickListener((parent,cell,i,id)-> {
            Entry e=visible.get(i);
            if(e.item!=null) actions.choose(e.item); else actions.bind(e.info);
        });
        right.addView(grid,new LayoutParams(-1,0,1));
        search.addTextChangedListener(new TextWatcher() {
            public void beforeTextChanged(CharSequence v,int a,int b,int d) {}
            public void onTextChanged(CharSequence v,int a,int b,int d) { filter(); }
            public void afterTextChanged(Editable s) {}
        });
        requestFocus();
        read();
    }
    private void hideKeyboard() {
        InputMethodManager keyboard=getContext().getSystemService(InputMethodManager.class);
        if(keyboard!=null) keyboard.hideSoftInputFromWindow(search.getWindowToken(),0);
        requestFocus();
    }
    @Override protected void onDetachedFromWindow() {
        generation++;
        if(search.hasFocus()) hideKeyboard();
        super.onDetachedFromWindow();
    }
    private void read() {
        int task=++generation;
        Context c=getContext();
        catalog.clear();
        local(Apps.maps(c),"Bản đồ web");
        local(Dash.item(c,Dash.CLOCK),"Giờ trên box");
        local(Dash.item(c,Dash.MUSIC),"Phát và âm lượng");
        local(Apps.lane(c),"Hình từ điện thoại");
        local(Dash.item(c,Dash.SPEED),"Vị trí của box");
        local(new Apps.Item(MainActivity.YOUTUBE,c.getString(R.string.youtube_web),c.getDrawable(R.drawable.ic_play)),"Trình phát web");
        tabs();
        new Thread(() -> {
            List<Entry> found=new ArrayList<>();
            PackageManager pm=c.getPackageManager();
            try {
                for(AppWidgetProviderInfo info:AppWidgetManager.getInstance(c).getInstalledProviders()) {
                    if((info.widgetCategory&AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN)==0) continue;
                    try {
                        String provider=pm.getApplicationLabel(pm.getApplicationInfo(info.provider.getPackageName(),0)).toString();
                        String label=info.loadLabel(pm);
                        Entry e=new Entry(TextUtils.isEmpty(label)?provider:label,provider,provider);
                        e.info=info;
                        found.add(e);
                        try {
                            if(info.previewImage!=0) e.image=info.loadPreviewImage(c,0);
                            if(e.image==null) e.image=info.loadIcon(c,0);
                        } catch (RuntimeException ignored) {}
                    } catch(Exception ignored) {}
                }
            } catch(RuntimeException ignored) {}
            found.sort(Comparator.comparing(e -> e.source));
            ((MainActivity)c).runOnUiThread(() -> {
                if(task!=generation) return;
                catalog.addAll(found);
                tabs();
            });
        },"EV-widget-list").start();
    }
    private void tabs() {
        Map<String,Integer> counts=new LinkedHashMap<>();
        for(Entry e:catalog) counts.put(e.source,counts.getOrDefault(e.source,0)+1);
        if(!counts.containsKey(selected)) selected="EVLauncher";
        sources.removeAllViews();
        tabs.clear();
        for(Map.Entry<String,Integer> group:counts.entrySet()) {
            String name=group.getKey();
            TextView tab=button(name+"  ·  "+group.getValue(),theme.ink,tile,() -> {
                selected=name;
                search.setText("");
                hideKeyboard();
                filter();
            });
            tab.setMaxLines(2);
            tab.setEllipsize(TextUtils.TruncateAt.END);
            tab.setGravity(Gravity.CENTER_VERTICAL|Gravity.START);
            tab.setTypeface(Typeface.DEFAULT_BOLD);
            LayoutParams lp=new LayoutParams(-1,ui.dp(58));
            lp.bottomMargin=ui.dp(6);
            sources.addView(tab,lp);
            tabs.put(name,tab);
        }
        filter();
    }
    private void filter() {
        String q=normalize(search.getText().toString());
        for(Map.Entry<String,TextView> tab:tabs.entrySet()) {
            boolean on=q.isEmpty()&&selected.equals(tab.getKey());
            tab.getValue().setBackground(ui.touch(on?theme.accent:tile,12));
            tab.getValue().setTextColor(on?theme.onAccent:theme.ink);
        }
        visible.clear();
        for(Entry e:catalog) if(q.isEmpty()?selected.equals(e.source):e.match.contains(q)) visible.add(e);
        empty.setVisibility(visible.isEmpty()?VISIBLE:GONE);
        grid.setVisibility(visible.isEmpty()?GONE:VISIBLE);
        adapter.notifyDataSetChanged();
        grid.setSelection(0);
    }
    private final BaseAdapter adapter = new BaseAdapter() {
        public int getCount(){ return visible.size(); }
        public Entry getItem(int i){ return visible.get(i); }
        public long getItemId(int i){ return i; }
        public View getView(int i,View recycled,ViewGroup parent) {
            Entry e=getItem(i);
            LinearLayout card = recycled==null?new LinearLayout(getContext()):(LinearLayout)recycled;
            card.removeAllViews();
            card.setOrientation(VERTICAL);
            card.setBackground(ui.touch(surface,14));
            int pad=ui.dp(7);
            card.setPadding(pad,pad,pad,pad);
            View art;
            if(e.item!=null) art=new Sample(getContext(),e.item.id);
            else {
                ImageView pic=new ImageView(getContext());
                pic.setImageDrawable(e.image);
                pic.setScaleType(ImageView.ScaleType.FIT_CENTER);
                art=pic;
            }
            card.addView(art,new LinearLayout.LayoutParams(-1,ui.dp(82)));
            for(int k=0;k<2;k++) {
                TextView label=ui.text(k==0?e.name:e.note,k==0?15:13,k==0?theme.ink:theme.quiet);
                if(k==0) label.setTypeface(Typeface.DEFAULT_BOLD);
                label.setSingleLine();
                label.setEllipsize(TextUtils.TruncateAt.END);
                label.setPadding(0,k==0?ui.dp(6):0,0,0);
                card.addView(label);
            }
            return card;
        }
    };
    /** Offline thumbnails, never spin up six live WebViews, media sessions or GPS providers. */
    private static final class Sample extends View {
        final String id;
        final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
        Sample(Context c,String id){ super(c); this.id=id; }
        @Override protected void onDraw(Canvas g) {
            float w=getWidth(), h=getHeight();
            g.scale(w/160f,h/90f);
            p.setColor(0xff142a40);
            g.drawRoundRect(0,0,160,90,11,11,p);
            p.setColor(0xff55e3b4);
            p.setTextAlign(Paint.Align.CENTER);
            p.setTypeface(Typeface.DEFAULT_BOLD);
            p.setTextSize(23);
            if(Apps.MAPS.equals(id)) {
                p.setColor(0xff38546b);p.setStrokeWidth(5);
                for(int i=-1;i<5;i++) g.drawLine(6+i*37,8,36+i*37,82,p);
                for(int i=0;i<3;i++) g.drawLine(5,28+i*27,153,8+i*27,p);
                p.setColor(0xff40deb8);p.setStrokeWidth(6);
                g.drawLines(new float[]{66,82,52,44,52,44,116,35,116,35,107,12},p);
                p.setColor(Color.WHITE);g.drawCircle(60,65,7,p);
            } else if(Apps.LANE.equals(id)) {
                p.setStrokeWidth(4);
                g.drawLine(29,83,71,17,p);g.drawLine(131,83,89,17,p);
                p.setColor(Color.WHITE);g.drawRoundRect(66,34,94,50,4,4,p);
                g.drawLine(80,65,80,77,p);
            } else if(Dash.CLOCK.equals(id)) {
                p.setColor(Color.WHITE);g.drawText("08:30",48,54,p);
                p.setColor(0xff55e3b4);
                for(int i=0;i<20;i++)g.drawCircle(98+i%5*11,28+i/5*11,i==7?5:2,p);
            } else if(Dash.MUSIC.equals(id)) {
                p.setStrokeWidth(4);
                for(int i=0;i<23;i++){
                    float r=5+Math.abs((float)Math.sin(i*.52f))*15;
                    g.drawLine(14+6*i,43-r,14+6*i,43+r,p);
                }
            } else if(Dash.SPEED.equals(id)) {
                p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(5);
                g.drawArc(43,9,117,83,145,250,false,p);
                p.setStyle(Paint.Style.FILL); p.setColor(Color.WHITE);
                g.drawText("0",80,52,p);p.setTextSize(11);g.drawText("km/h",80,68,p);
            } else {
                p.setColor(0xffe0394b);g.drawRoundRect(46,23,114,67,12,12,p);
                p.setColor(Color.WHITE);g.drawText("▶",82,53,p);
            }
        }
    }
}
