package com.shivai.memory;

import android.animation.ValueAnimator;
import android.app.ActivityManager;
import android.content.Context;
import android.graphics.*;
import android.os.Build;
import android.os.PowerManager;
import android.os.SystemClock;
import android.view.View;
import android.view.ViewTreeObserver;
import android.view.animation.DecelerateInterpolator;
import java.util.Random;

/** Full-screen, noninteractive backdrop. The idle infinity mark occupies a
 * layout anchor; recording scatters the same particles across the whole window.
 * Low-memory/power-saving devices use fewer, static stars after the transition. */
final class Constellation extends View {
    private final Paint ink=new Paint(Paint.ANTI_ALIAS_FLAG|Paint.FILTER_BITMAP_FLAG);
    private final RectF box=new RectF(),anchorBox=new RectF();
    private final Rect visibleRect=new Rect();
    private final int[] selfLocation=new int[2],anchorLocation=new int[2];
    private final Bitmap mark;
    private final float[][] stars;
    private final float density;
    private final boolean lowMemory;
    private final PowerManager power;
    private final ViewTreeObserver.OnScrollChangedListener onScroll=this::invalidate;
    private View anchor;
    private ViewTreeObserver observer;
    private boolean active;
    private float progress;
    private ValueAnimator motion;
    private Shader glow,screenGlow;
    private float lastCenterX=Float.NaN,lastCenterY=Float.NaN,lastRadius=Float.NaN;

