package io.github.gaboron.spwmyfinder;

import java.awt.Color;
import java.awt.Font;
import java.awt.Graphics;
import java.awt.Graphics2D;
import java.awt.RenderingHints;
import java.awt.font.TextLayout;
import javax.swing.JComponent;

/** Paint plain text, even when a lyric begins with HTML-like markup. */
final class LyricLabel extends JComponent {
    private static final Font FONT = new Font(Font.DIALOG, Font.BOLD, 26);
    private static final Color SHADOW = new Color(0, 0, 0, 190);
    private String line = "";

    void setLine(String text) {
        if (line.equals(text)) return;
        line = text;
        repaint();
    }

    @Override
    protected void paintComponent(Graphics graphics) {
        paintLine((Graphics2D) graphics, line, getWidth(), getHeight(), FONT);
    }

    static void paintLine(Graphics2D graphics, String line, int width, int height, Font font) {
        if (line.isBlank() || width <= 12) return;
        var g = (Graphics2D) graphics.create();
        try {
            g.setRenderingHint(RenderingHints.KEY_TEXT_ANTIALIASING, RenderingHints.VALUE_TEXT_ANTIALIAS_ON);
            var text = new TextLayout(line, font, g.getFontRenderContext());
            float scale = Math.min(1f, (width - 12f) / Math.max(1f, text.getAdvance()));
            g.translate(width / 2.0, height / 2.0);
            g.scale(scale, scale);
            float x = -text.getAdvance() / 2;
            float y = (text.getAscent() - text.getDescent()) / 2;
            g.setColor(SHADOW);
            text.draw(g, x, y + 2);
            g.setColor(Color.WHITE);
            text.draw(g, x, y);
        } finally {
            g.dispose();
        }
    }
}
