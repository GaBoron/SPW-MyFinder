package io.github.gaboron.spwmyfinder;

import java.awt.Color;
import java.awt.GraphicsConfiguration;
import java.awt.GraphicsDevice.WindowTranslucency;
import java.awt.GraphicsEnvironment;
import java.awt.Point;
import java.awt.Toolkit;
import java.awt.Window;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import javax.swing.JDialog;

/** Lazily creates one transparent, non-activating desktop window on the AWT event thread. */
final class LyricsWindow {
    private JDialog dialog;
    private LyricLabel label;
    private boolean unavailable;

    void display(String line) {
        if (unavailable) return;
        if (line.isBlank()) {
            if (dialog != null) dialog.setVisible(false);
            return;
        }
        if (dialog == null) {
            var device = GraphicsEnvironment.getLocalGraphicsEnvironment().getDefaultScreenDevice();
            if (!device.isWindowTranslucencySupported(WindowTranslucency.PERPIXEL_TRANSLUCENT)) {
                unavailable = true;
                System.getLogger("SPW MyFinder").log(System.Logger.Level.WARNING, "当前显示器不支持透明歌词窗口");
                return;
            }
            create(device.getDefaultConfiguration());
        }
        label.setLine(line);
        if (!dialog.isVisible()) dialog.setVisible(true);
    }

    private void create(GraphicsConfiguration screen) {
        dialog = new JDialog((Window) null, "SPW MyFinder Lyrics");
        dialog.setUndecorated(true);
        dialog.setType(Window.Type.UTILITY);
        dialog.setFocusableWindowState(false);
        dialog.setAutoRequestFocus(false);
        dialog.setBackground(new Color(0, 0, 0, 0));
        dialog.setAlwaysOnTop(true);

        label = new LyricLabel();
        dialog.setContentPane(label);
        var bounds = screen.getBounds();
        var insets = Toolkit.getDefaultToolkit().getScreenInsets(screen);
        int usableWidth = bounds.width - insets.left - insets.right;
        int width = Math.min(840, usableWidth);
        int height = 52;
        dialog.setBounds(bounds.x + insets.left + (usableWidth - width) / 2,
                bounds.y + bounds.height - insets.bottom - height - 64, width, height);

        var drag = new MouseAdapter() {
            private Point origin;

            @Override public void mousePressed(MouseEvent event) {
                origin = event.getPoint();
            }

            @Override public void mouseDragged(MouseEvent event) {
                if (origin != null) {
                    dialog.setLocation(event.getXOnScreen() - origin.x, event.getYOnScreen() - origin.y);
                }
            }
        };
        label.addMouseListener(drag);
        label.addMouseMotionListener(drag);
    }

    void dispose() {
        if (dialog != null) dialog.dispose();
    }
}
