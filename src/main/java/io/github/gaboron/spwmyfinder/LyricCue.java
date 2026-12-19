package io.github.gaboron.spwmyfinder;

import com.xuncorp.spw.workshop.api.PlaybackExtensionPoint.LyricsLine;
import java.text.Bidi;
import java.util.ArrayList;
import java.util.List;
import java.util.regex.Pattern;

/** UTF-16 offsets refer to the displayed text, including spaces omitted by some lyric providers. */
record LyricCue(String text, long startMs, long endMs, List<Word> words) {
    record Word(int endOffset, long startMs, long endMs) {}

    static final LyricCue EMPTY = new LyricCue("", 0, 0, List.of());
    private static final Pattern LINE_BREAK = Pattern.compile("\\h*\\R(?:\\h|\\R)*");

    static LyricCue from(LyricsLine source) {
        if (source == null || source.getPureMainText() == null) return EMPTY;
        String text = LINE_BREAK.matcher(source.getPureMainText()).replaceAll(" ").strip();
        if (text.isEmpty()) return EMPTY;
        return new LyricCue(text, source.getStartTime(), source.getEndTime(),
                matchWords(text, source.getLyricsCells()));
    }

    private static List<Word> matchWords(String text, List<LyricsLine.Cell> cells) {
        // A line-level timestamp is not evidence of how individual words were sung.
        if (cells == null || cells.size() < 2 || Bidi.requiresBidi(text.toCharArray(), 0, text.length())) {
            return List.of();
        }
        int index = 0;
        long lastStart = -1;
        var words = new ArrayList<Word>();
        for (var cell : cells) {
            String word = cell.getText();
            if (word == null || word.isBlank()) continue;
            long start = cell.getStartTime();
            long end = cell.getEndTime();
            if (start < 0 || start < lastStart || end <= start) return List.of();
            for (int i = 0; i < word.length(); i++) {
                char ch = word.charAt(i);
                if (Character.isWhitespace(ch)) continue;
                while (index < text.length() && Character.isWhitespace(text.charAt(index))) index++;
                if (index == text.length() || text.charAt(index++) != ch) return List.of();
            }
            words.add(new Word(index, start, end));
            lastStart = start;
        }
        if (index != text.length() || words.size() < 2 || lastStart == words.getFirst().startMs()) {
            return List.of();
        }
        return List.copyOf(words);
    }
}
