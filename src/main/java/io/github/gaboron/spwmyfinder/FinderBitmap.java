package io.github.gaboron.spwmyfinder;

import com.sun.jna.Native;
import com.sun.jna.platform.win32.GDI32;
import com.sun.jna.platform.win32.User32;
import com.sun.jna.platform.win32.Win32Exception;
import com.sun.jna.platform.win32.WinDef;
import com.sun.jna.platform.win32.WinGDI;
import com.sun.jna.platform.win32.WinUser;
import com.sun.jna.ptr.PointerByReference;
import java.awt.Font;
import java.awt.image.BufferedImage;
import java.awt.image.DataBufferInt;

/** UpdateLayeredWindow copies the pixels, so no bitmap or DC needs to survive a line change. */
final class FinderBitmap {
    static final int HEIGHT = 48;
    private static final Font UI_FONT = new Font("Microsoft YaHei UI", Font.PLAIN, 31);
    private static final Font FALLBACK = new Font(Font.DIALOG, Font.PLAIN, 31);

    static BufferedImage render(int width, String line) {
        var image = new BufferedImage(width, HEIGHT, BufferedImage.TYPE_INT_ARGB_PRE);
        var graphics = image.createGraphics();
        try {
            Font font = UI_FONT.canDisplayUpTo(line) < 0 ? UI_FONT : FALLBACK;
            LyricLabel.paintLine(graphics, line, width, HEIGHT, font);
        } finally {
            graphics.dispose();
        }
        return image;
    }

    static void publish(WinDef.HWND window, int left, int width, String line) {
        var image = render(width, line);
        var pixels = ((DataBufferInt) image.getRaster().getDataBuffer()).getData();

        // Little-endian premultiplied ARGB ints match BGRA bytes in a top-down 32-bit DIB.
        var info = new WinGDI.BITMAPINFO();
        info.bmiHeader.biSize = info.bmiHeader.size();
        info.bmiHeader.biWidth = width;
        info.bmiHeader.biHeight = -HEIGHT;
        info.bmiHeader.biPlanes = 1;
        info.bmiHeader.biBitCount = 32;
        info.bmiHeader.biCompression = WinGDI.BI_RGB;
        var bits = new PointerByReference();
        var gdi = GDI32.INSTANCE;
        var dc = gdi.CreateCompatibleDC(null);
        if (dc == null) throw new Win32Exception(Native.getLastError());
        WinDef.HBITMAP bitmap = null;
        try {
            bitmap = gdi.CreateDIBSection(dc, info, WinGDI.DIB_RGB_COLORS, bits, null, 0);
            if (bitmap == null) throw new Win32Exception(Native.getLastError());
            bits.getValue().write(0, pixels, 0, pixels.length);
            var previous = gdi.SelectObject(dc, bitmap);
            if (previous == null) throw new Win32Exception(Native.getLastError());
            try {
                update(window, left, width, dc);
            } finally {
                gdi.SelectObject(dc, previous);
            }
        } finally {
            gdi.DeleteDC(dc);
            if (bitmap != null) gdi.DeleteObject(bitmap);
        }
    }

    private static void update(WinDef.HWND window, int left, int width, WinDef.HDC dc) {
        var blend = new WinUser.BLENDFUNCTION();
        blend.SourceConstantAlpha = (byte) 255;
        blend.AlphaFormat = WinUser.AC_SRC_ALPHA;
        boolean copied = User32.INSTANCE.UpdateLayeredWindow(window, null, new WinDef.POINT(left, 0),
                new WinUser.SIZE(width, HEIGHT), dc, new WinDef.POINT(0, 0), 0, blend, WinUser.ULW_ALPHA);
        if (!copied) throw new Win32Exception(Native.getLastError());
    }
}
