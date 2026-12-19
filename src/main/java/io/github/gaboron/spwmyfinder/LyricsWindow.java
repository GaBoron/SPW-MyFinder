package io.github.gaboron.spwmyfinder;

import java.awt.Color;
import java.awt.EventQueue;
import java.awt.GraphicsConfiguration;
import java.awt.GraphicsDevice.WindowTranslucency;
import java.awt.GraphicsEnvironment;
import java.awt.Point;
import java.awt.Toolkit;
import java.awt.Window;
import java.awt.event.MouseAdapter;
import java.awt.event.MouseEvent;
import javax.swing.JDialog;
import javax.swing.Timer;

/** Routes each line on the AWT event thread. The desktop window is the fallback. */
final class LyricsWindow {
    // Keep the capture alive across brief lyric gaps. SW_HIDE can make MyFinder
    // briefly show a black preview. Longer gaps should release the media controls.
    private final Timer releaseAfterGap = new Timer(2000, event -> closeBridge());
    private MyFinderBridge bridge;
    private boolean bridgeFailed;
    private LyricCue current = LyricCue.EMPTY;
    private PlaybackClock clock = PlaybackClock.INITIAL;
    private JDialog dialog;
    private LyricLabel label;
    private boolean unavailable;

    LyricsWindow() {
        releaseAfterGap.setRepeats(false);
    }

    void resetClock() {
        clock = PlaybackClock.INITIAL;
    }

    void position(long position, long now, boolean seek) {
        clock = clock.withPosition(position, now);
        if (seek && (position < current.startMs()
                || (current.endMs() > current.startMs() && position >= current.endMs()))) {
            display(LyricCue.EMPTY);
            return;
        }
        updateProgress();
    }

    void playing(boolean playing, long now) {
        clock = clock.withPlaying(playing, now);
        updateProgress();
    }

    private void updateProgress() {
        if (bridge != null && !current.words().isEmpty()) bridge.submit(current, clock);
    }

    void display(LyricCue cue) {
        current = cue;
        if (useFinder(cue)) {
            if (dialog != null) dialog.setVisible(false);
            return;
        }
        showDesktop(cue.text());
    }

    private boolean useFinder(LyricCue cue) {
        if (bridgeFailed || (bridge == null && cue.text().isEmpty())) return false;
        try {
            if (!MyFinderBridge.finderRunning()) {
                closeBridge();
                return false;
            }
            if (bridge == null) bridge = new MyFinderBridge(this::bridgeUnavailable);
            bridge.submit(cue, clock);
            if (cue.text().isEmpty()) {
                if (!releaseAfterGap.isRunning()) releaseAfterGap.start();
            } else {
                releaseAfterGap.stop();
            }
            return true;
        } catch (LinkageError | RuntimeException error) {
            bridgeFailed = true;
            System.getLogger("SPW MyFinder").log(System.Logger.Level.WARNING, "无法连接 MyFinder", error);
            closeBridge();
            return false;
        }
    }

    private void bridgeUnavailable(MyFinderBridge failed) {
        EventQueue.invokeLater(() -> {
            if (bridge != failed) return;
            releaseAfterGap.stop();
            bridge = null;
            bridgeFailed = true;
            showDesktop(current.text());
        });
    }

    private void showDesktop(String line) {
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
        closeBridge();
        if (dialog != null) dialog.dispose();
    }

    private void closeBridge() {
        releaseAfterGap.stop();
        var old = bridge;
        bridge = null;
        if (old != null) old.close();
    }
}
