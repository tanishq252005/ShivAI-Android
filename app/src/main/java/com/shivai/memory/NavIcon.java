package com.shivai.memory;

import android.graphics.*;
import android.graphics.drawable.Drawable;

/** Simple line icons for the bottom tabs, drawn in code so they stay crisp at any size
 * and follow the tab's colour. */
final class NavIcon extends Drawable {
    private final String kind;private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);private final float density;
    NavIcon(String kind,int color,float density){this.kind=kind;this.density=density;p.setColor(color);p.setStyle(Paint.Style.STROKE);p.setStrokeWidth(1.8f*density);p.setStrokeCap(Paint.Cap.ROUND);p.setStrokeJoin(Paint.Join.ROUND);}
    @Override public int getIntrinsicWidth(){return (int)(24*density);}
    @Override public int getIntrinsicHeight(){return (int)(24*density);}
    @Override public void draw(Canvas c){
        Rect b=getBounds();float s=Math.min(b.width(),b.height())/24f;
        c.save();c.translate(b.left+(b.width()-24*s)/2,b.top+(b.height()-24*s)/2);c.scale(s,s);
        float w=p.getStrokeWidth();p.setStrokeWidth(1.8f);
        switch(kind){
            case "record":{ // microphone
                c.drawRoundRect(new RectF(9,3,15,14),3,3,p);
                Path arc=new Path();arc.addArc(new RectF(6,7,18,17),0,180);c.drawPath(arc,p);
                c.drawLine(12,17,12,21,p);c.drawLine(9,21,15,21,p);break;}
            case "people":{ // two people
                c.drawCircle(9,8,3,p);Path a=new Path();a.addArc(new RectF(3,13,15,23),180,180);c.drawPath(a,p);
                c.drawCircle(16.5f,9,2.5f,p);Path b2=new Path();b2.addArc(new RectF(13,14,21,22),200,140);c.drawPath(b2,p);break;}
            case "memories":{ // stacked cards
                c.drawRoundRect(new RectF(4,8,20,20),2.5f,2.5f,p);c.drawLine(6,5,18,5,p);c.drawLine(8,2.5f,16,2.5f,p);
                c.drawLine(8,13,16,13,p);c.drawLine(8,16,13,16,p);break;}
            case "events":{ // a round table with seats
                c.drawCircle(12,12,4.5f,p);
                for(int i=0;i<6;i++){double t=Math.PI*2*i/6-Math.PI/2;c.drawCircle(12+(float)(Math.cos(t)*8.5),12+(float)(Math.sin(t)*8.5),1.4f,p);}break;}
            default:{ // settings: sliders
                c.drawLine(4,7,20,7,p);c.drawLine(4,17,20,17,p);
                Paint fill=new Paint(p);fill.setStyle(Paint.Style.FILL);
                c.drawCircle(15,7,2.6f,fill);c.drawCircle(9,17,2.6f,fill);}
        }
        p.setStrokeWidth(w);c.restore();
    }
    @Override public void setAlpha(int a){p.setAlpha(a);}
    @Override public void setColorFilter(ColorFilter f){p.setColorFilter(f);}
    @Override public int getOpacity(){return PixelFormat.TRANSLUCENT;}
}
