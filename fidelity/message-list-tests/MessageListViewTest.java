package dev.k770.nativeui.messages;

import android.graphics.Canvas;
import android.provider.Telephony.Sms;
import dev.k770.nativeui.OriginalIcon;
import dev.k770.nativeui.OriginalLanguage;
import dev.k770.nativeui.OriginalSymbolTable;
import dev.k770.nativeui.SonyUi;
import java.awt.image.BufferedImage;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import javax.imageio.ImageIO;

public final class MessageListViewTest {
    private final Path assets;
    private final SonyUi ui;
    private final MessageListView view;

    private MessageListViewTest(Path assets) {
        this.assets = assets;
        ui = new SonyUi(assets);
        view = new MessageListView(ui);
    }

    private void resources() throws Exception {
        OriginalSymbolTable icons = new OriginalSymbolTable(Files.readAllBytes(assets.resolve("linked/icons.tbl")), "icons");
        String[] names = {"TEXT_MESSAGE", "READ_TEXT_MESSAGE", "SENT_TEXT_MESSAGE", "UNSENT_TEXT_MESSAGE",
                          "SEND_FAILED", "TEXT_TEMPLATE", "MULTIMEDIA_MESSAGE", "MULTIMEDIA_TEMPLATE",
                          "UNSENT_MULTIMEDIA_MESSAGE"};
        int[] ids = {60836, 60799, 60829, 60844, 60811, 60840, 60776, 60780, 60843};
        for (int i = 0; i < names.length; i++) {
            assert icons.primaryId("MSG_UI_" + names[i] + "_ICN") == ids[i] : names[i];
            ui.icon(ids[i]);
        }
        for (boolean saved : new boolean[]{true, false}) {
            assert view.icon(Sms.MESSAGE_TYPE_INBOX, false, saved) == 60836;
            assert view.icon(Sms.MESSAGE_TYPE_INBOX, true, saved) == 60799;
            assert view.icon(Sms.MESSAGE_TYPE_SENT, true, saved) == 60829;
            assert view.icon(Sms.MESSAGE_TYPE_DRAFT, true, saved) == 60844;
            assert view.icon(Sms.MESSAGE_TYPE_QUEUED, false, saved) == 60844;
            assert view.icon(Sms.MESSAGE_TYPE_OUTBOX, true, saved) == 60844;
            assert view.icon(Sms.MESSAGE_TYPE_FAILED, false, saved) == 60811;
            assert view.icon(-1, false, saved) == 0;
        }
        assert view.newTemplateIcon() == 0 && view.templateIcon() == 60840;
        OriginalSymbolTable text = new OriginalSymbolTable(Files.readAllBytes(assets.resolve("linked/text.tbl")), "text");
        OriginalLanguage en = OriginalLanguage.parse(Files.readAllBytes(assets.resolve("fs/tpa/preset/system/language/en.lng")));
        String[] symbols = {"NEW_TEMPLATE", "NO_RECIPIENT", "NO_SUBJECT", "NO_MESSAGES"};
        String[] labels = {"New template", "(no recipient)", "(no subject)", "No messages"};
        for (int i = 0; i < symbols.length; i++) {
            int id = (int) text.primaryId("MSG_UI_" + symbols[i] + "_TXT");
            assert labels[i].equals(en.slot(id).text) : symbols[i];
        }
        String[] keys = {"GUI_EDIT_SK", "GUI_ADD_SK", "MSG_UI_USE_TEMPLATE_SK", "GUI_MORE_SK",
                         "GUI_MARK_SK", "GUI_UNMARK_SK", "GUI_MARK_ALL_SK"};
        String[] values = {"Edit", "Add", "Use", "More", "Mark", "Unmark", "Mark all"};
        for (int i = 0; i < keys.length; i++) {
            assert en.slot((int) text.primaryId(keys[i])).text.equals(values[i]) : keys[i];
        }
        System.out.println("PASS message icon bindings, SMS state mapping and original labels");
    }

    private void lcd(Path frame, int id, int x, int y, int expected) throws Exception {
        BufferedImage lcd = ImageIO.read(frame.toFile());
        assert lcd.getWidth() == 240 && lcd.getHeight() == 320;
        OriginalIcon icon = OriginalIcon.decode(Files.readAllBytes(assets.resolve("bank/" + id + ".icn")));
        int[] pixels = icon.copyArgb();
        int count = 0;
        for (int i = 0; i < pixels.length; i++) {
            int argb = pixels[i];
            if (argb >>> 24 != 255) continue;
            // NativeArtwork oracle channels, followed by the LCD's RGB565 quantization.
            int r = (argb & 255) / 8 * 255 / 31;
            int g = (argb >> 8 & 255) / 4 * 255 / 63;
            int b = (argb >> 16 & 255) / 8 * 255 / 31;
            assert lcd.getRGB(x + i % icon.width, y + i / icon.width) == (0xff000000 | r << 16 | g << 8 | b)
                    : frame + " record " + id + " pixel " + i;
            count++;
        }
        assert count == expected : count;
    }

