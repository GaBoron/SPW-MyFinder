package io.github.gaboron.spwmyfinder;

import java.awt.Font;
import java.awt.FontFormatException;
import java.awt.font.TextAttribute;
import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

/** Size glyphs in physical pixels, leaving room for the word lift. */
final class FinderTypography {
    private static final int SIZE = 18;
    private static final Font PRIMARY = preferredFace();
    private static final Font FALLBACK = new Font(Font.DIALOG, Font.PLAIN, SIZE);

    static Font forText(String text, int height) {
        var face = PRIMARY.canDisplayUpTo(text) == -1 ? PRIMARY : FALLBACK;
        return face.deriveFont(Map.of(TextAttribute.SIZE, (float) Math.round(height * SIZE / 24f),
                TextAttribute.TRACKING, 0.022f, TextAttribute.KERNING, TextAttribute.KERNING_ON));
    }

    private static Font preferredFace() {
        // AWT on Windows may omit per-user fonts from its family list. Load just
        // the selected local face, without registering or redistributing it.
        for (String name : List.of("MiSans Demibold", "MiSans Medium", "PingFang SC", "Source Han Sans CN Medium")) {
            var installed = new Font(name, Font.PLAIN, SIZE);
            if (!installed.getFamily().equals(Font.DIALOG) && installed.canDisplay('歌')) return installed;
            String file = switch (name) {
                case "MiSans Demibold" -> "MiSans-Demibold.otf";
                case "MiSans Medium" -> "MiSans-Medium.otf";
                case "PingFang SC" -> "PingFangSC-Regular.otf";
                default -> "思源黑体 CN-Medium.otf";
            };
            String local = System.getenv("LOCALAPPDATA");
            if (local == null) continue;
            var path = Path.of(local, "Microsoft", "Windows", "Fonts", file);
            try {
                if (Files.isRegularFile(path)) {
                    return Font.createFont(Font.TRUETYPE_FONT, path.toFile()).deriveFont((float) SIZE);
                }
            } catch (IOException | FontFormatException | SecurityException ignored) {
                // A damaged or inaccessible optional font should not interrupt playback.
            }
        }
        return new Font("Microsoft YaHei UI", Font.PLAIN, SIZE);
    }
}
