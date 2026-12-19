package io.github.gaboron.spwmyfinder;

import java.awt.image.BufferedImage;
import javax.swing.SwingUtilities;
import org.junit.Test;
import static org.junit.Assert.*;

public class LyricLabelTest {
    @Test public void lyricGapProducesTransparentPixels() {
        var animation = new FinderAnimation(480, 24);
        animation.draw(new LyricCue("上一句", 0, 0, java.util.List.of()), PlaybackClock.INITIAL, 0);
        animation.draw(LyricCue.EMPTY, PlaybackClock.INITIAL, 500_000_000L);
        var blank = animation.image();
        int[] pixels = blank.getRGB(0, 0, blank.getWidth(), blank.getHeight(), null, 0, blank.getWidth());
        assertArrayEquals(new int[pixels.length], pixels);
    }

    @Test public void finderUsesPremultipliedPixelsAndTransparentEdges() {
        var cue = new LyricCue("晨光 Morning · 明日の空 ".repeat(4), 0, 0, java.util.List.of());
        for (int height : new int[] {20, 24, 30, 36, 48}) {
            var animation = new FinderAnimation(20 * height, height);
            animation.draw(cue, PlaybackClock.INITIAL, 0);
            animation.draw(cue, PlaybackClock.INITIAL, 600_000_000L);
            var longLine = animation.image();
            assertEquals(BufferedImage.TYPE_INT_ARGB_PRE, longLine.getType());
            assertEquals(height, longLine.getHeight());
            assertFitted(longLine);
        }
    }

    @Test public void desktopFitsLongMixedTextWithinTransparentEdges() throws Exception {
        SwingUtilities.invokeAndWait(() -> {
            var label = new LyricLabel();
            label.setSize(480, 52);
            label.setLine("雨后，清晨的风 Morning light ".repeat(5));
            var image = new BufferedImage(480, 52, BufferedImage.TYPE_INT_ARGB);
            var g = image.createGraphics();
            try {
                label.paint(g);
            } finally {
                g.dispose();
            }
            assertFitted(image);
        });
    }

    private static void assertFitted(BufferedImage image) {
        int left = image.getWidth();
        int right = -1;
        for (int y = 0; y < image.getHeight(); y++) {
            for (int x = 0; x < image.getWidth(); x++) {
                if ((image.getRGB(x, y) >>> 24) == 0) continue;
                assertTrue(y > 0 && y < image.getHeight() - 1);
                left = Math.min(left, x);
                right = Math.max(right, x);
            }
        }
        assertTrue(left > 0 && left < 40);
        assertTrue(right > image.getWidth() - 40 && right < image.getWidth() - 1);
    }
}
