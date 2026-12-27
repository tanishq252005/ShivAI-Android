package com.shivai.memory;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.view.View;
import android.view.animation.LinearInterpolator;

/** A soft blue light around the screen's edges that breathes while ShivAi is listening.
 * It draws only; touches pass through to the screen below. */
final class EdgeGlow extends View {
    private final Paint p=new Paint(Paint.ANTI_ALIAS_FLAG);private final float d;
    private float level,phase;private ValueAnimator fade,loop;private final RectF box=new RectF();
    EdgeGlow(Context c){
        super(c);d=c.getResources().getDisplayMetrics().density;
        p.setStyle(Paint.Style.STROKE);setClickable(false);setFocusable(false);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
    }
    void show(boolean on){
        if(fade!=null)fade.cancel();
        fade=ValueAnimator.ofFloat(level,on?1f:0f);fade.setDuration(on?600:400);
        fade.addUpdateListener(a->{level=(float)a.getAnimatedValue();invalidate();});fade.start();
        if(on&&loop==null&&(android.os.Build.VERSION.SDK_INT<26||ValueAnimator.areAnimatorsEnabled())){
            loop=ValueAnimator.ofFloat(0,1);loop.setDuration(3000);loop.setRepeatCount(ValueAnimator.INFINITE);loop.setInterpolator(new LinearInterpolator());
            loop.addUpdateListener(a->{phase=(float)a.getAnimatedValue();if(level>0)invalidate();});loop.start();
        }else if(!on&&loop!=null){loop.cancel();loop=null;}
    }
    @Override protected void onDetachedFromWindow(){if(fade!=null)fade.cancel();if(loop!=null)loop.cancel();loop=null;super.onDetachedFromWindow();}
    @Override protected void onDraw(Canvas c){
        if(level<=0)return;
        float breathe=(float)(.75+.25*Math.sin(phase*2*Math.PI));
        // Several widening strokes fading out give a glow without a blur filter.
        float corner=28*d;
        for(int i=0;i<7;i++){
            float wdt=(2+i*5)*d;
            p.setStrokeWidth(wdt);
            p.setShader(new LinearGradient(0,0,getWidth(),getHeight(),new int[]{0xff87afff,0xff3a6ff0,0xff87afff},null,Shader.TileMode.CLAMP));
            p.setAlpha((int)(level*breathe*(i==0?230:120/(i+1))));
            box.set(0,0,getWidth(),getHeight());
            c.drawRoundRect(box,corner,corner,p);
        }
        p.setShader(null);
    }
}
