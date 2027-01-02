package com.shivai.memory;

import java.util.function.Supplier;

/** Which reading SpeechTeam keeps in automatic mode. Pure, so the app and the offline
 * evaluation (tools/AutoReplay.java) run exactly the same decision.
 * m: Shruti (Hinglish), h: IndicConformer (Hindi, "" if not run), english: asked only when
 * the passage is judged English; returns null when the English model is not installed. */
final class AutoChoice {
    private AutoChoice(){}
    /** @return {text to keep, other reading for fact checks or null} */
    static String[] pick(MixedText.Language language,int position,String m,String h,boolean hindiRan,boolean light,Supplier<String> english){
        if(language.english(m,h,position)){
            String e=english.get();
            if(e!=null&&!SoundKey.words(e).isEmpty()&&!MixedText.looped(e))return new String[]{e,null};
        }
        if(!light&&hindiRan&&MixedText.pureHindi(m,h))return new String[]{h,m};
        return new String[]{MixedText.combine(m,h,light||!hindiRan),h.isEmpty()?null:m};
    }
    /** The clean-up every kept reading gets (after EnglishWords.normalise in mixed modes):
     * names repaired against the likely names, amounts written consistently. */
    static String finish(String text,java.util.Collection<String> names){return AmountText.repair(NameMatch.repair(text,names));}
}
