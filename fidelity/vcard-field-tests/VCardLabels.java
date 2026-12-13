package dev.k770.nativeui.phone;

import dev.k770.nativeui.SonyUi;

/** Make missed translation lookups observable, without depending on a particular language pack. */
final class VCardLabels {
    static String text(SonyUi ui, String english) { return "[" + english + "]"; }
}
