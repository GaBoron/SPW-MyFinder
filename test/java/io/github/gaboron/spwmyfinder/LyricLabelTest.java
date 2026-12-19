package io.github.gaboron.spwmyfinder;

import java.awt.image.BufferedImage;
import javax.swing.SwingUtilities;
import org.junit.Test;
import static org.junit.Assert.*;

public class LyricLabelTest {
    @Test public void fitsLongMixedTextWithinTransparentEdges() throws Exception {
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
            assertTrue(right > 440 && right < image.getWidth() - 1);
        });
    }
}
