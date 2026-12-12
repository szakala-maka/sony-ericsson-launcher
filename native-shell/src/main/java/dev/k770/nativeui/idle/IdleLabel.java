package dev.k770.nativeui.idle;

import java.io.IOException;

/** Original LNG slots. Launcher-only actions retain their existing English captions. */
enum IdleLabel {
    SMALL(3406), LARGE(3404), PICTURE(3420), DEFAULT(3410), NO_PICTURE(3419), CUSTOM_TEXT(4907),
    LINE_ONE(3309), LINE_TWO(3311), CAMERA_ALBUM(1098), PICTURES(3421), FROM_FILE(6568),
    SELECT_KEY(2270), BACK_KEY(2976), MORE_KEY(2232), EDIT_KEY(2196), HIDE(8503), SHOW(6192),
    PREVIEW_KEY(3943), PREVIEW_ITEM(3944), VIEW(2288), SAVE(2264), CANCEL(2166), OK(2243),
    ENTER_TEXT(5595, "Enter text"), SCREEN_TIMEOUT(7739, "Screen timeout"),
    DELAY(3286, "Delay"), SECONDS(2269, "s"), OPENING(2250, "Opening picture..."),
    SAVE_FAILED(1387, "Cannot save picture"), OPEN_FAILED(2133, "Cannot open picture"),
    PICK_FAILED(2133, "Cannot open pictures"), MISSING(4147, "Picture no longer available");

    final int slot;
    final String english;

    IdleLabel(int slot) { this(slot, null); }
    IdleLabel(int slot, String english) {
        this.slot = slot;
        this.english = english;
    }

    interface Slots { String read(int id) throws IOException; }

    String resolve(boolean useEnglish, Slots slots) throws IOException {
        if (english != null && useEnglish) return english;
        String text = slots.read(slot);
        // The Azerbaijani Show slot is a space. Display (1984) has the verb Göstər.
        return this == SHOW && text.trim().isEmpty() ? slots.read(1984) : text;
    }

    static IdleLabel[] pictureChoices(boolean startup, boolean hasText) {
        if (startup) return hasText ? new IdleLabel[]{PICTURE, DEFAULT, NO_PICTURE, CUSTOM_TEXT}
                : new IdleLabel[]{PICTURE, DEFAULT, NO_PICTURE};
        return hasText ? new IdleLabel[]{PICTURE, NO_PICTURE, CUSTOM_TEXT}
                : new IdleLabel[]{PICTURE, NO_PICTURE};
    }
}
