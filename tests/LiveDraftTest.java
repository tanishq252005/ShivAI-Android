package com.shivai.memory;
public final class LiveDraftTest {
    public static void main(String[] args) {
        LiveDraft draft = new LiveDraft();
        check(draft.display("").equals("Listening for speech…"));
        draft.append("first complete sentence");
        check(draft.display("next phrase").equals("first complete sentence\nnext phrase"));
        check(draft.display("").equals("first complete sentence"));
        draft.append("");
        check(draft.display("").equals("first complete sentence"));
        for (int i=0;i<10;i++) draft.append("sentence "+i);
        check(!draft.display("").contains("first complete"));
        check(draft.display("").endsWith("sentence 9"));
        StringBuilder longText=new StringBuilder();for(int i=0;i<2000;i++)longText.append('x');
        check(draft.display(longText.toString()).length()<=901);
        System.out.println("LiveDraftTest passed");
    }
    private static void check(boolean condition){if(!condition)throw new AssertionError("Live draft check failed");}
}

