package io.github.gaboron.spwmyfinder;

import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;
import java.util.Arrays;

/** One frame buffer per source. Only line changes and timed singing need a frame clock. */
final class FinderAnimation {
    private static final int HEIGHT = FinderBitmap.HEIGHT;
    private static final int RISE_MS = 340;
    private static final int STAGGER_MS = 86;
    private static final int FEATHER = 14;
    private final int width;
    private final BufferedImage image;
    private final int[] pixels;
    private final int[] outgoing;
    private LyricCue current = LyricCue.EMPTY;
    private FinderLine line;
    private long changedNs;
    private FinderLine previous;
    private float waveWidth;
    private float paintedEdge = Float.NaN;
    private boolean moving;

    FinderAnimation(int width) {
        this.width = width;
        image = new BufferedImage(width, HEIGHT, BufferedImage.TYPE_INT_ARGB_PRE);
        pixels = ((DataBufferInt) image.getRaster().getDataBuffer()).getData();
        outgoing = new int[pixels.length];
    }

    BufferedImage image() {
        return image;
    }

    boolean moving() {
        return moving;
    }

    /** Return false for unchanged pixels, including paused or already finished lines. */
    boolean draw(LyricCue cue, PlaybackClock clock, long nowNs) {
        boolean changed = !current.equals(cue);
        if (changed) {
            previous = line;
            // Snapshot the actual intermediate frame on rapid changes, avoiding a jump
            // to the final pose of a line that has not yet settled.
            if (previous != null) System.arraycopy(pixels, 0, outgoing, 0, pixels.length);
            current = cue;
            line = cue.text().isEmpty() ? null : new FinderLine(cue, width);
            waveWidth = Math.max(320, Math.max(span(line), span(previous)));
            changedNs = nowNs;
            paintedEdge = Float.NaN;
        }
        if (line == null) {
            previous = null;
            if (changed) Arrays.fill(pixels, 0);
            moving = false;
            return changed;
        }

        long position = clock.at(nowNs);
        float edge = line.highlightAt(position);
        float elapsed = (nowNs - changedNs) / 1_000_000f;
        boolean entering = elapsed < RISE_MS + STAGGER_MS;
        boolean sweep = clock.playing() && position >= 0 && !cue.words().isEmpty()
                && position < cue.words().getLast().endMs();
        moving = entering || sweep;
        if (!entering) previous = null;
        if (!entering && edge == paintedEdge) return false;
        paintedEdge = entering ? Float.NaN : edge;
        Arrays.fill(pixels, 0);
        for (int x = 0; x < width; x++) {
            boolean inside = x >= line.firstX && x < line.lastX;
            if (previous != null) {
                float exit = remaining(previous.centerAt(x), elapsed);
                if (exit > 0) column(outgoing, x, (exit - 1) * HEIGHT, Math.min(1f, exit * 1.5f));
            }
            if (!inside) continue;
            float center = line.centerAt(x);
            float remaining = entering ? remaining(center, elapsed) : 0;
            float distance = (edge - x) / FEATHER;
            float lit = Math.clamp(0.5f + distance * 0.5f, 0f, 1f);
            float alpha = (0.54f + 0.46f * lit) * Math.min(1f, (1 - remaining) * 1.35f);
            float offset = (edge - center) / 28f;
            float lift = 2.4f * Math.max(0, 1 - offset * offset);
            column(line.mask(), x, remaining * (previous != null ? HEIGHT : 24) - lift, alpha);
        }
        return true;
    }

    private static int span(FinderLine value) {
        return value == null ? 0 : value.lastX - value.firstX;
    }

    private float remaining(float x, float elapsed) {
        float phase = Math.clamp(0.5f + (x - width * 0.5f) / waveWidth, 0f, 1f);
        float t = Math.clamp((elapsed - phase * STAGGER_MS) / RISE_MS, 0f, 1f);
        return (1 - t) * (1 - t) * (1 - t);
    }

    /** Sample the cached mask at subpixel heights. A white premultiplied pixel
     * has the same byte in each of its four channels. */
    private void column(int[] source, int x, float shift, float opacity) {
        if (opacity <= 0) return;
        int dy = (int) Math.floor(shift);
        float fraction = shift - dy;
        int end = Math.min(HEIGHT, HEIGHT + dy + 1);
        for (int y = Math.max(0, dy); y < end; y++) {
            int sy = y - dy;
            int index = sy * width + x;
            int a = sy < HEIGHT ? source[index] >>> 24 : 0;
            int b = sy > 0 ? source[index - width] >>> 24 : 0;
            int value = Math.round((a + (b - a) * fraction) * opacity);
            if (value != 0) pixels[y * width + x] = value * 0x01010101;
        }
    }
}
