package com.shivai.memory;

import android.animation.ValueAnimator;
import android.content.Context;
import android.graphics.*;
import android.view.View;
import java.util.Random;

/** Sample the actual mark so each star follows the same path in both directions. */
final class Constellation extends View {
    private final Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final RectF box=new RectF();
    private final Bitmap mark;
    private final float[][] stars=new float[420][5];
    private float progress;
    private ValueAnimator motion;
    Constellation(Context context){
        super(context);
        BitmapFactory.Options opts=new BitmapFactory.Options();
        opts.inScaled=false;
        mark=BitmapFactory.decodeResource(getResources(),R.drawable.shivai_mark,opts);
        Random random=new Random(2026);
        for(float[] s:stars){
            for(int tries=0;tries<50;tries++){
                s[0]=random.nextFloat();s[1]=random.nextFloat();
                if(Color.alpha(mark.getPixel((int)(s[0]*mark.getWidth()),(int)(s[1]*mark.getHeight())))>150)break;
            }
            s[2]=random.nextFloat();s[3]=random.nextFloat();s[4]=random.nextFloat();
        }
    }
    void scatter(boolean active){
        if(motion!=null)motion.cancel();
        motion=ValueAnimator.ofFloat(progress,active?1f:0f);
        motion.setDuration(900);
        motion.addUpdateListener(a->{progress=(float)a.getAnimatedValue();invalidate();});
        motion.start();
    }
    @Override protected void onDetachedFromWindow(){if(motion!=null)motion.cancel();super.onDetachedFromWindow();}
    @Override protected void onSizeChanged(int w,int h,int oldW,int oldH){
        float half=Math.min(.33f*w,.84f*h),height=half*mark.getHeight()/mark.getWidth();
        box.set(w/2f-half,h/2f-height,w/2f+half,h/2f+height);
        ink.setShader(new RadialGradient(w/2f,h/2f,Math.max(1,w*.47f),0x663f7bff,0x00050a18,Shader.TileMode.CLAMP));
        glow=ink.getShader();ink.setShader(null);
    }
    private Shader glow;
    @Override protected void onDraw(Canvas c){
        int w=getWidth(),h=getHeight();
        ink.setShader(glow);ink.setAlpha(255);c.drawRect(0,0,w,h,ink);ink.setShader(null);
        for(int i=0;i<stars.length;i++){
            float[] s=stars[i];
            float t=i<62?1:progress;
            if(t==0)continue;
            ink.setColor(i%3==0?0xff79a8ff:0xffe1ebff);
            ink.setAlpha((int)((65+185*s[4])*(i<62?0.72f:Math.min(1,t*4))));
            float x=box.left+s[0]*box.width(),y=box.top+s[1]*box.height();
            c.drawCircle(x+(w*s[2]-x)*t,y+(h*s[3]-y)*t,(.28f+s[4])*getResources().getDisplayMetrics().density,ink);
        }
        ink.setAlpha((int)(255*(1-progress)));c.drawBitmap(mark,null,box,ink);
    }
}