    private void frames(Path root) throws Exception {
        Path sms = root.resolve("research/offline-final-local-native/runs/final-local-02");
        Path mms = root.resolve("research/offline-messaging-route/runs/mms-local-route-01");
        Path pim = root.resolve("artifacts/native-offline-exhaustive/pim-followup-01");
        if (!Files.isDirectory(sms) || !Files.isDirectory(mms) || !Files.isDirectory(pim)) {
            System.out.println("SKIP LCD comparisons, local evidence directories unavailable");
            return;
        }
        lcd(sms.resolve("step-365.png"), 60844, 4, 68, 415);
        lcd(sms.resolve("step-303.png"), 60840, 4, 99, 415);
        lcd(sms.resolve("step-305.png"), 60840, 4, 99, 415);
        lcd(sms.resolve("step-343.png"), 60780, 4, 99, 317);
        lcd(mms.resolve("step-338.png"), 60843, 4, 68, 317);
        lcd(pim.resolve("step-719.png"), 58912, 202, 68, 256);
        lcd(pim.resolve("step-721.png"), 58916, 202, 68, 268);
        System.out.println("PASS exact RGB565 matches for seven LCD icon placements");
    }

    private List<String> draw(long time, String title, List<String> rows, List<String> detail, int[] icons,
                              int selected, String left, String right) throws Exception {
        ui.frame(time);
        Canvas c = new Canvas();
        view.draw(c, title, rows, detail, icons, selected, left, right);
        assert c.depth == 0 && c.events.get(0).equals("title " + title);
        assert c.events.get(c.events.size() - 1).equals("keys " + left + "/" + right);
        return c.events;
    }

    private void render() throws Exception {
        List<String> rows = Arrays.asList("Test", "Multimedia messages");
        List<String> details = Arrays.asList("(no recipient)", "");
        int[] icons = {60844, 60776};
        List<String> c = draw(-1, "Drafts", rows, details, icons, -1, "Edit", "More");
        assert c.contains("Highlight_small_image/194x58 18 64 255") && c.contains("icon60844 4 68 255");
        assert c.contains("Test 46 88 25 1") && c.contains("(no recipient) 31 113 22 1");
        assert c.contains("Multimedia mess 31 149 25 0") : c;
        for (int marker : new int[]{58912, 58916}) {
            c = draw(-1, "Drafts", rows.subList(0, 1), details.subList(0, 1), new int[]{marker}, 0, "Mark", "More");
            assert c.contains("icon60844 4 68 255") && c.contains("icon" + marker + " 202 68 255");
            assert c.contains("clip 46 64 200 95") && c.contains("rect 57 150 175 151");
        }
        c = draw(-1, "Inbox", Collections.emptyList(), Collections.emptyList(), new int[0], 0, "", "");
        assert c.size() == 2;
        String wide = "222222222222222222222222222222";
        c = draw(-1, "Drafts", Collections.singletonList(wide), Collections.singletonList("(no recipient)"),
                 new int[]{60844}, 0, "Edit", "More");
        assert c.contains(wide.substring(0, 13) + " 46 88 25 1") : c;
        rows = Arrays.asList("New template", wide, "Good morning", "Good night");
        details = Collections.nCopies(4, "");
        icons = new int[]{0, 60840, 60780, 60780};
        c = draw(-1, "Templates", rows, details, icons, 0, "Add", "");
        assert c.contains("Highlight_small_image/200x33 15 64 255") && c.contains("New template 4 88 25 1");
        assert c.contains("icon60840 4 99 255") && c.contains("rect 57 204 175 205");
        assert c.contains(wide.substring(0, 15) + " 31 119 25 0");
        c = draw(0, "Templates", rows, details, icons, 1, "Use", "More");
        assert c.contains("layer 25") && !c.contains("icon60840 4 99 255") : c;
        draw(200, "Templates", rows, details, icons, 1, "Use", "More");
        c = draw(1500, "Templates", rows, details, icons, 1, "Use", "More");
        assert c.contains(wide + " 16 119 25 1") : c;
        c = draw(1550, "Templates", rows, details, icons, 2, "Use", "More");
        assert c.contains("Highlight_small_image/200x33 15 95 255");
        c = draw(1645, "Templates", rows, details, icons, 2, "Use", "More");
        assert c.contains("Highlight_small_image/200x33 15 111 255") : c;
        c = draw(1800, "Templates", rows, details, icons, 2, "Use", "More");
        assert c.contains("Highlight_small_image/200x33 15 126 255");
        c = draw(-1, "Templates", Collections.nCopies(20, "Title"), Collections.nCopies(20, ""),
                 new int[20], 19, "Use", "More");
        assert c.contains("Title 4 274 25 1") && c.contains("Highlight_small_image/200x33 15 250 255");
        c = draw(1900, "Inbox", Collections.nCopies(500, "Name"), Collections.nCopies(500, wide),
                 new int[500], 501, "Open", "More");
        assert c.contains("layer 25") : c;
        draw(2100, "Inbox", Collections.nCopies(500, "Name"), Collections.nCopies(500, wide),
             new int[500], 499, "Open", "More");
        c = draw(3400, "Inbox", Collections.nCopies(500, "Name"), Collections.nCopies(500, wide),
                 new int[500], 499, "Open", "More");
        assert c.contains(wide + " 16 235 22 1") : c;
        c = draw(-1, "Inbox", Collections.nCopies(500, "Name"), Collections.nCopies(500, wide),
                 new int[500], 501, "Open", "More");
        assert c.contains("rect 232 280 239 290") && c.contains("Name 46 210 25 1") : c;
        System.out.println("PASS chrome, mixed rows, marks, empty and 500-row lists, entrance, pan and focus travel");
    }

    public static void main(String[] args) throws Exception {
        MessageListViewTest test = new MessageListViewTest(Paths.get(args[0]));
        test.resources();
        test.frames(Paths.get(args[1]));
        test.render();
    }
}
