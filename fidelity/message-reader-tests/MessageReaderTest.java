package dev.k770.nativeui.messages;

import android.graphics.Canvas;
import android.graphics.Paint;
import dev.k770.nativeui.SonyUi;
import java.awt.Font;
import java.io.File;
import java.util.Arrays;

public final class MessageReaderTest {
    private static MessageReader reader;
    private static Canvas lcd;

    private static void check(boolean ok) {
        if (!ok) throw new AssertionError(lcd.events+" "+lcd.baselines+" "+lcd.lines);
    }

    private static void draw(boolean draft, String text, int requested, int expected) throws Exception {
        lcd = new Canvas();
        String value = draft ? "(no recipient)\r\n04-Dec-2026 01:38\n"+text : text;
        int result = reader.draw(lcd, draft ? "" : "Template", value, requested,
                draft ? "Edit" : "OK", draft ? "More" : "");
        check(result == expected && lcd.depth == 0);
        check(lcd.events.contains("fill ffffffff"));
        check(lcd.events.get(lcd.events.size()-1).equals(draft ? "Edit/More" : "OK/"));
        if (draft) {
            check(lcd.events.contains("Title_image 0 28"));
            check(lcd.events.contains("(no recipient) 3 52 22"));
            check(lcd.events.contains("04-Dec-2026 01:38 3 77 19"));
        } else check(lcd.events.contains("title Template"));
    }

    private static void slider(int top, int y, int bottom) {
        check(lcd.events.contains("clip 0 "+top+" 231 290"));
        check(lcd.events.contains("80929ad1 231 "+top+" 240 290"));
        check(lcd.events.contains("ff969696 232 "+y+" 239 "+bottom));
        check(lcd.events.contains("ffeeeeee 232 "+y+" 238 "+(bottom-1)));
        check(lcd.events.contains("ffd6d6d6 233 "+(y+1)+" 238 "+(bottom-1)));
    }

    private static String digits(int count) {
        char[] chars = new char[count];
        Arrays.fill(chars, '2');
        return new String(chars);
    }

    public static void main(String[] args) throws Exception {
        SonyUi ui = new SonyUi();
        ui.artwork.regular = Font.createFont(Font.TRUETYPE_FONT, new File(args[0]));
        reader = new MessageReader(ui);
        String group = digits(64), prefix = group+"3"+group;
        String shortDraft = prefix+"32222cc"+digits(9);
        for (String body : new String[]{shortDraft, shortDraft+digits(16)}) {
            draw(true, body, 50, 0);
            check(lcd.events.contains("clip 0 96 240 290") && lcd.lines.get(0).length() == 21);
            check(String.join("", lcd.lines).equals(body) && lcd.lines.size() == (body.length()+20)/21);
        }

        String message = prefix+"4"+group+"k";
        draw(true, message, Integer.MIN_VALUE, 0);
        slider(96, 97, 250);
        check(lcd.baselines.get(0) == 115 && lcd.baselines.get(7) == 283);
        check(String.join("", lcd.lines).equals(message.substring(0,160)));
        int calls = Paint.calls;
        draw(true, message, 1, 1);
        slider(96, 122, 275);
        check(lcd.baselines.get(0) == 107 && lcd.baselines.get(8) == 299);
        draw(true, message, Integer.MAX_VALUE, 2);
        slider(96, 136, 289);
        check(String.join("", lcd.lines).equals(message.substring(40)) && calls == Paint.calls);
        draw(false, message, 0, 0);
        slider(64, 65, 273);
        check(lcd.baselines.get(0) == 83 && lcd.baselines.get(9) == 299);
        draw(false, message, 2, 1);
        slider(64, 81, 289);
        check(lcd.baselines.get(0) == 67 && lcd.baselines.get(9) == 283);
        check(String.join("", lcd.lines).equals(message));

        draw(false, "abc\r\n\rdef\u2028\u2029x\u0085", 80, 0);
        check(lcd.lines.equals(Arrays.asList("abc", "", "def", "", "x", "")));
        draw(false, digits(18)+" word end", 0, 0);
        check(lcd.lines.equals(Arrays.asList(digits(18), "word end")));
        String emoji = "\ud83d\ude00";
        draw(false, digits(21)+emoji+"abc", 0, 0);
        check(lcd.lines.equals(Arrays.asList(digits(21), emoji+"abc")));
        draw(false, "\ufffd\u0301"+emoji, 0, 0);
        check(lcd.lines.equals(Arrays.asList("\ufffd\u0301", emoji)));
        draw(false, null, 0, 0);
        check(lcd.lines.equals(Arrays.asList("")));
        draw(true, digits(168), 2, 0);
        draw(true, digits(169), 2, 1);
        draw(true, digits(40000)+"x", Integer.MAX_VALUE, 1993);
        check(lcd.lines.get(7).equals("x") && Paint.longest <= 128);
        reader.links(digits(195));
        draw(true, digits(195), 0, 0);
        check(lcd.events.contains("ff000000 1 120 221 121"));
        check(reader.step(1) && reader.number() == null);
        draw(true, digits(195), 0, 0);
        check(reader.focused() && reader.number() == null);
        check(lcd.events.contains("ff000000 1 97 221 121"));
        String links = "Call 555-0123 or 555-0199.";
        reader.links(links);
        draw(true, links, 0, 0);
        check(reader.step(1) && reader.number() == null);
        draw(true, links, 0, 0);
        check("5550123".equals(reader.number()));
        check(reader.step(1) && reader.number() == null);
        draw(true, links, 0, 0);
        check("5550199".equals(reader.number()));
        reader.links(null);
        check(!reader.focused());
        System.out.println("PASS reader geometry, width reflow, wrap, Unicode, cache and clamped scrolling");
    }
}
