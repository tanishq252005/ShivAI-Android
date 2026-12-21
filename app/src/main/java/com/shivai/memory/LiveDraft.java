package com.shivai.memory;

import java.util.ArrayDeque;
import java.util.Deque;

/** Keeps a bounded, persistent live preview, independent of the saved transcript. */
final class LiveDraft {
    private final Deque<String> lines = new ArrayDeque<>();
    private static final int MAX_LINES = 6, MAX_CHARS = 900;
    void append(String text) {
        if (text == null || text.trim().isEmpty()) return;
        lines.addLast(text.trim());
        while (lines.size() > MAX_LINES) lines.removeFirst();
    }
    String display(String partial) {
        StringBuilder out = new StringBuilder();
        for (String line : lines) { if (out.length()>0) out.append('\n'); out.append(line); }
        if (partial != null && !partial.trim().isEmpty()) {
            if (out.length()>0) out.append('\n');
            out.append(partial.trim());
        }
        if (out.length()>MAX_CHARS) return "…"+out.substring(out.length()-MAX_CHARS);
        return out.length()==0 ? "Listening for speech…" : out.toString();
    }
}

