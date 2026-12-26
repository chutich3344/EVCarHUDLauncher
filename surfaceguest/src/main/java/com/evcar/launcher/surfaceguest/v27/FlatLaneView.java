package com.evcar.launcher.surfaceguest.v27;

import android.content.Context;
import android.graphics.*;
import android.view.MotionEvent;
import android.view.View;

/** Responsive Flat V2 frame test. No camera, AI, sensor or navigation data. */
final class FlatLaneView extends View {
    interface Listener { int changed(int source, int signal); }
    private static final int BG=0xff19232d, BAR=0xff1d2731, WHITE=0xfff5f7f9,
        MUTED=0xffaab4be, GREEN=0xff38d786, LINE=0xff52616e;
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final Listener listener;
    private final String[] sources={"70Mai","Khác","Phone"};
    private final String[] signals={"ĐỎ","VÀNG","XANH"};
    private final int[] colors={0xffff454c,0xffffc943,GREEN};
    private int source,signal,touches;
    private float downX,downY;
    FlatLaneView(Context c,int source,int signal,int touches,Listener listener){
        super(c);this.source=source;this.signal=signal;this.touches=touches;this.listener=listener;
        setClickable(true);setFocusable(true);describe();
    }
    private void describe(){setContentDescription("LANE Flat V2 giả lập. Nguồn "+sources[source]+
        ". Đèn "+(signal<0?"chưa xác nhận":signals[signal])+". Chạm "+touches);}
    private void rect(Canvas a,float l,float t,float r,float b,int color){
        p.setColor(color);p.setStyle(Paint.Style.FILL);a.drawRect(l,t,r,b,p);
    }
    private void line(Canvas a,float x,float y,float xx,float yy,float stroke,int color){
        p.setColor(color);p.setStrokeWidth(stroke);a.drawLine(x,y,xx,yy,p);
    }
    private void label(Canvas a,String s,float x,float y,float size,float maxWidth,int color,boolean bold){
        p.setTypeface(bold?Typeface.create("sans-serif",Typeface.BOLD):Typeface.create("sans-serif",Typeface.NORMAL));
        p.setTextAlign(Paint.Align.CENTER);p.setTextSize(Math.max(1,size));p.setColor(color);
        float length=p.measureText(s);if(length>maxWidth)p.setTextSize(size*maxWidth/length);
        a.drawText(s,x,y-(p.ascent()+p.descent())/2,p);
    }
    private void sign(Canvas a,float x,float y,float r){
        p.setColor(0xffe43b3d);a.drawCircle(x,y,r,p);p.setColor(WHITE);a.drawCircle(x,y,r*.80f,p);
        label(a,"—",x,y,r*1.1f,r*1.4f,0xff17191b,true);
    }
    private void path(Canvas a,int col,float... coords){
        Path q=new Path();q.moveTo(coords[0],coords[1]);for(int i=2;i<coords.length;i+=2)q.lineTo(coords[i],coords[i+1]);q.close();
        p.setColor(col);a.drawPath(q,p);
    }
    @Override protected void onDraw(Canvas a){
        super.onDraw(a);float w=getWidth(),h=getHeight();if(w<1||h<1)return;
        float u=Math.min(w/320f,h/400f), head=h*.09f, stats=h*.19f, bottom=h*.23f, roadTop=head+stats, roadBottom=h-bottom;
        a.drawColor(BG);
        rect(a,0,0,w,roadTop,BAR);
        label(a,"EVCarHUD LANE",w*.34f,head*.46f,19*u,w*.65f,WHITE,true);
        label(a,"GIẢ LẬP",w*.83f,head*.46f,13*u,w*.30f,GREEN,true);
        line(a,0,head,w,head,1,LINE);
        float tw=w/3f, r=Math.min(tw*.22f,stats*.29f),cy=head+stats*.37f;
        sign(a,tw*.5f,cy,r);sign(a,tw*1.5f,cy,r);
        label(a,"—",tw*2.5f,cy,35*u,tw*.9f,WHITE,true);
        label(a,"BIỂN • AI",tw*.5f,head+stats*.80f,13*u,tw*.88f,MUTED,false);
        label(a,"GIAO THÔNG",tw*1.5f,head+stats*.80f,13*u,tw*.88f,MUTED,false);
        label(a,"km/h",tw*2.5f,head+stats*.80f,13*u,tw*.88f,MUTED,false);
        line(a,tw,head+4,tw,roadTop-4,1,LINE);line(a,tw*2,head+4,tw*2,roadTop-4,1,LINE);
        float rh=roadBottom-roadTop,cx=w*.5f, horizon=roadTop+rh*.16f, floor=roadBottom;
        rect(a,0,roadTop,w,roadBottom,0xff17212b);
        path(a,0xff344654,cx-w*.095f,horizon,cx+w*.095f,horizon,w*.95f,floor,w*.05f,floor);
        path(a,0xff25483d,cx-w*.037f,horizon,cx+w*.037f,horizon,cx+w*.14f,floor,cx-w*.14f,floor);
        line(a,cx-w*.095f,horizon,w*.05f,floor,Math.max(1,2*u),MUTED);
        line(a,cx+w*.095f,horizon,w*.95f,floor,Math.max(1,2*u),MUTED);
        line(a,cx,horizon,cx,floor,Math.max(1,2*u),GREEN);
        float car=Math.min(w*.16f,rh*.23f), carY=roadTop+rh*.77f;
        p.setColor(0xffdce8ee);a.drawRoundRect(cx-car*.5f,carY-car*.65f,cx+car*.5f,carY+car*.65f,4*u,4*u,p);
        rect(a,cx-car*.36f,carY-car*.29f,cx+car*.36f,carY+car*.05f,0xff93a7b3);
        label(a,"XE TRƯỚC: — m",cx,roadTop+rh*.06f,13*u,w*.95f,MUTED,false);
        rect(a,0,roadBottom,w,h,BAR);
        float row=bottom*.61f;
        line(a,w*.5f,roadBottom,w*.5f,roadBottom+row,1,LINE);
        label(a,"CAMERA",w*.25f,roadBottom+row*.24f,12*u,w*.48f,MUTED,false);
        label(a,sources[source]+"  ›",w*.25f,roadBottom+row*.69f,20*u,w*.47f,WHITE,true);
        float dot=Math.min(5*u,row*.09f), dy=roadBottom+row*.5f;
        for(int i=0;i<3;i++){p.setColor(signal==i?colors[i]:0xff43505a);a.drawCircle(w*.58f,dy+(i-1)*dot*2.6f,dot,p);}
        label(a,"ĐÈN • DEMO",w*.8f,roadBottom+row*.24f,12*u,w*.37f,MUTED,false);
        label(a,signal<0?"—":signals[signal],w*.8f,roadBottom+row*.69f,18*u,w*.37f,signal<0?MUTED:colors[signal],true);
        line(a,0,roadBottom+row,w,roadBottom+row,1,LINE);
        label(a,"CHẠM "+touches+"  •  "+getWidth()+"×"+getHeight()+" px",cx,roadBottom+row+(bottom-row)*.50f,13*u,w*.96f,GREEN,false);
    }
    @Override public boolean onTouchEvent(MotionEvent e){
        if(e.getActionMasked()==MotionEvent.ACTION_DOWN){downX=e.getX();downY=e.getY();return true;}
        if(e.getActionMasked()==MotionEvent.ACTION_UP){
            if(Math.abs(e.getX()-downX)<getWidth()*.18f && Math.abs(e.getY()-downY)<getHeight()*.18f){
                if(e.getY()>getHeight()*.77f && e.getY()<getHeight()*.9103f){
                    if(e.getX()<getWidth()*.5f)source=(source+1)%sources.length;
                    else signal=signal==2?-1:signal+1;
                }
                touches=listener.changed(source,signal);describe();invalidate();performClick();
            }return true;
        }
        return true;
    }
    @Override public boolean performClick(){super.performClick();return true;}
}
