package dev.k770.nativeui.phone;

import android.graphics.Canvas;
import android.provider.ContactsContract.CommonDataKinds.Phone;
import dev.k770.nativeui.SonyUi;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.Arrays;

public final class VCardFieldsTest {
    private static ContactCard fixture() {
        ContactCard card = new ContactCard(new ContactCardStore.Source());
        card.name = "Zoë";
        card.numbers.add(new ContactCard.Tel("123", Phone.TYPE_MOBILE, 11));
        card.numbers.add(new ContactCard.Tel("123", Phone.TYPE_FAX_WORK, 12));
        card.email = "a@example.org";
        card.web = "https://example.org";
        card.title = "Artist";
        card.company = "Studio";
        card.work = new String[]{"Office", "London", "State W", "12345", "UK"};
        card.home = new String[]{"Apt 5", "Paris", "", "75001", "France"};
        card.birthday = "--02-29";
        card.note = "  note  ";
        return card;
    }

    private static boolean bit(int mask, int i) { return (mask & 1 << i) != 0; }

    private static void selections(SonyUi ui) {
        ContactCard source = fixture();
        VCardFields export = new VCardFields(source, 12, false);
        assert export.size() == 11 && export.count() == 2 && export.marked(0) && export.marked(2);
        assert export.summary(ui).equals("[Name:] Zoë\n[Work] [Fax:] 123");
        assert export.selected().numbers.get(0).type == Phone.TYPE_FAX_WORK;
        VCardFields fields = new VCardFields(source, 11, true);
        assert fields.count() == 11;
        String[] parts = {"[Name:] Zoë", "[Mobile:] 123", "[Work] [Fax:] 123",
                "[Email:] a@example.org", "[Web address:] https://example.org", "[Title:] Artist",
                "[Company:] Studio", "[Work address]\n[Street:] Office\n[City:] London\n[State:] State W\n"
                + "[Zip code:] 12345\n[Country:] UK",
                "[Home address]\n[Street:] Apt 5\n[City:] Paris\n[Zip code:] 75001\n[Country:] France",
                "[Birthday:] --02-29", "[Info:]   note  "};
        assert fields.summary(ui).equals(String.join("\n", parts));
        ContactCard snapshot = source.copy();
        source.name = "edited";
        source.home[0] = "edited";
        source.numbers.get(0).value = "999";
        source.numbers.get(1).type = Phone.TYPE_HOME;
        source.numbers.clear();
        for (int mask = 0; mask < 1 << parts.length; mask++) {
            StringBuilder review = new StringBuilder();
            for (int i = 0; i < parts.length; i++) {
                if (fields.marked(i) != bit(mask, i)) fields.toggle(i);
                if (bit(mask, i)) {
                    if (review.length() > 0) review.append('\n');
                    review.append(parts[i]);
                }
            }
            ContactCard expected = new ContactCard();
            if (bit(mask, 0)) expected.name = snapshot.name;
            if (bit(mask, 1)) expected.numbers.add(new ContactCard.Tel("123", Phone.TYPE_MOBILE));
            if (bit(mask, 2)) expected.numbers.add(new ContactCard.Tel("123", Phone.TYPE_FAX_WORK));
            if (bit(mask, 3)) expected.email = snapshot.email;
            if (bit(mask, 4)) expected.web = snapshot.web;
            if (bit(mask, 5)) expected.title = snapshot.title;
            if (bit(mask, 6)) expected.company = snapshot.company;
            if (bit(mask, 7)) expected.work = snapshot.work;
            if (bit(mask, 8)) expected.home = snapshot.home;
            if (bit(mask, 9)) expected.birthday = snapshot.birthday;
            if (bit(mask, 10)) expected.note = snapshot.note;
            ContactCard result = fields.selected();
            assert fields.count() == Integer.bitCount(mask);
            assert result.source() == null && result.sameFields(expected) : mask;
            assert fields.summary(ui).equals(review.toString()) : mask;
            result.name = "mutated";
            result.work[0] = result.home[0] = "mutated";
            if (!result.numbers.isEmpty()) result.numbers.get(0).value = "mutated";
            assert fields.selected().sameFields(expected);
        }
    }

