package io.github.gaboron.spwmyfinder;

import com.sun.jna.Native;
import com.sun.jna.platform.win32.Kernel32;
import com.sun.jna.platform.win32.User32;
import com.sun.jna.platform.win32.Win32Exception;
import com.sun.jna.platform.win32.WinDef;
import com.sun.jna.platform.win32.WinUser;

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
    private final int width;
    private final FinderAnimation animation;
    private final FinderBitmap bitmap;

    FinderSourceWindow() {
        width = Math.clamp(USER.GetSystemMetrics(WinUser.SM_CXSCREEN) / 2, 480, 960);
        animation = new FinderAnimation(width);
        type.cbSize = type.size();
        type.lpszClassName = CLASS_NAME;
        type.hInstance = Kernel32.INSTANCE.GetModuleHandle(null);
        type.lpfnWndProc = (WinUser.WindowProc) USER::DefWindowProc;
        var atom = USER.RegisterClassEx(type);
        if (atom == null || atom.intValue() == 0) throw new Win32Exception(Native.getLastError());
        try {
            int styles = WinUser.WS_EX_LAYERED | WS_EX_TOOLWINDOW | WS_EX_NOACTIVATE | WinUser.WS_EX_TRANSPARENT;
            handle = USER.CreateWindowEx(styles, CLASS_NAME, TITLE, WinUser.WS_POPUP,
                    left(), 0, width, FinderBitmap.HEIGHT, null, null, type.hInstance, null);
            if (handle == null) throw new Win32Exception(Native.getLastError());
            try {
                bitmap = new FinderBitmap(width);
            } catch (RuntimeException | Error failure) {
                USER.DestroyWindow(handle);
                throw failure;
            }
        } catch (RuntimeException | Error failure) {
            USER.UnregisterClass(CLASS_NAME, type.hInstance);
            throw failure;
        }
    }

    private int left() {
        // The primary monitor need not be the leftmost monitor.
        return USER.GetSystemMetrics(WinUser.SM_XVIRTUALSCREEN) - width - 64;
    }

    boolean display(LyricCue cue, PlaybackClock clock, long nowNs) {
        if (animation.draw(cue, clock, nowNs)) {
            bitmap.publish(handle, left(), animation.image());
            if (!USER.IsWindowVisible(handle)) USER.ShowWindow(handle, WinUser.SW_SHOWNOACTIVATE);
        }
        return animation.moving();
    }

    @Override
    public void close() {
        bitmap.close();
        USER.DestroyWindow(handle);
        if (!USER.UnregisterClass(CLASS_NAME, type.hInstance)) {
            throw new Win32Exception(Native.getLastError());
        }
    }
}
