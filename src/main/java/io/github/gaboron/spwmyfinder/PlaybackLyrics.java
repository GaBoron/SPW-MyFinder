package io.github.gaboron.spwmyfinder;

import com.xuncorp.spw.workshop.api.PlaybackExtensionPoint;
import java.util.List;
import java.util.function.Consumer;

/** Only observes the lyrics selected by SPW, including lyrics supplied by another plugin. */
public final class PlaybackLyrics implements PlaybackExtensionPoint {
    private final Consumer<LyricCue> display;

    public PlaybackLyrics() {
        this(cue -> MyFinderPlugin.dispatch(window -> window.display(cue)));
    }

    PlaybackLyrics(Consumer<LyricCue> display) {
        this.display = display;
    }

    @Override
    public String onBeforeLoadLyrics(MediaItem item) {
        MyFinderPlugin.dispatch(LyricsWindow::resetClock);
        display.accept(LyricCue.EMPTY);
        return null;
    }

    @Override
    public void onLyricsLineUpdated(LyricsLine line) {
        display.accept(LyricCue.from(line));
    }

    @Override
    public void onPositionUpdated(long position) {
        long now = System.nanoTime();
        MyFinderPlugin.dispatch(window -> window.position(position, now, false));
    }

    @Override
    public void onSeekTo(long position) {
        long now = System.nanoTime();
        MyFinderPlugin.dispatch(window -> window.position(position, now, true));
    }

    @Override
    public void onIsPlayingChanged(boolean playing) {
        long now = System.nanoTime();
        MyFinderPlugin.dispatch(window -> window.playing(playing, now));
    }

    @Override
    public void onLyricsLinesUpdated(List<LyricsLine> lines) {
        if (lines.isEmpty()) display.accept(LyricCue.EMPTY);
    }

    @Override
    public void onStateChanged(State state) {
        if (state == State.Idle || state == State.Ended) {
            MyFinderPlugin.dispatch(LyricsWindow::resetClock);
            display.accept(LyricCue.EMPTY);
        }
    }
}
