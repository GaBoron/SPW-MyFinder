package io.github.gaboron.spwmyfinder;

import com.xuncorp.spw.workshop.api.PlaybackExtensionPoint;
import java.util.List;
import java.util.function.Consumer;
import java.util.regex.Pattern;

/** Only observes the lyrics selected by SPW, including lyrics supplied by another plugin. */
public final class PlaybackLyrics implements PlaybackExtensionPoint {
    private static final Pattern LINE_BREAK = Pattern.compile("\\h*\\R(?:\\h|\\R)*");
    private final Consumer<String> display;

    public PlaybackLyrics() {
        this(MyFinderPlugin::showLine);
    }

    PlaybackLyrics(Consumer<String> display) {
        this.display = display;
    }

    @Override
    public String onBeforeLoadLyrics(MediaItem item) {
        display.accept("");
        return null;
    }

    @Override
    public void onLyricsLineUpdated(LyricsLine line) {
        String text = line == null ? null : line.getPureMainText();
        display.accept(text == null ? "" : LINE_BREAK.matcher(text).replaceAll(" ").strip());
    }

    @Override
    public void onLyricsLinesUpdated(List<LyricsLine> lines) {
        if (lines.isEmpty()) display.accept("");
    }

    @Override
    public void onStateChanged(State state) {
        if (state == State.Idle || state == State.Ended) display.accept("");
    }
}
