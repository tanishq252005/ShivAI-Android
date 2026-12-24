package com.shivai.memory;

import android.animation.Animator;
import android.animation.ObjectAnimator;
import android.animation.PropertyValuesHolder;
import android.animation.StateListAnimator;
import android.animation.ValueAnimator;
import android.view.View;
import android.view.ViewGroup;
import android.view.animation.DecelerateInterpolator;
import android.view.animation.OvershootInterpolator;

/** Small, quick animations. All follow the phone's animation setting, so they
 * vanish when someone turns animations off in Android's accessibility options. */
final class Motion {
    private Motion(){}
    /** Cards and buttons rise into place one after another. */
    static void enter(ViewGroup page){
        float rise=18*page.getResources().getDisplayMetrics().density;
        for(int i=0;i<page.getChildCount();i++){
            View v=page.getChildAt(i);
            v.setAlpha(0f);v.setTranslationY(rise);
            v.animate().alpha(1f).translationY(0f).setStartDelay(Math.min(i,8)*45L).setDuration(320)
                .setInterpolator(new DecelerateInterpolator(1.6f)).start();
        }
    }
    /** Buttons sink a little under the finger and spring back. */
    static void press(View b){
        StateListAnimator s=new StateListAnimator();
        s.addState(new int[]{android.R.attr.state_pressed},scale(.96f,90));
        s.addState(new int[0],scale(1f,160));
        b.setStateListAnimator(s);
    }
    private static ObjectAnimator scale(float to,long ms){
        ObjectAnimator a=ObjectAnimator.ofPropertyValuesHolder((Object)null,
            PropertyValuesHolder.ofFloat(View.SCALE_X,to),PropertyValuesHolder.ofFloat(View.SCALE_Y,to));
        a.setDuration(ms);return a;
    }
    /** The chosen tab pops in. */
    static void tab(ViewGroup nav,String page){
        String[] pages={"record","people","memories","settings"};
        for(int i=0;i<pages.length&&i<nav.getChildCount();i++){
            if(!pages[i].equals(page))continue;
            View t=nav.getChildAt(i);t.setScaleX(.9f);t.setScaleY(.9f);
            t.animate().scaleX(1f).scaleY(1f).setDuration(260).setInterpolator(new OvershootInterpolator(2f)).start();
        }
    }
    /** A slow breath, used on the record button while it records. */
    static Animator breathe(View v){
        ObjectAnimator a=ObjectAnimator.ofPropertyValuesHolder(v,
            PropertyValuesHolder.ofFloat(View.SCALE_X,1f,1.045f),PropertyValuesHolder.ofFloat(View.SCALE_Y,1f,1.045f));
        a.setDuration(950);a.setRepeatCount(ValueAnimator.INFINITE);a.setRepeatMode(ValueAnimator.REVERSE);a.start();
        return a;
    }
}
