package com.evcar.launcher;

import android.content.Context;
import android.graphics.*;
import android.view.*;
import android.widget.*;
import java.util.Calendar;
import java.util.Locale;

/** Ba ô có sẵn: đồng hồ, nhạc, tốc độ; và ô chứa widget của app khác. */
final class Dash {
    static final String CLOCK="dash.clock", MUSIC="dash.music", SPEED="dash.speed";
    static boolean owns(String id) {
        return CLOCK.equals(id) || MUSIC.equals(id) || SPEED.equals(id) || WidgetShelf.external(id);
    }
    static Apps.Item item(Context c, String id) {
        int name = CLOCK.equals(id) ? R.string.dash_clock : MUSIC.equals(id) ? R.string.dash_music : SPEED.equals(id) ? R.string.dash_speed : R.string.dash_android;
        int icon = CLOCK.equals(id) ? R.drawable.ic_clock : MUSIC.equals(id) ? R.drawable.ic_play : SPEED.equals(id) ? R.drawable.ic_speed : R.drawable.ic_widget;
        return new Apps.Item(id, c.getString(name), c.getDrawable(icon));
    }

    static View build(Context c, String id, Theme t, MediaControls.Local media, Runnable location) {
        if (SPEED.equals(id)) return new Speed(c,t,location);
        if (CLOCK.equals(id)) return new CalendarCard(c,t);
        LinearLayout stack = new LinearLayout(c);
        stack.setOrientation(LinearLayout.VERTICAL);
        stack.setGravity(Gravity.CENTER);
        stack.addView(new MediaControls(c, t, media), new LinearLayout.LayoutParams(-1, -2));
        ScrollView scroll = new ScrollView(c);
        scroll.setFillViewport(true);
        scroll.addView(stack);
        return scroll;
    }

    static final class Speed extends TextView implements Drive.Watcher {
        private boolean watching;
        Speed(final Context c, Theme t, final Runnable ask) {
            super(c);
            setTextColor(t.accent);
            setGravity(Gravity.CENTER);
            setMaxLines(2);
            setTypeface(Typeface.DEFAULT_BOLD);
            setAutoSizeTextTypeUniformWithConfiguration(12,54,2,android.util.TypedValue.COMPLEX_UNIT_SP);
            Ui.click(this, new Runnable() { @Override public void run() { if (!Drive.allowed(c)) ask.run(); } });
            onDrive();
        }
        void active(boolean enabled) {
            if (watching == enabled) return;
            watching = enabled;
            if (enabled) { Drive.get(getContext()).watch(this); onDrive(); }
            else Drive.get(getContext()).unwatch(this);
        }
        @Override public void onDrive() {
            int speed = Drive.get(getContext()).gpsSpeed();
            String label = !Drive.allowed(getContext()) ? getContext().getString(R.string.dash_speed_ask)
                    : speed < 0 ? getContext().getString(R.string.dash_speed_wait) : getContext().getString(R.string.dash_speed_now, speed);
            if (!label.contentEquals(getText())) setText(label);
        }
        @Override protected void onDetachedFromWindow() { active(false); super.onDetachedFromWindow(); }
    }
    private static final class CalendarCard extends View {
        final Theme t;
        final Paint p = new Paint(Paint.ANTI_ALIAS_FLAG);
        final Runnable tick = new Runnable() {
            @Override public void run() {
                invalidate();
                postDelayed(this, 60030 - System.currentTimeMillis()%60000);
            }
        };
        CalendarCard(Context c, Theme theme) { super(c); t=theme; p.setTextAlign(Paint.Align.CENTER); }
        @Override protected void onAttachedToWindow() { super.onAttachedToWindow(); tick.run(); }
        @Override protected void onDetachedFromWindow() { removeCallbacks(tick); super.onDetachedFromWindow(); }
        private void text(Canvas canvas,String label,float x,float y,float size,int color,boolean bold) {
            p.setTypeface(bold ? Typeface.DEFAULT_BOLD : Typeface.DEFAULT);
            p.setTextSize(size); p.setColor(color);
            canvas.drawText(label,x,y-(p.ascent()+p.descent())/2,p);
        }
        @Override protected void onDraw(Canvas canvas) {
            Calendar cal = Calendar.getInstance();
            int day=cal.get(Calendar.DAY_OF_MONTH);
            String time=String.format(Locale.ROOT,"%02d:%02d",cal.get(Calendar.HOUR_OF_DAY),cal.get(Calendar.MINUTE));
            String date=String.format(Locale.ROOT,"%02d/%02d/%04d",day,cal.get(Calendar.MONTH)+1,cal.get(Calendar.YEAR));
            setContentDescription(time + "   " + date);
            float w=getWidth(), h=getHeight(), density=getResources().getDisplayMetrics().density;
            boolean vertical=h>w*.89f;
            boolean compact=w<166*density || h<80*density;
            float width=vertical||compact ? w : .46f*w, height=vertical&&!compact ? .37f*h : h;
            float size=Math.min(width*.305f,height*.43f);
            text(canvas,date,width/2,height*.27f,size*.41f,t.quiet,false);
            text(canvas,time,width/2,height*.62f,size,t.ink,true);
            if (compact) return;
            float cell=Math.min((vertical?w*.93f:w*.50f)/7,(vertical?h*.60f:h*.94f)/7);
            float x0=(vertical?w/2:.727f*w)-3*cell, y0=(vertical?.675f*h:h/2)-3*cell;
            cal.set(Calendar.DAY_OF_MONTH,1);
            int start=(cal.get(Calendar.DAY_OF_WEEK)+5)%7;
            for (int i=0;i<7;i++) text(canvas,i==6?"CN":"T"+(i+2),x0+i*cell,y0,cell*.45f,t.quiet,true);
            for(int d=1;d<=cal.getActualMaximum(Calendar.DAY_OF_MONTH);d++) {
                int index=start+d-1;
                float x=x0+(index%7)*cell, y=y0+(1+index/7)*cell;
                if(d==day) {p.setColor(t.accent);canvas.drawCircle(x,y,cell*.48f,p);}
                text(canvas,String.valueOf(d),x,y,cell*.54f,d==day?t.onAccent:t.ink,d==day);
            }
        }
    }
}
