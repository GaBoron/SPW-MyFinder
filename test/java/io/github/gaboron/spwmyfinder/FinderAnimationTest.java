package io.github.gaboron.spwmyfinder;

import com.xuncorp.spw.workshop.api.PlaybackExtensionPoint.LyricsLine;
import com.xuncorp.spw.workshop.api.PlaybackExtensionPoint.LyricsLine.Cell;
import java.util.Arrays;
import java.util.List;
import org.junit.Test;
import static org.junit.Assert.*;

public class FinderAnimationTest {
    private final FinderAnimation animation = new FinderAnimation(560, 24);
    private final LyricCue plain = new LyricCue("云慢慢散开", 0, 2000, List.of());
    private final LyricCue timed = LyricCue.from(new LyricsLine(5000, 7000,
            List.of(new Cell(5000, 6000, "风"), new Cell(6000, 7000, "风")), "风风", ""));

    @Test public void lineRisesThenStopsDrawing() {
        animation.draw(plain, PlaybackClock.INITIAL, 0);
        animation.draw(plain, PlaybackClock.INITIAL, 100_000_000);
        double entering = verticalCenter();
        animation.draw(plain, PlaybackClock.INITIAL, 500_000_000);
        assertTrue(entering > verticalCenter() + 3);
        assertFalse(animation.moving());
        assertFalse(animation.draw(plain, PlaybackClock.INITIAL, 600_000_000));
    }

    @Test public void interruptedTransitionStartsFromTheVisibleFrame() {
        animation.draw(plain, PlaybackClock.INITIAL, 0);
        animation.draw(plain, PlaybackClock.INITIAL, 130_000_000);
        int[] before = snapshot();
        animation.draw(timed, PlaybackClock.INITIAL, 130_000_000);
        assertArrayEquals(before, snapshot());
        animation.draw(timed, PlaybackClock.INITIAL, 245_000_000);
        assertFalse(Arrays.equals(before, snapshot()));
        animation.draw(LyricCue.EMPTY, PlaybackClock.INITIAL, 250_000_000);
        assertFalse(animation.moving());
        assertEquals(0, coverage(0, 560));
    }

    @Test public void pauseFreezesTheSweepAndSeekMovesItBackWithoutReentering() {
        var clock = new PlaybackClock(5000, 0, true);
        animation.draw(timed, clock, 0);
        animation.draw(timed, clock, 1_000_000_000);
        assertTrue(animation.moving());
        assertTrue(coverage(0, 280) > coverage(280, 560) * 1.2);
        var paused = clock.withPlaying(false, 1_000_000_000);
        var still = snapshot();
        assertFalse(animation.draw(timed, paused, 3_000_000_000L));
        assertFalse(animation.moving());
        assertArrayEquals(still, snapshot());
        var seek = paused.withPosition(5000, 3_000_000_000L);
        animation.draw(timed, seek, 3_000_000_000L);
        long unsung = coverage(0, 280);
        assertTrue(unsung > 0);
        var resumed = seek.withPlaying(true, 3_000_000_000L);
        animation.draw(timed, resumed, 5_100_000_000L);
        assertTrue(coverage(0, 280) > unsung * 1.3);
        assertFalse(animation.moving());
    }

    @Test public void unsungTextRemainsReadableAndSettlesOnTheOriginalMask() {
        var paused = new PlaybackClock(5000, 0, false);
        animation.draw(timed, paused, 0);
        animation.draw(timed, paused, 500_000_000L);
        long unsung = coverage(280, 560);
        animation.draw(timed, new PlaybackClock(7000, 0, false), 600_000_000L);
        long complete = coverage(280, 560);
        assertTrue(complete > 0);
        assertEquals(0.72, (double) unsung / complete, 0.01);
        var original = new FinderLine(timed, 560, 24);
        int[] frame = snapshot();
        for (int i = 0; i < frame.length; i++) {
            assertEquals(original.mask()[i] >>> 24, frame[i] >>> 24);
        }
    }

    @Test public void colorOutlineSitsBehindTheInkAndClearsWithTheLine() {
        int[] mask = new int[5 * 5];
        mask[12] = 0xffffffff;
        mask[13] = 0x80808080;
        int[] clean = mask.clone();
        int[] result = new int[mask.length];
        FinderBitmap.outline(mask, result, 5);
        assertArrayEquals(clean, mask);
        assertEquals(mask[12], result[12]);
        assertEquals(0, result[11] & 0xffffff);
        assertTrue((result[11] >>> 24) > 0);
        assertTrue((result[17] >>> 24) > (result[7] >>> 24));
        assertEquals(0x808080, result[13] & 0xffffff);
        assertTrue((result[13] >>> 24) > 128);
        assertEquals(0, result[0]);
        Arrays.fill(mask, 0);
        FinderBitmap.outline(mask, result, 5);
        assertArrayEquals(mask, result);
    }

    @Test public void timingsFollowTextOffsetsAndRejectMismatchedSources() {
        var cells = List.of(new Cell(10, 20, "河"), new Cell(20, 40, "流"));
        var spaced = LyricCue.from(new LyricsLine(10, 40, cells, "河  流", ""));
        assertEquals(4, spaced.words().getLast().endOffset());
        assertTrue(LyricCue.from(new LyricsLine(10, 40, cells, "河畔", "")).words().isEmpty());
        assertTrue(LyricCue.from(new LyricsLine(10, 40, cells.reversed(), "流河", "")).words().isEmpty());
        var whole = List.of(new Cell(10, 40, "河流"));
        assertTrue(LyricCue.from(new LyricsLine(10, 40, whole, "河流", "")).words().isEmpty());
    }

    private int[] snapshot() {
        var frame = animation.image();
        return frame.getRGB(0, 0, frame.getWidth(), frame.getHeight(), null, 0, frame.getWidth());
    }

    private long coverage(int from, int to) {
        var frame = animation.image();
        long alpha = 0;
        for (int y = 0; y < frame.getHeight(); y++) {
            for (int x = from; x < to; x++) alpha += frame.getRGB(x, y) >>> 24;
        }
        return alpha;
    }

    private double verticalCenter() {
        var frame = animation.image();
        double weighted = 0;
        for (int y = 0; y < frame.getHeight(); y++) {
            for (int x = 0; x < frame.getWidth(); x++) weighted += y * (frame.getRGB(x, y) >>> 24);
        }
        return weighted / coverage(0, frame.getWidth());
    }
}
