package dev.k770.nativeui;
import android.graphics.Canvas;
import android.os.Bundle;
import java.io.File;
import java.io.IOException;
import java.util.List;
/** Host-only interaction spy. Does not qualify real Canvas rendering. */
public final class SonyUi {
    public final FakeActivity activity = new FakeActivity();
    public String title = "", body = "", left = "", right = "", opened = "", editorText = "";
    public List<String> rows = java.util.Collections.emptyList();
    public int exits, selected;
    public static final class FakeActivity { public File getFilesDir() { return new File("unused-constructor-path"); } }
    public void invalidate() {}
    public void exit() { exits++; }
    public void open(String id, Bundle arguments) { opened = id; }
    public String text(String value) throws IOException { return value; }
    public List<String> wrap(String value, int size, int width) { return java.util.Arrays.asList(value.split("\\n")); }
    public void message(Canvas canvas, String title, String body, int scroll, String left, String right) {
        this.title = title; this.body = body; this.left = left; this.right = right; rows = java.util.Collections.emptyList();
    }
    public void editor(Canvas canvas, String title, SonyEditor editor, String left, String right) {
        this.title = title; this.editorText = editor.text; this.left = left; this.right = right; rows = java.util.Collections.emptyList();
    }
    public void list(Canvas canvas, String title, List<String> rows, int selected, String left, String right) {
        this.title = title; this.rows = rows; this.selected = selected; this.left = left; this.right = right;
    }
}