    Constellation(Context context){
        super(context);
        setClickable(false);setFocusable(false);setImportantForAccessibility(IMPORTANT_FOR_ACCESSIBILITY_NO);
        density=getResources().getDisplayMetrics().density;
        ActivityManager am=(ActivityManager)context.getSystemService(Context.ACTIVITY_SERVICE);
        lowMemory=am!=null&&am.isLowRamDevice();
        power=(PowerManager)context.getSystemService(Context.POWER_SERVICE);
        stars=new float[lowMemory?180:420][5];
        BitmapFactory.Options opts=new BitmapFactory.Options();opts.inScaled=false;
        mark=BitmapFactory.decodeResource(getResources(),R.drawable.shivai_mark,opts);
        Random random=new Random(2026);
        // Evenly distribute destination stars across the screen instead of
        // depending on accidental clusters in a random point cloud.
        int columns=15,rows=(stars.length+columns-1)/columns;
        for(int i=0;i<stars.length;i++){
            float[] s=stars[i];
            for(int tries=0;tries<50;tries++){
                s[0]=random.nextFloat();s[1]=random.nextFloat();
                if(mark==null||Color.alpha(mark.getPixel((int)(s[0]*mark.getWidth()),(int)(s[1]*mark.getHeight())))>150)break;
            }
            s[2]=((i%columns)+.12f+random.nextFloat()*.76f)/columns;
            s[3]=((i/columns)+.12f+random.nextFloat()*.76f)/rows;
            s[4]=random.nextFloat();
        }
    }
    /** Dust and glow only, without the logo (the record orb takes its place). */
    private boolean drawMark=true;
    void hideMark(){drawMark=false;invalidate();}
    void setAnchor(View view){
        anchor=view;
        if(observer!=null&&observer.isAlive())observer.removeOnScrollChangedListener(onScroll);
        observer=view.getViewTreeObserver();if(observer.isAlive())observer.addOnScrollChangedListener(onScroll);
        view.addOnLayoutChangeListener((v,l,t,r,b,ol,ot,or,ob)->invalidate());
        invalidate();
    }
    boolean isRecordingTarget(){return active;}
    private boolean reducedMotion(){return Build.VERSION.SDK_INT>=26&&!ValueAnimator.areAnimatorsEnabled();}
    void scatter(boolean active){
        this.active=active;
        if(motion!=null)motion.cancel();
        if(reducedMotion()){progress=active?1f:0f;invalidate();return;}
        motion=ValueAnimator.ofFloat(progress,active?1f:0f);
        motion.setDuration(active?700:550);motion.setInterpolator(new DecelerateInterpolator(1.5f));
        motion.addUpdateListener(a->{progress=(float)a.getAnimatedValue();invalidate();});
        motion.start();
    }
    @Override protected void onDetachedFromWindow(){
        if(motion!=null)motion.cancel();
        if(observer!=null&&observer.isAlive())observer.removeOnScrollChangedListener(onScroll);
        observer=null;super.onDetachedFromWindow();
    }
    @Override protected void onSizeChanged(int w,int h,int oldW,int oldH){
        screenGlow=new RadialGradient(w*.5f,h*.45f,Math.max(1,Math.max(w,h)*.70f),0x303f7bff,0x00050a18,Shader.TileMode.CLAMP);
    }
    private boolean updateAnchor(){
        if(anchor==null||anchor.getWidth()<=0||anchor.getHeight()<=0)return false;
        getLocationOnScreen(selfLocation);anchor.getLocationOnScreen(anchorLocation);
        float left=anchorLocation[0]-selfLocation[0],top=anchorLocation[1]-selfLocation[1];
        anchorBox.set(left,top,left+anchor.getWidth(),top+anchor.getHeight());
        float aspect=mark==null?2.7f:(float)mark.getWidth()/mark.getHeight();
        float half=Math.min(anchor.getWidth()*.33f,anchor.getHeight()*.43f*aspect),height=half/aspect;
        float cx=anchorBox.centerX(),cy=anchorBox.centerY();
        box.set(cx-half,cy-height,cx+half,cy+height);
        // The glow fades out inside the logo area, so no edge shows.
        float radius=Math.max(1,Math.min(anchor.getWidth()*.47f,anchor.getHeight()*.5f));
        if(cx!=lastCenterX||cy!=lastCenterY||radius!=lastRadius){
            glow=new RadialGradient(cx,cy,radius,0x523f7bff,0x00050a18,Shader.TileMode.CLAMP);
            lastCenterX=cx;lastCenterY=cy;lastRadius=radius;
        }
        return anchor.getGlobalVisibleRect(visibleRect);
    }
    @Override protected void onDraw(Canvas c){
        super.onDraw(c);
        final int w=getWidth(),h=getHeight();boolean anchorVisible=updateAnchor();
        if(progress>0&&screenGlow!=null){ink.setShader(screenGlow);ink.setAlpha((int)(255*progress));c.drawRect(0,0,w,h,ink);ink.setShader(null);}
        if(anchorVisible&&progress<1&&glow!=null){
            c.save();c.clipRect(anchorBox);
            ink.setShader(glow);ink.setAlpha((int)(255*(1-progress)));c.drawRect(anchorBox,ink);ink.setShader(null);
            if(mark!=null&&drawMark){ink.setAlpha((int)(255*(1-progress)));c.drawBitmap(mark,null,box,ink);}
            c.restore();
        }
        if(anchorVisible||progress>0){
            final float t=progress;
            boolean pulse=active&&t>=.999f&&!lowMemory&&!reducedMotion()&&(power==null||!power.isPowerSaveMode())&&isShown();
            final float phase=pulse?(SystemClock.uptimeMillis()%8000)/8000f:0f;
            for(int i=0;i<stars.length;i++){
                float[] s=stars[i];
                if(t<=0&&i>=45)continue;
                // The idle dust is around the mark; destinations cover the
                // full unpadded backdrop, including areas behind the controls.
                float x=box.left+s[0]*box.width(),y=box.top+s[1]*box.height();
                float endX=w*s[2],endY=h*s[3];
                float px=x+(endX-x)*t,py=y+(endY-y)*t;
                if(t<=0&&!anchorBox.contains(px,py))continue;
                float sparkle=pulse&&i%5==0?(float)(.76+.24*Math.sin((phase+s[4])*2*Math.PI)):1;
                float opacity=i<45?(.42f+.58f*t):Math.min(1,t*3);
                ink.setColor(i%3==0?0xff79a8ff:0xffe1ebff);
                // Dim enough that labels/transcript remain readable.
                ink.setAlpha((int)((55+155*s[4])*opacity*sparkle));
                c.drawCircle(px,py,(.38f+.92f*s[4])*density,ink);
            }
            // Fourteen frames per second is enough for gentle twinkling and
            // avoids a permanent 60fps render loop during speech inference.
            if(pulse)postInvalidateDelayed(70);
        }
    }
}
