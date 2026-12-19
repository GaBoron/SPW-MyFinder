package io.github.gaboron.spwmyfinder;

import com.xuncorp.spw.workshop.api.PlaybackExtensionPoint.LyricsLine;
import com.xuncorp.spw.workshop.api.PlaybackExtensionPoint.MediaItem;
import com.xuncorp.spw.workshop.api.PlaybackExtensionPoint.State;
import java.util.List;
import java.util.concurrent.atomic.AtomicReference;
import org.junit.Test;
import static org.junit.Assert.*;

public class PlaybackLyricsTest {
    private final AtomicReference<String> visible = new AtomicReference<>();
    private final PlaybackLyrics playback = new PlaybackLyrics(cue -> visible.set(cue.text()));
    private final LyricsLine line = new LyricsLine(0, 2000, List.of(), "  第一行\r\n 第二行  ", "translation");

    @Test public void displaysOnlyTheMainLineAndKeepsItWhenPaused() {
        playback.onLyricsLineUpdated(line);
        assertEquals("第一行 第二行", visible.get());
        playback.onIsPlayingChanged(false);
        assertEquals("第一行 第二行", visible.get());
    }

    @Test public void clearsOldTextWithoutProvidingReplacementLyrics() {
        playback.onLyricsLineUpdated(line);
        var next = new MediaItem("Title", "Artist", "Album", "Artist", "next.flac");
        assertNull(playback.onBeforeLoadLyrics(next));
        assertEquals("", visible.get());
    }

    @Test public void emptyLyricsAndTerminalStatesClearTheWindow() {
        for (State state : List.of(State.Idle, State.Ended)) {
            playback.onLyricsLineUpdated(line);
            playback.onStateChanged(state);
            assertEquals("", visible.get());
        }
        playback.onLyricsLineUpdated(line);
        playback.onLyricsLineUpdated(null);
        assertEquals("", visible.get());
        playback.onLyricsLineUpdated(line);
        playback.onLyricsLinesUpdated(List.of());
        assertEquals("", visible.get());
    }
}
