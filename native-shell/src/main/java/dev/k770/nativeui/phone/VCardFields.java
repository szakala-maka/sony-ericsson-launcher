package dev.k770.nativeui.phone;

import android.graphics.Canvas;
import android.graphics.Paint;
import android.provider.ContactsContract.CommonDataKinds.Phone;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;
import java.util.function.Consumer;
import static dev.k770.nativeui.phone.VCardLabels.text;

/** Detached, per-card checklist. The review and the new card use the same snapshot. */
final class VCardFields {
    private static final String[] PARTS = {"Street:", "City:", "State:", "Zip code:", "Country:"};
    private static final int VISIBLE = 7, TOP = 64, PITCH = 31, BOTTOM = 290;
    private final List<Field> fields = new ArrayList<>();

    private static final class Field {
        final String[] labels;
        final String[] values;
        final Consumer<ContactCard> copy;
        boolean marked;

        Field(String[] values, Consumer<ContactCard> copy, String... labels) {
            this.labels = labels;
            this.values = values;
            this.copy = copy;
        }

        String describe(SonyUi ui, boolean review) {
            StringBuilder result = new StringBuilder(text(ui, labels[0]));
            if (labels.length == 2) result.append(' ').append(text(ui, labels[1]));
            if (values.length == 1) return result.append(' ').append(values[0]).toString();
            for (int i = 0; i < PARTS.length; i++) {
                if (values[i].isEmpty()) continue;
                result.append(review ? '\n' : ' ').append(text(ui, PARTS[i])).append(' ').append(values[i]);
            }
            return result.toString();
        }
    }

    VCardFields(ContactCard source, long preferredPhoneRowId, boolean importing) {
        if (source == null) return;
        add("Name:", source.name, (card, value) -> card.name = value);
        if (!fields.isEmpty()) fields.get(0).marked = true;

        int first = size(), preferred = -1;
        for (ContactCard.Tel phone : source.numbers) {
            if (phone == null || blank(phone.value)) continue;
            if (preferred < 0 && preferredPhoneRowId > 0 && phone.rowId() == preferredPhoneRowId)
                preferred = size();
            // Capture only the primitive type and immutable value, never the provider row.
            int type = phone.type;
            String number = phone.value;
            fields.add(new Field(new String[]{display(number)},
                    card -> card.numbers.add(new ContactCard.Tel(number, type)), phoneLabels(type)));
        }
        if (size() > first) fields.get(preferred < 0 ? first : preferred).marked = true;

        add("Email:", source.email, (card, value) -> card.email = value);
        add("Web address:", source.web, (card, value) -> card.web = value);
        add("Title:", source.title, (card, value) -> card.title = value);
        add("Company:", source.company, (card, value) -> card.company = value);
        address("Work address", source.work, (card, parts) -> card.work = parts);
        address("Home address", source.home, (card, parts) -> card.home = parts);
        add("Birthday:", source.birthday, (card, value) -> card.birthday = value);
        add("Info:", source.note, (card, value) -> card.note = value);
        if (importing) for (Field field : fields) field.marked = true;
    }

    private void add(String label, String value, BiConsumer<ContactCard, String> set) {
        if (!blank(value)) fields.add(new Field(new String[]{display(value)},
                card -> set.accept(card, value), label));
    }

    private void address(String label, String[] source, BiConsumer<ContactCard, String[]> set) {
        if (source == null || source.length != PARTS.length) return;
        String[] parts = new String[PARTS.length], shown = new String[PARTS.length];
        boolean any = false;
        for (int i = 0; i < PARTS.length; i++) {
            parts[i] = blank(source[i]) ? "" : source[i];
            shown[i] = display(parts[i]);
            any |= !parts[i].isEmpty();
        }
        if (any) fields.add(new Field(shown, card -> set.accept(card, parts.clone()), label));
    }

    private static boolean blank(String value) {
        return value == null || value.trim().isEmpty();
    }

