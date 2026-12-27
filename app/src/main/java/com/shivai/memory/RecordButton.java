package com.shivai.memory;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.view.animation.LinearInterpolator;
import android.widget.Button;
import android.widget.TextView;

/** The record orb: a glowing blue sphere with a microphone, a light flare sweeping
 * behind it like a planet's ring, and rings that breathe while idle and pulse while
 * recording. It shows a stop square when it stops a recording. Its text goes in the
 * caption under it, not on the orb. With {@link #decorative} it is a still picture. */
final class RecordButton extends Button {
    private final Paint fill=new Paint(Paint.ANTI_ALIAS_FLAG),ring=new Paint(Paint.ANTI_ALIAS_FLAG),icon=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float d;private float phase;private boolean active;private ValueAnimator anim;
    private String label="";private TextView caption;private final NavIcon mic;
    private final RectF oval=new RectF();
    RecordButton(Context c){
        super(c);d=c.getResources().getDisplayMetrics().density;
        setBackground(null);setStateListAnimator(null);
        ring.setStyle(Paint.Style.STROKE);ring.setStrokeWidth(1.6f*d);ring.setColor(0xff5b8dff);
        icon.setColor(0xffffffff);mic=new NavIcon("record",0xffffffff,d);
    }
    /** A picture of the orb (welcome screen): not focusable, not announced. */
    void decorative(){setClickable(false);setFocusable(false);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);}
    void setCaption(TextView t){caption=t;if(t!=null)t.setText(label);}
    /** Faster pulse and a brighter glow while a recording runs. */
    void setActive(boolean on){active=on;invalidate();}
    @Override public void setText(CharSequence text,BufferType type){
        label=text==null?"":text.toString();
        if(caption!=null)caption.setText(label);
        setContentDescription(label);
        super.setText("",type);
        invalidate();
    }
    private boolean stops(){return label.startsWith("Stop")||label.startsWith("Cancel")||label.startsWith("Finish");}
    @Override protected void onAttachedToWindow(){
        super.onAttachedToWindow();
        anim=ValueAnimator.ofFloat(0,1);anim.setDuration(2800);anim.setRepeatCount(ValueAnimator.INFINITE);anim.setInterpolator(new LinearInterpolator());
        anim.addUpdateListener(a->{phase=(float)a.getAnimatedValue();invalidate();});anim.start();
    }
    @Override protected void onDetachedFromWindow(){if(anim!=null)anim.cancel();super.onDetachedFromWindow();}
    @Override protected void onDraw(Canvas c){
        float w=getWidth(),h=getHeight(),cx=w/2f,cy=h/2f,room=Math.min(cx,cy),r=room*.46f;
        float on=isEnabled()?1f:.45f;
        float breathe=(float)(.5+.5*Math.sin(phase*2*Math.PI*(active?2:1)));
        // Wide soft light behind everything.
        fill.setShader(new RadialGradient(cx,cy,room,new int[]{active?0xa03f7bff:0x803f7bff,0x283f7bff,0x003f7bff},new float[]{0,.55f,1},Shader.TileMode.CLAMP));
        fill.setAlpha((int)(255*on*(.8f+.2f*breathe)));c.drawCircle(cx,cy,room,fill);
        // The flare: a flattened glow and a thin bright arc crossing behind the orb.
        c.save();c.scale(1f,.26f,cx,cy+r*.15f);
        fill.setShader(new RadialGradient(cx,cy+r*.15f,room*.98f,new int[]{0xdd9cbcff,0x663a6ff0,0x003a6ff0},new float[]{0,.45f,1},Shader.TileMode.CLAMP));
        fill.setAlpha((int)(255*on));c.drawCircle(cx,cy+r*.15f,room*.98f,fill);c.restore();
        oval.set(cx-room*.95f,cy-r*.18f,cx+room*.95f,cy+r*.48f);
        ring.setShader(new LinearGradient(oval.left,0,oval.right,0,new int[]{0x003a6ff0,0xffcfe0ff,0x003a6ff0},null,Shader.TileMode.CLAMP));
        ring.setStrokeWidth(2.4f*d);ring.setAlpha((int)(255*on));c.drawArc(oval,8,164,false,ring);ring.setStrokeWidth(1.6f*d);ring.setShader(null);
        // Rings spreading out from the orb.
        int rings=active?3:2;
        for(int i=0;i<rings;i++){
            float t=(phase*(active?2:1)+i/(float)rings)%1f;
            ring.setAlpha((int)(on*(active?150:70)*(1-t)));
            c.drawCircle(cx,cy,r*1.08f+t*(room-r*1.08f-2*d),ring);
        }
        // The sphere: light top-left, deep blue bottom, a pale rim of light underneath.
        fill.setShader(new RadialGradient(cx-r*.3f,cy-r*.38f,r*1.55f,new int[]{0xffd8e6ff,0xff6f9bff,0xff2f63e6,0xff12276e},new float[]{0,.28f,.68f,1},Shader.TileMode.CLAMP));
        fill.setAlpha((int)(255*on));c.drawCircle(cx,cy,r,fill);
        fill.setShader(new RadialGradient(cx,cy+r*.95f,r*.9f,new int[]{0xcc87afff,0x0087afff},null,Shader.TileMode.CLAMP));
        fill.setAlpha((int)(255*on*(.7f+.3f*breathe)));c.save();Path clip=new Path();clip.addCircle(cx,cy,r,Path.Direction.CW);c.clipPath(clip);c.drawCircle(cx,cy+r*.95f,r*.9f,fill);c.restore();
        fill.setShader(null);
        ring.setAlpha((int)(90*on));c.drawCircle(cx,cy,r,ring);
        if(stops()){float s=r*.3f;icon.setAlpha((int)(255*on));c.drawRoundRect(new RectF(cx-s,cy-s,cx+s,cy+s),4*d,4*d,icon);}
        else{int s=(int)(r*.82f);mic.setBounds((int)(cx-s/2f),(int)(cy-s/2f),(int)(cx+s/2f),(int)(cy+s/2f));mic.setAlpha((int)(255*on));mic.draw(c);}
    }
}