    private static void edgeCases(SonyUi ui) {
        ContactCard card = new ContactCard();
        card.name = null;
        card.numbers.add(null);
        card.numbers.add(new ContactCard.Tel("  ", Phone.TYPE_MOBILE, 50));
        card.numbers.add(new ContactCard.Tel(null, Phone.TYPE_HOME, 51));
        card.work = null;
        card.home = new String[]{"malformed"};
        VCardFields empty = new VCardFields(card, 50, true);
        empty.toggle(0);
        empty.toggle(-1);
        assert !empty.marked(-1) && !empty.marked(0) && empty.size() == 0;
        assert empty.selected().empty() && empty.summary(ui).isEmpty();
        card.email = "x@example.org";
        card.home = new String[]{null, null, null, "007", " "};
        VCardFields noPhone = new VCardFields(card, 0, false);
        assert noPhone.size() == 2 && noPhone.count() == 0;
        noPhone.toggle(1);
        assert noPhone.summary(ui).equals("[Home address]\n[Zip code:] 007");
        assert Arrays.equals(noPhone.selected().home, new String[]{"", "", "", "007", ""});
        card.numbers.add(new ContactCard.Tel("111", Phone.TYPE_WORK_MOBILE, 1));
        card.numbers.add(new ContactCard.Tel("222", Phone.TYPE_FAX_HOME, 2));
        card.numbers.add(new ContactCard.Tel("333", Phone.TYPE_HOME, 2));
        for (long preferred : new long[]{0, -1, 50, 51, 99}) {
            VCardFields fallback = new VCardFields(card, preferred, false);
            assert fallback.count() == 1 && fallback.marked(0);
            assert fallback.summary(ui).equals("[Work] [Mobile:] 111");
        }
        VCardFields duplicate = new VCardFields(card, 2, false);
        assert duplicate.count() == 1 && duplicate.summary(ui).equals("[Home] [Fax:] 222");

        card = new ContactCard();
        int[] types = {Phone.TYPE_HOME, Phone.TYPE_WORK, Phone.TYPE_COMPANY_MAIN,
                Phone.TYPE_OTHER_FAX, Phone.TYPE_CUSTOM};
        for (int i = 0; i < types.length; i++)
            card.numbers.add(new ContactCard.Tel("555" + i, types[i]));
        VCardFields phones = new VCardFields(card, 0, true);
        assert phones.selected().sameFields(card);
        assert phones.summary(ui).equals("[Home:] 5550\n[Work:] 5551\n[Work:] 5552\n[Fax:] 5553\n[Other:] 5554");

        card = new ContactCard();
        card.note = "A\nName:\r\t\\\0\u0085\u2028\u2029\u202e\u2066\ud800🙂"
                + new String(new char[3900]).replace('\0', 'z') + "END";
        VCardFields note = new VCardFields(card, 0, true);
        assert note.selected().note.equals(card.note);
        assert note.summary(ui).equals("[Info:] A\\nName:\\r\\t\\\\\\u0000\\u0085\\u2028\\u2029"
                + "\\u202e\\u2066\\ud800🙂" + card.note.substring(card.note.indexOf('z')));
    }

    private static void drawing(Path assets) throws Exception {
        ContactCard card = new ContactCard();
        for (int i = 0; i < 100; i++)
            card.numbers.add(new ContactCard.Tel("+123456789012345" + i, Phone.TYPE_OTHER, i + 1));
        VCardFields fields = new VCardFields(card, 100, false);
        assert fields.count() == 1 && fields.marked(99);
        for (int row : new int[]{-1, 0, 6, 7, 37, 99, 100}) {
            int focus = Math.max(0, Math.min(row, 99)), first = Math.max(0, focus - 6);
            Canvas canvas = new Canvas();
            SonyUi ui = new SonyUi(assets);
            fields.draw(ui, canvas, row);
            assert ui.title.equals("[Business card]") && ui.right.equals("[Continue]");
            assert ui.left.equals(focus == 99 ? "[Unmark]" : "[Mark]");
            assert ui.focus == focus && ui.overflow > 0 && ui.rows.size() == 7;
            assert canvas.icons.size() == 8 && canvas.icons.contains("-1@15," + (64 + 31 * (focus - first)));
            for (int i = 0; i < 7; i++) {
                int index = first + i;
                assert ui.rows.get(i).equals("[Other:] +123456789012345" + index);
                assert canvas.icons.contains((index == 99 ? 58916 : 58912) + "@4," + (68 + 31 * i));
            }
            assert canvas.bars.get(0).equals("231,64,240,290");
            if (first == 0) assert canvas.bars.get(1).startsWith("232,65,");
            if (focus == 99) assert canvas.bars.get(1).endsWith(",289");
        }
        fields.toggle(99);
        assert fields.count() == 0;
        SonyUi ui = new SonyUi(assets);
        Canvas canvas = new Canvas();
        ContactCard shortCard = new ContactCard();
        shortCard.note = "abc\nX";
        new VCardFields(shortCard, 0, false).draw(ui, canvas, 0);
        assert ui.rows.get(0).equals("[Info:] abc\\nX") && canvas.bars.isEmpty();
        ui = new SonyUi(assets);
        new VCardFields(null, 0, true).draw(ui, new Canvas(), 0);
        assert ui.rows.isEmpty() && ui.left.isEmpty() && ui.right.equals("[Continue]");
    }

    public static void main(String[] args) throws Exception {
        Path assets = Paths.get(args[0]);
        SonyUi ui = new SonyUi(assets);
        selections(ui);
        edgeCases(ui);
        drawing(assets);
        System.out.println("PASS 2048 field subsets, detached copies, defaults, safe review and K770 rows");
    }
}
