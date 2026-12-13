package android.widget;

public final class Toast {
    public static int shown;
    public static Toast makeText(android.content.Context context, CharSequence message, int duration) {
        return new Toast();
    }
    public void show() { shown++; }
}
