package io.github.gaboron.spwmyfinder;

import com.xuncorp.spw.workshop.api.PluginContext;
import com.xuncorp.spw.workshop.api.SpwPlugin;
import java.awt.EventQueue;
import java.awt.GraphicsEnvironment;
import java.util.function.Consumer;

public final class MyFinderPlugin extends SpwPlugin {
    // PF4J creates the playback extension separately. Each start gets a new window lifetime.
    private static volatile LyricsWindow active;
    private LyricsWindow window;

    public MyFinderPlugin(PluginContext context) {
        super(context);
    }

    @Override
    public synchronized void start() {
        if (window != null || GraphicsEnvironment.isHeadless()
                || !System.getProperty("os.name", "").startsWith("Windows")) {
            return;
        }
        window = new LyricsWindow();
        active = window;
    }

    static void dispatch(Consumer<LyricsWindow> event) {
        var target = active;
        if (target == null) return;
        EventQueue.invokeLater(() -> {
            // Ignore callbacks queued before a disable or reload.
            if (active == target) event.accept(target);
        });
    }

    @Override
    public synchronized void stop() {
        if (window == null) return;
        if (active == window) active = null;
        EventQueue.invokeLater(window::dispose);
        window = null;
    }

    @Override public void update() { stop(); }
    @Override public void delete() { stop(); }
}
