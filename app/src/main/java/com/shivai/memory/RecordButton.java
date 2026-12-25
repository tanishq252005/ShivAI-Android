package com.shivai.memory;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.view.animation.LinearInterpolator;
import android.widget.Button;
import android.widget.TextView;

/** The big round record button: a glowing blue circle with a microphone, rings that
 * breathe gently while idle and pulse while recording, and a stop square when it stops
 * a recording. Its text is shown in the caption under it, not on the circle. */
final class RecordButton extends Button {
    private final Paint fill=new Paint(Paint.ANTI_ALIAS_FLAG),ring=new Paint(Paint.ANTI_ALIAS_FLAG),icon=new Paint(Paint.ANTI_ALIAS_FLAG);
    private final float d;private float phase;private boolean active;private ValueAnimator anim;
    private String label="";private TextView caption;private NavIcon mic;
    RecordButton(Context c){
        super(c);d=c.getResources().getDisplayMetrics().density;
        setBackground(null);setStateListAnimator(null);
        ring.setStyle(Paint.Style.STROKE);ring.setStrokeWidth(2*d);ring.setColor(0xff3a6ff0);
        icon.setColor(0xffffffff);mic=new NavIcon("record",0xffffffff,d);
    }
    void setCaption(TextView t){caption=t;if(t!=null)t.setText(label);}
    /** Faster pulse while a recording runs. */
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
        anim=ValueAnimator.ofFloat(0,1);anim.setDuration(2400);anim.setRepeatCount(ValueAnimator.INFINITE);anim.setInterpolator(new LinearInterpolator());
        anim.addUpdateListener(a->{phase=(float)a.getAnimatedValue();invalidate();});anim.start();
    }
    @Override protected void onDetachedFromWindow(){if(anim!=null)anim.cancel();super.onDetachedFromWindow();}
    @Override protected void onDraw(Canvas c){
        float cx=getWidth()/2f,cy=getHeight()/2f,r=Math.min(cx,cy)*.62f;
        float alphaScale=isEnabled()?1f:.45f;
        // Rings spreading out from the circle.
        int rings=active?3:2;
        for(int i=0;i<rings;i++){
            float t=(phase*(active?2:1)+i/(float)rings)%1f;
            ring.setAlpha((int)(alphaScale*(active?150:90)*(1-t)));
            c.drawCircle(cx,cy,r+t*(Math.min(cx,cy)-r-2*d),ring);
        }
        // Soft glow, then the circle.
        fill.setShader(new RadialGradient(cx,cy,r*1.5f,0x553a6ff0,0x003a6ff0,Shader.TileMode.CLAMP));fill.setAlpha((int)(255*alphaScale));c.drawCircle(cx,cy,r*1.5f,fill);
        fill.setShader(new LinearGradient(cx-r,cy-r,cx+r,cy+r,0xff4a7dff,0xff2450c8,Shader.TileMode.CLAMP));fill.setAlpha((int)(255*alphaScale));c.drawCircle(cx,cy,r,fill);
        fill.setShader(null);
        if(stops()){float s=r*.34f;icon.setAlpha((int)(255*alphaScale));c.drawRoundRect(new RectF(cx-s,cy-s,cx+s,cy+s),4*d,4*d,icon);}
        else{int s=(int)(r*.9f);mic.setBounds((int)(cx-s/2f),(int)(cy-s/2f),(int)(cx+s/2f),(int)(cy+s/2f));mic.setAlpha((int)(255*alphaScale));mic.draw(c);}
    }
}
