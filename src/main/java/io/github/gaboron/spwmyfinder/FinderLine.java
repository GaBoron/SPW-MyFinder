package io.github.gaboron.spwmyfinder;

import java.awt.Color;
import java.awt.RenderingHints;
import java.awt.font.TextHitInfo;
import java.awt.font.TextLayout;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.text.Bidi;
import java.text.BreakIterator;
import java.util.Arrays;
import java.util.Locale;

/** Shape and rasterize once per line. Use the actual caret positions for the highlight,
 * including punctuation, proportional Latin characters and spaces between words. */
final class FinderLine {
    private final LyricCue cue;
    private final int[] mask;
    private final float[] edges;
    private final float[] centers;
    final int firstX;
    final int lastX;

    FinderLine(LyricCue cue, int width, int height) {
        this.cue = cue;
        var image = new BufferedImage(width, height, BufferedImage.TYPE_INT_ARGB_PRE);
        mask = ((DataBufferInt) image.getRaster().getDataBuffer()).getData();
        centers = new float[width];
        edges = new float[cue.words().size() + 1];
        var g = image.createGraphics();
        try {
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            g.setRenderingHint(RenderingHints.KEY_FRACTIONALMETRICS, RenderingHints.VALUE_FRACTIONALMETRICS_OFF);
            var font = FinderTypography.forText(cue.text(), height);
            var layout = new TextLayout(cue.text(), font, g.getFontRenderContext());
            var bounds = layout.getBounds();
            double scale = Math.min(1, Math.min((width - 12) / Math.max(1, bounds.getWidth()),
                    (height - 4) / Math.max(1, bounds.getHeight())));
            int x = (int) Math.round(width * 0.5 - scale * bounds.getCenterX());
            int y = (int) Math.round(height * 0.5 - scale * bounds.getCenterY());
            g.translate(x, y);
            g.scale(scale, scale);
            g.setColor(Color.WHITE);
            // Keep font hinting at small sizes. The hinted ink can extend beyond the outline.
            layout.draw(g, 0, 0);
            sharpenEdges();
            int left = 0;
            int right = width;
            while (left < right && !inkAt(left, 0)) left++;
            while (right > left && !inkAt(right - 1, 0)) right--;
            firstX = left;
            lastX = right;
            groupGlyphs(layout, x, scale);
            edges[0] = firstX;
            for (int i = 1; i < edges.length; i++) {
                int offset = cue.words().get(i - 1).endOffset();
                float caret = layout.getCaretInfo(TextHitInfo.trailing(offset - 1))[0];
                edges[i] = Math.clamp((float) (x + scale * caret), edges[i - 1], (float) lastX);
            }
            edges[edges.length - 1] = lastX;
        } finally {
            g.dispose();
        }
    }

    // Increase contrast around half coverage without hard-thresholding diagonals.
    private void sharpenEdges() {
        for (int i = 0; i < mask.length; i++) {
            int a = mask[i] >>> 24;
            if (a == 0 || a == 255) continue;
            float t = a / 255f;
            float smooth = t * t * (3 - 2 * t);
            mask[i] = Math.round(255 * (t + 0.65f * (smooth - t))) * 0x01010101;
        }
    }

    /** Move a grapheme as one unit. When ink crosses a boundary (e.g. a ligature),
     * keep the adjacent characters together rather than pulling a stroke apart. */
    private void groupGlyphs(TextLayout layout, double x, double scale) {
        int start = firstX;
        var iterator = BreakIterator.getCharacterInstance(Locale.ROOT);
        iterator.setText(cue.text());
        if (layout.isLeftToRight() && !Bidi.requiresBidi(cue.text().toCharArray(), 0, cue.text().length())) {
            for (int offset = iterator.next(); offset != BreakIterator.DONE; offset = iterator.next()) {
                if (offset == cue.text().length()) break;
                float caret = layout.getCaretInfo(TextHitInfo.trailing(offset - 1))[0];
                int end = (int) Math.round(x + scale * caret);
                if (end <= start || end >= lastX || (inkAt(end - 1, 32) && inkAt(end, 32))) continue;
                Arrays.fill(centers, start, end, (start + end) * 0.5f);
                start = end;
            }
        }
        Arrays.fill(centers, start, lastX, (start + lastX) * 0.5f);
    }

    private boolean inkAt(int column, int threshold) {
        for (int index = column; index < mask.length; index += centers.length) {
            if ((mask[index] >>> 24) > threshold) return true;
        }
        return false;
    }

    float centerAt(int x) {
        return x < firstX || x >= lastX ? x : centers[x];
    }

    int[] mask() {
        return mask;
    }

    float highlightAt(long positionMs) {
        if (cue.words().isEmpty() || positionMs < 0) return Float.POSITIVE_INFINITY;
        for (int i = 0; i < cue.words().size(); i++) {
            var word = cue.words().get(i);
            if (positionMs < word.startMs()) return edges[i];
            long end = word.endMs();
            if (i + 1 < cue.words().size()) end = Math.min(end, cue.words().get(i + 1).startMs());
            if (positionMs < end) {
                float t = (float) (positionMs - word.startMs()) / (end - word.startMs());
                return edges[i] + (edges[i + 1] - edges[i]) * t;
            }
        }
        return Float.POSITIVE_INFINITY;
    }
}
