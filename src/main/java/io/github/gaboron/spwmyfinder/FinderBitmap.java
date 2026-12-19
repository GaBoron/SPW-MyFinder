package io.github.gaboron.spwmyfinder;

import com.sun.jna.Native;
import com.sun.jna.Pointer;
import com.sun.jna.platform.win32.GDI32;
import com.sun.jna.platform.win32.User32;
import com.sun.jna.platform.win32.Win32Exception;
import com.sun.jna.platform.win32.WinDef;
import com.sun.jna.platform.win32.WinGDI;
import com.sun.jna.platform.win32.WinNT;
import com.sun.jna.platform.win32.WinUser;
import com.sun.jna.ptr.PointerByReference;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;

/** One top-down, premultiplied 32-bit DIB, owned by the Win32 window thread. */
final class FinderBitmap implements AutoCloseable {
    static final int HEIGHT = 48;
    private final GDI32 gdi = GDI32.INSTANCE;
    private final WinDef.HDC dc;
    private final WinUser.BLENDFUNCTION blend = new WinUser.BLENDFUNCTION();
    private final WinUser.SIZE size;
    private final WinDef.POINT origin = new WinDef.POINT(0, 0);
    private final WinDef.POINT destination = new WinDef.POINT();
    private final Pointer bits;
    private WinDef.HBITMAP bitmap;
    private WinNT.HANDLE previous;

    FinderBitmap(int width) {
        size = new WinUser.SIZE(width, HEIGHT);
        blend.SourceConstantAlpha = (byte) 255;
        blend.AlphaFormat = WinUser.AC_SRC_ALPHA;
        var info = new WinGDI.BITMAPINFO();
        info.bmiHeader.biSize = info.bmiHeader.size();
        info.bmiHeader.biWidth = width;
        info.bmiHeader.biHeight = -HEIGHT;
        info.bmiHeader.biPlanes = 1;
        info.bmiHeader.biBitCount = 32;
        info.bmiHeader.biCompression = WinGDI.BI_RGB;
        var address = new PointerByReference();
        dc = gdi.CreateCompatibleDC(null);
        if (dc == null) throw new Win32Exception(Native.getLastError());
        try {
            bitmap = gdi.CreateDIBSection(dc, info, WinGDI.DIB_RGB_COLORS, address, null, 0);
            if (bitmap == null) throw new Win32Exception(Native.getLastError());
            bits = address.getValue();
            previous = gdi.SelectObject(dc, bitmap);
            if (previous == null) throw new Win32Exception(Native.getLastError());
        } catch (RuntimeException | Error failure) {
            close();
            throw failure;
        }
    }

    void publish(WinDef.HWND window, int left, BufferedImage frame) {
        if (frame.getWidth() != size.cx || frame.getHeight() != HEIGHT
                || frame.getType() != BufferedImage.TYPE_INT_ARGB_PRE) {
            throw new IllegalArgumentException("Unexpected Finder frame format");
        }
        var pixels = ((DataBufferInt) frame.getRaster().getDataBuffer()).getData();
        bits.write(0, pixels, 0, size.cx * HEIGHT);
        destination.x = left;
        boolean copied = User32.INSTANCE.UpdateLayeredWindow(window, null, destination,
                size, dc, origin, 0, blend, WinUser.ULW_ALPHA);
        if (!copied) throw new Win32Exception(Native.getLastError());
    }

    @Override
    public void close() {
        if (previous != null) gdi.SelectObject(dc, previous);
        gdi.DeleteDC(dc);
        if (bitmap != null) gdi.DeleteObject(bitmap);
    }
}
