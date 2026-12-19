package io.github.gaboron.spwmyfinder;

import com.sun.jna.platform.win32.User32;
import com.sun.jna.platform.win32.WinDef;
import com.sun.jna.platform.win32.WinUser;
import com.xuncorp.spw.workshop.api.Channel;
import com.xuncorp.spw.workshop.api.PlaybackExtensionPoint;
import com.xuncorp.spw.workshop.api.PluginContext;
import com.xuncorp.spw.workshop.api.SpwPlugin;
import java.awt.EventQueue;
import java.net.URI;
import java.net.URL;
import java.net.URLClassLoader;
import java.nio.charset.StandardCharsets;
import java.nio.file.Path;
import java.util.List;
import java.util.function.BooleanSupplier;
import java.util.jar.Manifest;
import java.util.zip.ZipFile;

/** Opt-in smoke check. The user can observe both lines in MyFinder while this runs. */
public final class FinderCheck {
    private static final User32 USER = User32.INSTANCE;
    private static final String SOURCE_CLASS = "uie_eslyric_desktop_wnd_class";

    public static void main(String[] args) throws Exception {
        if (USER.FindWindow("MyFinderApp", null) == null) throw new IllegalStateException("Start MyFinder first");
        if (USER.FindWindow(SOURCE_CLASS, null) != null) {
            throw new IllegalStateException("Close other compatible lyric sources before this check");
        }
        Path path = Path.of(args[0]);
        URL classes = URI.create("jar:" + path.toUri().toASCIIString() + "!/classes/").toURL();
        try (var zip = new ZipFile(path.toFile());
             var loader = new URLClassLoader(new URL[] { classes }, FinderCheck.class.getClassLoader())) {
            var manifest = new Manifest(zip.getInputStream(zip.getEntry("classes/META-INF/MANIFEST.MF")));
            var attrs = manifest.getMainAttributes();
            var context = new PluginContext(attrs.getValue("Plugin-Id"), attrs.getValue("Plugin-Version"),
                    path.toString(), "test", Channel.Steam);
            String index = new String(zip.getInputStream(zip.getEntry("classes/META-INF/extensions.idx"))
                    .readAllBytes(), StandardCharsets.UTF_8).strip();
            var pluginType = loader.loadClass(attrs.getValue("Plugin-Class")).asSubclass(SpwPlugin.class);
            var extensionType = loader.loadClass(index).asSubclass(PlaybackExtensionPoint.class);
            if (pluginType.getClassLoader() != loader || extensionType.getClassLoader() != loader) {
                throw new AssertionError("Project classes leaked into host classpath");
            }
            exercise(pluginType.getConstructor(PluginContext.class).newInstance(context),
                    extensionType.getConstructor().newInstance());
        }
    }

    private static void exercise(SpwPlugin plugin, PlaybackExtensionPoint extension) throws Exception {
        try {
            plugin.start();
            extension.onLyricsLineUpdated(line("海面吹来一阵晚风"));
            await(FinderCheck::visible, "Source was not shown");
            var source = find();
            var bounds = new WinDef.RECT();
            if (!USER.GetWindowRect(source, bounds) || bounds.right > USER.GetSystemMetrics(WinUser.SM_XVIRTUALSCREEN)) {
                throw new AssertionError("Source overlaps the desktop");
            }
            var bar = new WinDef.RECT();
            if (!USER.GetWindowRect(USER.FindWindow("MyFinderApp", null), bar)
                    || bar.bottom - bar.top != bounds.bottom - bounds.top) {
                throw new AssertionError("Lyric source height does not match MyFinder");
            }
            System.out.println("Native lyric source " + (bounds.right - bounds.left) + " x " + (bounds.bottom - bounds.top));
            System.out.println("Watch the line rise, highlight, pause, seek and resume");
            Thread.sleep(1500);
            extension.onPositionUpdated(1500);
            extension.onIsPlayingChanged(true);
            extension.onLyricsLineUpdated(timedLine());
            Thread.sleep(1720);
            extension.onIsPlayingChanged(false);
            Thread.sleep(600);
            extension.onSeekTo(3000);
            extension.onIsPlayingChanged(true);
            Thread.sleep(2150);
            extension.onLyricsLineUpdated(line("When the tide comes in"));
            Thread.sleep(1350);
            extension.onLyricsLineUpdated(null);
            Thread.sleep(300);
            extension.onLyricsLineUpdated(line("第二句"));
            Thread.sleep(2300);
            if (!source.equals(find())) throw new AssertionError("Window changed on line update");
            extension.onStateChanged(PlaybackExtensionPoint.State.Ended);
            System.out.println("Expect the lyrics to disappear");
            await(() -> find() == null, "Source still holds the bar after the lyric gap");
            Thread.sleep(650);
            extension.onLyricsLineUpdated(line("再次播放 · 漫长的雨季过后，终于看见远处的山与晴朗的天空"));
            await(FinderCheck::visible, "Window did not resume");
            Thread.sleep(2500);
            stop(plugin);
            plugin.start();
            extension.onLyricsLineUpdated(line("重新启用"));
            await(FinderCheck::visible, "Window did not restart");
            Thread.sleep(1200);
        } finally {
            stop(plugin);
        }
        System.out.println("Source lifecycle passed. Verify the text in MyFinder separately.");
    }

    private static void stop(SpwPlugin plugin) throws Exception {
        plugin.stop();
        EventQueue.invokeAndWait(() -> {});
        await(() -> find() == null, "Window not destroyed after stop");
    }

    private static PlaybackExtensionPoint.LyricsLine line(String text) {
        return new PlaybackExtensionPoint.LyricsLine(0, 5000, List.of(), text, "");
    }

    private static PlaybackExtensionPoint.LyricsLine timedLine() {
        String text = "我听见星光，落在你身旁";
        var cells = new java.util.ArrayList<PlaybackExtensionPoint.LyricsLine.Cell>();
        for (int i = 0; i < text.length(); i++) {
            int start = 1500 + 320 * i;
            cells.add(new PlaybackExtensionPoint.LyricsLine.Cell(start, start + 320, text.substring(i, i + 1)));
        }
        return new PlaybackExtensionPoint.LyricsLine(1500, 1500 + 320 * text.length(), cells, text, "");
    }

    private static WinDef.HWND find() {
        return USER.FindWindow(SOURCE_CLASS, "SPW MyFinder 桌面歌词");
    }

    private static boolean visible() {
        var handle = find();
        return handle != null && USER.IsWindowVisible(handle);
    }

    private static void await(BooleanSupplier condition, String failure) throws InterruptedException {
        long deadline = System.nanoTime() + 4_000_000_000L;
        while (!condition.getAsBoolean()) {
            if (System.nanoTime() > deadline) throw new AssertionError(failure);
            Thread.sleep(30);
        }
    }
}
