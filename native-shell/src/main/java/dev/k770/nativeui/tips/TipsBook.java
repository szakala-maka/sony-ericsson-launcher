package dev.k770.nativeui.tips;

import dev.k770.nativeui.OriginalLanguage;
import dev.k770.nativeui.SonyApp;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;

/** English LNG paragraphs in the order and line breaks of frames 078 through 086. */
final class TipsBook {
    static final class Paragraph {
        final int slot, icon;
        // Word counts for all but the last line. The final line consumes the rest.
        final int[] breaks;

        Paragraph(int slot, int icon, int... breaks) {
            this.slot = slot;
            this.icon = icon;
            this.breaks = breaks;
        }

        void append(OriginalLanguage language, List<String> lines) throws IOException {
            String text = language.slot(slot).text;
            int start = 0;
            for (int words : breaks) {
                int end = start - 1;
                for (int i = 0; i < words; i++) {
                    end = text.indexOf(' ', end + 1);
                    if (end < 0) throw new IOException("Unexpected English tip layout in slot " + slot);
                }
                lines.add(text.substring(start, end));
                start = end + 1;
            }
            lines.add(text.substring(start));
        }
    }

    static final class Page {
        final int title, thumbHeight;
        final Paragraph[] paragraphs;

        Page(int title, int thumbHeight, Paragraph... paragraphs) {
            this.title = title;
            this.thumbHeight = thumbHeight;
            this.paragraphs = paragraphs;
        }

        List<String> lines(OriginalLanguage language) throws IOException {
            List<String> result = new ArrayList<>();
            for (Paragraph paragraph : paragraphs) paragraph.append(language, result);
            return result;
        }

        int maxScroll() {
            int count = 0;
            for (Paragraph paragraph : paragraphs) count += paragraph.breaks.length + 1;
            return Math.max(0, count - 9);
        }
    }

    private static Paragraph text(int slot, int... breaks) {
        return new Paragraph(slot, 0, breaks);
    }

    private static final Page[] PAGES = {
        new Page(7328, 0, text(7327, 3, 4, 4, 6)),
        new Page(7346, 0, text(7330, 4), text(7331, 4), text(7349, 4, 5)),
        new Page(7336, 0, text(7333, 4, 3, 4, 5), text(7348, 5, 5, 5)),
        new Page(7334, 0, text(7335, 5, 6, 4)),
        new Page(7345, 0, text(7343, 6, 6), text(7344, 5)),
        new Page(7351, 0, text(7352, 4, 5)),
        new Page(7347, 0, text(7329, 4, 3, 5), text(7332, 5, 4), text(7350, 6)),
        new Page(7342, 208, text(7337, 4, 2, 3), text(7321, 6), text(7322), text(7323, 5, 4)),
        // Below the clipped "navigation keys" line, continuation and zoom are inferred
        // from the camera LNG group, adjacent key icons and measured thumb length.
        new Page(7326, 160, new Paragraph(7325, 62228, 3, 4),
                new Paragraph(7341, 62229, 3, 4, 2, 2),
                new Paragraph(7324, 62227, 3, 2), new Paragraph(7353, 62230, 5))
    };

    private int index, scroll;

    int index() { return index; }
    int scroll() { return scroll; }
    Page page() { return PAGES[index]; }
    boolean last() { return index == PAGES.length - 1; }
    int progressIcon() { return 62185 + index; }

    void restore(int page, int offset) {
        index = page >= 0 && page < PAGES.length ? page : 0;
        scroll = Math.max(0, Math.min(offset, page().maxScroll()));
    }

    /** True when the shell should close this reader. */
    boolean key(int key, int repeat) {
        if (key == SonyApp.UP || key == SonyApp.DOWN) {
            restore(index, scroll + (key == SonyApp.UP ? -1 : 1));
        } else if (repeat == 0) {
            if (key == SonyApp.BACK || key == SonyApp.END) return true;
            if (key == SonyApp.RSK) return !last();
            if (key == SonyApp.LSK || key == SonyApp.SELECT) {
                if (last()) return true;
                restore(index + 1, 0);
            }
        }
        return false;
    }
}
