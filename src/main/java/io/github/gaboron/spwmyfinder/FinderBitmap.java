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
    private final GDI32 gdi = GDI32.INSTANCE;
    private final WinDef.HDC dc;
    private final WinUser.BLENDFUNCTION blend = new WinUser.BLENDFUNCTION();
    private final WinUser.SIZE size;
    private final WinDef.POINT origin = new WinDef.POINT(0, 0);
    private final WinDef.POINT destination = new WinDef.POINT();
    private final Pointer bits;
    private final int[] outlined;
    private WinDef.HBITMAP bitmap;
    private WinNT.HANDLE previous;

    FinderBitmap(int width, int height, boolean color) {
        size = new WinUser.SIZE(width, height);
        outlined = color ? new int[width * height] : null;
        blend.SourceConstantAlpha = (byte) 255;
        blend.AlphaFormat = WinUser.AC_SRC_ALPHA;
        var info = new WinGDI.BITMAPINFO();
        info.bmiHeader.biSize = info.bmiHeader.size();
        info.bmiHeader.biWidth = width;
        info.bmiHeader.biHeight = -height;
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
        if (frame.getWidth() != size.cx || frame.getHeight() != size.cy
                || frame.getType() != BufferedImage.TYPE_INT_ARGB_PRE) {
            throw new IllegalArgumentException("Unexpected Finder frame format");
        }
        var pixels = ((DataBufferInt) frame.getRaster().getDataBuffer()).getData();
        if (outlined != null) {
            outline(pixels, outlined, size.cx);
            pixels = outlined;
        }
        bits.write(0, pixels, 0, size.cx * size.cy);
        destination.x = left;
        boolean copied = User32.INSTANCE.UpdateLayeredWindow(window, null, destination,
                size, dc, origin, 0, blend, WinUser.ULW_ALPHA);
        if (!copied) throw new Win32Exception(Native.getLastError());
    }

    /** Add a thin dark edge and a slightly stronger lower shadow behind the white
     * mask. With premultiplied pixels only alpha changes. Keep the animation's
     * snapshot clean so interrupted transitions cannot accumulate outlines. */
    static void outline(int[] mask, int[] result, int width) {
        for (int row = 0; row < mask.length; row += width) {
            int end = row + width - 1;
            result[row] = mask[row];
            result[end] = mask[end];
            for (int i = row + 1; i < end; i++) {
                int above = row == 0 ? 0 : mask[i - width] >>> 24;
                int below = i + width < mask.length ? mask[i + width] >>> 24 : 0;
                int side = Math.max(mask[i - 1] >>> 24, mask[i + 1] >>> 24);
                int neighbor = Math.max(side, Math.max(above, below));
                float rim = neighbor * (0.31f / 255);
                float shadow = row == 0 ? 0 : (2 * above + (mask[i - width - 1] >>> 24)
                        + (mask[i - width + 1] >>> 24)) * (0.36f / (4 * 255));
                int ink = mask[i] >>> 24;
                int dark = Math.round((255 - ink) * (rim + (1 - rim) * shadow));
                result[i] = mask[i] + (dark << 24);
            }
        }
    }

    @Override
    public void close() {
        if (previous != null) gdi.SelectObject(dc, previous);
        gdi.DeleteDC(dc);
        if (bitmap != null) gdi.DeleteObject(bitmap);
    }
}
