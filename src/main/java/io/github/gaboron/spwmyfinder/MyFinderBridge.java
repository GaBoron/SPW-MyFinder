package io.github.gaboron.spwmyfinder;

import com.sun.jna.Native;
import com.sun.jna.platform.win32.Kernel32;
import com.sun.jna.platform.win32.User32;
import com.sun.jna.platform.win32.Win32Exception;
import com.sun.jna.platform.win32.WinDef;
import com.sun.jna.platform.win32.WinUser;
import java.util.function.Consumer;
import java.util.concurrent.locks.LockSupport;

/** A Win32 window must process messages and be destroyed on the thread that created it. */
final class MyFinderBridge implements AutoCloseable {
    private static final int LINE_CHANGED = WinUser.WM_USER + 1;
    private static final int PM_REMOVE = 1;
    private static final long FRAME_NS = 1_000_000_000L / 60;
    private static final User32 USER = User32.INSTANCE;
    private static final System.Logger LOG = System.getLogger("SPW MyFinder");
    private final Thread thread;
    private final Consumer<MyFinderBridge> onFailure;
    private int threadId;
    private LyricCue latest = LyricCue.EMPTY;
    private PlaybackClock clock = PlaybackClock.INITIAL;
    private boolean closed;

    static boolean finderRunning() {
        return finderWindow() != null;
    }

    static WinDef.HWND finderWindow() {
        return USER.FindWindow("MyFinderApp", null);
    }

    MyFinderBridge(Consumer<MyFinderBridge> onFailure) {
        this.onFailure = onFailure;
        thread = Thread.ofPlatform().daemon().name("SPW MyFinder lyrics").start(this::run);
    }

    synchronized void submit(LyricCue cue, PlaybackClock anchor) {
        if (closed || (cue.equals(latest) && clock.equals(anchor))) return;
        latest = cue;
        clock = anchor;
        // The first frame is read directly once the thread has a message queue.
        if (threadId != 0) wake();
    }

    private void wake() {
        if (USER.PostThreadMessage(threadId, LINE_CHANGED, null, null) == 0) {
            throw new Win32Exception(Native.getLastError());
        }
    }

    private void run() {
        try {
            var message = new WinUser.MSG();
            USER.PeekMessage(message, null, 0, 0, 0);
            synchronized (this) {
                if (closed) return;
                threadId = Kernel32.INSTANCE.GetCurrentThreadId();
            }
            try (var window = new FinderSourceWindow()) {
                while (true) {
                    LyricCue cue;
                    PlaybackClock anchor;
                    synchronized (this) {
                        if (closed) return;
                        cue = latest;
                        anchor = clock;
                    }
                    long now = System.nanoTime();
                    if (window.display(cue, anchor, now)) {
                        while (USER.PeekMessage(message, null, 0, 0, PM_REMOVE)) {
                            if (message.message == WinUser.WM_QUIT) return;
                            if (message.hWnd != null) USER.DispatchMessage(message);
                        }
                        LockSupport.parkNanos(FRAME_NS - (System.nanoTime() - now));
                        continue;
                    }
                    // No timer or polling when the line is settled, paused or blank.
                    int result = USER.GetMessage(message, null, 0, 0);
                    if (result == -1) throw new Win32Exception(Native.getLastError());
                    if (result == 0) break;
                    if (message.hWnd != null) USER.DispatchMessage(message);
                }
            }
        } catch (RuntimeException | LinkageError error) {
            LOG.log(System.Logger.Level.WARNING, "顶栏歌词不可用，改用桌面歌词", error);
        } finally {
            synchronized (this) {
                threadId = 0;
                if (!closed) onFailure.accept(this);
                closed = true;
            }
        }
    }

    @Override
    public void close() {
        synchronized (this) {
            if (closed) return;
            closed = true;
            if (threadId != 0) wake();
        }
        try {
            // Finish unregistering the class before a fast plugin restart.
            thread.join(1500);
            if (thread.isAlive()) LOG.log(System.Logger.Level.WARNING, "歌词窗口仍在关闭");
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }
}