    // Preserve compound vCard types using the existing contact labels.
    private static String[] phoneLabels(int type) {
        switch (type) {
            case Phone.TYPE_MOBILE: return new String[]{"Mobile:"};
            case Phone.TYPE_WORK_MOBILE: return new String[]{"Work", "Mobile:"};
            case Phone.TYPE_HOME: return new String[]{"Home:"};
            case Phone.TYPE_WORK: case Phone.TYPE_COMPANY_MAIN: return new String[]{"Work:"};
            case Phone.TYPE_FAX_HOME: return new String[]{"Home", "Fax:"};
            case Phone.TYPE_FAX_WORK: return new String[]{"Work", "Fax:"};
            case Phone.TYPE_OTHER_FAX: return new String[]{"Fax:"};
            default: return new String[]{"Other:"};
        }
    }

    // Keep untrusted values on one line. Only the review may introduce field boundaries.
    private static String display(String value) {
        StringBuilder safe = new StringBuilder(value.length());
        for (int i = 0; i < value.length();) {
            int cp = value.codePointAt(i);
            i += Character.charCount(cp);
            if (cp == '\\') safe.append("\\\\");
            else if (cp == '\n') safe.append("\\n");
            else if (cp == '\r') safe.append("\\r");
            else if (cp == '\t') safe.append("\\t");
            else if (Character.isISOControl(cp) || Character.getType(cp) == Character.SURROGATE
                    || cp == 0x061c || cp == 0x200e || cp == 0x200f
                    || (cp >= 0x2028 && cp <= 0x202e) || (cp >= 0x2066 && cp <= 0x206f)) {
                safe.append("\\u");
                for (int shift = 12; shift >= 0; shift -= 4)
                    safe.append(Character.forDigit((cp >> shift) & 15, 16));
            } else safe.appendCodePoint(cp);
        }
        return safe.toString();
    }

    int size() { return fields.size(); }

    boolean marked(int index) {
        return index >= 0 && index < size() && fields.get(index).marked;
    }

    void toggle(int index) {
        if (index >= 0 && index < size()) fields.get(index).marked = !marked(index);
    }

    int count() {
        int count = 0;
        for (Field field : fields) if (field.marked) count++;
        return count;
    }

    ContactCard selected() {
        ContactCard result = new ContactCard();
        for (Field field : fields) if (field.marked) field.copy.accept(result);
        return result;
    }

    String summary(SonyUi ui) {
        StringBuilder result = new StringBuilder();
        for (Field field : fields) {
            if (!field.marked) continue;
            if (result.length() > 0) result.append('\n');
            result.append(field.describe(ui, true));
        }
        return result.toString();
    }

    void draw(SonyUi ui, Canvas c, int selected) throws IOException {
        ui.title(c, text(ui, "Business card"));
        selected = Math.max(0, Math.min(selected, size() - 1));
        int first = Math.max(0, selected - VISIBLE + 1);
        // SonyUi.securityRows geometry with contactPan to avoid retaining private text in MenuMotion.
        for (int i = first; i < Math.min(size(), first + VISIBLE); i++) {
            int y = TOP + (i - first) * PITCH;
            boolean focus = i == selected;
            if (focus) c.drawBitmap(ui.firmwareSized("Highlight_small_image", 200, 33), 15, y, null);
            c.drawBitmap(ui.artwork.icon(marked(i) ? 58916 : 58912), 4, y + 4, null);
            String line = fields.get(i).describe(ui, false);
            int right = focus ? 215 : 231;
            int pan = focus ? ui.contactPan(i, line, 25, right - 31) : 0;
            int save = c.save();
            try {
                c.clipRect(31, y, right, y + PITCH);
                ui.text(c, line, 31 - pan, y + 24, 25, ui.artwork.color(focus ? "Highlight_text" : "Text"));
            } finally {
                c.restoreToCount(save);
            }
        }
        if (size() > VISIBLE) {
            Paint paint = new Paint();
            int track = BOTTOM - TOP - 2;
            int height = Math.max(6, track * VISIBLE / size());
            int y = TOP + 1 + (int) ((long) first * (track - height) / (size() - VISIBLE));
            paint.setColor(ui.artwork.color("Scrollbar_background"));
            c.drawRect(231, TOP, 240, BOTTOM, paint);
            paint.setColor(ui.artwork.color("Scrollbar_slider"));
            c.drawRect(232, y, 239, y + height, paint);
        }
        String left = size() == 0 ? "" : text(ui, marked(selected) ? "Unmark" : "Mark");
        ui.softkeys(c, left, text(ui, "Continue"));
    }
}
