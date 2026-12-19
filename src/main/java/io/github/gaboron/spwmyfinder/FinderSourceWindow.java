package io.github.gaboron.spwmyfinder;

import com.sun.jna.Native;
import com.sun.jna.platform.win32.Kernel32;
import com.sun.jna.platform.win32.User32;
import com.sun.jna.platform.win32.Win32Exception;
import com.sun.jna.platform.win32.WinDef;
import com.sun.jna.platform.win32.WinUser;
import com.sun.jna.ptr.IntByReference;
import java.nio.file.Path;
import java.util.Objects;

/** MyFinder mirrors an unowned, visible layered window. No player process or config changes. */
final class FinderSourceWindow implements AutoCloseable {
    // MyFinder recognizes this desktop lyric class without player-specific crop margins.
    static final String CLASS_NAME = "uie_eslyric_desktop_wnd_class";
    static final String TITLE = "SPW MyFinder 桌面歌词";
    private static final int WS_EX_TOOLWINDOW = 0x80;
    private static final int WS_EX_NOACTIVATE = 0x08000000;
    private static final User32 USER = User32.INSTANCE;
    private final WinUser.WNDCLASSEX type = new WinUser.WNDCLASSEX();
    private final WinDef.HWND handle;
    private FinderAnimation animation;
    private FinderBitmap bitmap;
    private WinDef.HWND currentFinder;
    private LyricCue lastCue = LyricCue.EMPTY;

    FinderSourceWindow() {
        type.cbSize = type.size();
        type.lpszClassName = CLASS_NAME;
        type.hInstance = Kernel32.INSTANCE.GetModuleHandle(null);
        type.lpfnWndProc = (WinUser.WindowProc) USER::DefWindowProc;
        var atom = USER.RegisterClassEx(type);
        if (atom == null || atom.intValue() == 0) throw new Win32Exception(Native.getLastError());
        try {
            int styles = WinUser.WS_EX_LAYERED | WS_EX_TOOLWINDOW | WS_EX_NOACTIVATE | WinUser.WS_EX_TRANSPARENT;
            handle = USER.CreateWindowEx(styles, CLASS_NAME, TITLE, WinUser.WS_POPUP,
                    left(1), 0, 1, 1, null, null, type.hInstance, null);
            if (handle == null) throw new Win32Exception(Native.getLastError());
        } catch (RuntimeException | Error failure) {
            USER.UnregisterClass(CLASS_NAME, type.hInstance);
            throw failure;
        }
    }

    private int left(int width) {
        // The primary monitor need not be the leftmost monitor.
        return USER.GetSystemMetrics(WinUser.SM_XVIRTUALSCREEN) - width - 64;
    }

    // MyFinder scales the mirrored bitmap to the bar height. Match it 1:1, and
    // recheck only on new lines so display changes do not require a plugin restart.
    private void matchBar() {
        var finder = MyFinderBridge.finderWindow();
        var bar = new WinDef.RECT();
        boolean measured = finder != null && USER.GetWindowRect(finder, bar);
        int height = bar.bottom - bar.top;
        if (!measured || height < 16 || height > 96) {
            if (bitmap != null) return;
            height = 24;
        }
        int barWidth = measured ? bar.right - bar.left : USER.GetSystemMetrics(WinUser.SM_CXSCREEN);
        int width = Math.clamp(barWidth / 4, height * 10, height * 20);
        if (animation != null && Objects.equals(finder, currentFinder)
                && animation.image().getWidth() == width && animation.image().getHeight() == height) {
            return;
        }
        var next = new FinderAnimation(width, height);
        var nextBitmap = new FinderBitmap(width, height, showsColor(finder));
        if (bitmap != null) bitmap.close();
        animation = next;
        bitmap = nextBitmap;
        currentFinder = finder;
    }

    // Monochrome MyFinder recolors every nontransparent pixel, including shadows.
    // Read this preference from the running installation when creating the bitmap.
    private static boolean showsColor(WinDef.HWND finder) {
        if (finder == null) return false;
        try {
            var pid = new IntByReference();
            if (USER.GetWindowThreadProcessId(finder, pid) == 0) return false;
            return ProcessHandle.of(Integer.toUnsignedLong(pid.getValue()))
                    .flatMap(process -> process.info().command())
                    .map(command -> Path.of(command).resolveSibling("config.ini"))
                    .map(path -> Kernel32.INSTANCE.GetPrivateProfileInt("finder", "musicLyrics_color", 0,
                            path.toString()) == 1)
                    .orElse(false);
        } catch (RuntimeException ignored) {
            // If the process or its settings are inaccessible, keep the plain mask.
            return false;
        }
    }

    boolean display(LyricCue cue, PlaybackClock clock, long nowNs) {
        if (!cue.equals(lastCue)) {
            if (!cue.text().isEmpty()) matchBar();
            lastCue = cue;
        }
        if (animation == null) return false;
        if (animation.draw(cue, clock, nowNs)) {
            bitmap.publish(handle, left(animation.image().getWidth()), animation.image());
            if (!USER.IsWindowVisible(handle)) USER.ShowWindow(handle, WinUser.SW_SHOWNOACTIVATE);
        }
        return animation.moving();
    }

    @Override
    public void close() {
        if (bitmap != null) bitmap.close();
        USER.DestroyWindow(handle);
        if (!USER.UnregisterClass(CLASS_NAME, type.hInstance)) {
            throw new Win32Exception(Native.getLastError());
        }
    }
}
