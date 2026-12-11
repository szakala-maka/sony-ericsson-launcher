package dev.k770.launcher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.SharedPreferences;
import android.graphics.Typeface;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import android.os.SystemClock;
import android.text.InputType;
import android.view.KeyEvent;
import android.view.View;
import android.view.ViewGroup;
import android.widget.AdapterView;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.ScrollView;
import android.widget.Spinner;
import android.widget.TextView;
import android.widget.Toast;

import org.json.JSONArray;
import org.json.JSONException;
import org.json.JSONObject;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.util.ArrayList;
import java.util.Locale;
import java.util.UUID;

/** Platform-only tools. Open with the string extra "tool". */
public final class ToolsActivity extends Activity {
    private static final int BG = 0xff091d30, PANEL = 0xff12344a;
    private static final int INK = 0xffeef8ef, GREEN = 0xff9ee8aa;
    private SharedPreferences prefs;
    private LinearLayout root, body;
    private String tool;
    private JSONArray notes = new JSONArray();
    private ListView notesList;
    private boolean editingNote;
    private String editingId = "";
    private EditText noteTitle, noteBody, expression, amount;
    private TextView answer, clock, conversion;
    private double lastAnswer;
    private boolean running;
    private long elapsed, started;
    private final ArrayList<Long> laps = new ArrayList<>();
    private TextView lapText;
    private final Handler handler = new Handler(Looper.getMainLooper());
    private Spinner category, from, to;
    private boolean settingUnits;
    private Bundle restored;
    private final Runnable tick = new Runnable() {
        @Override public void run() {
            if (clock != null) clock.setText(formatTime(currentElapsed()));
            if (running) handler.postDelayed(this, 50);
        }
    };

    @Override public void onCreate(Bundle state) {
        setTheme(android.R.style.Theme_Material_NoActionBar);
        super.onCreate(state);
        prefs = getSharedPreferences("k770_tools", MODE_PRIVATE);
        restored = state;
        tool = getIntent().getStringExtra("tool");
        if (tool == null) tool = "help";
        String title;
        switch (tool) {
            case "notes": title = "Notes"; break;
            case "calculator": title = "Calculator"; break;
            case "stopwatch": title = "Stopwatch"; break;
            case "converter": title = "Unit converter"; break;
            default: tool = "help"; title = "Physical key help";
        }
        setTitle(title);
        root = new LinearLayout(this);
        root.setOrientation(LinearLayout.VERTICAL);
        root.setBackgroundColor(BG);
        root.setPadding(dp(16), dp(12), dp(16), dp(12));
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            v.setPadding(dp(16) + insets.getSystemWindowInsetLeft(),
                    dp(12) + insets.getSystemWindowInsetTop(),
                    dp(16) + insets.getSystemWindowInsetRight(),
                    dp(12) + insets.getSystemWindowInsetBottom());
            return insets.consumeSystemWindowInsets();
        });
        setContentView(root);
        root.requestApplyInsets();
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::onBackPressed);
        }
        TextView heading = label(title, 24);
        heading.setTextColor(GREEN);
        root.addView(heading);
        root.addView(label("D-pad: move focus  •  Centre / Enter: choose  •  Back: return", 13));
        body = new LinearLayout(this);
        body.setOrientation(LinearLayout.VERTICAL);
        root.addView(body, new LinearLayout.LayoutParams(-1, 0, 1));
        switch (tool) {
            case "notes": showNotes(); break;
            case "calculator": showCalculator(); break;
            case "stopwatch": showStopwatch(); break;
            case "converter": showConverter(); break;
            default: showHelp();
        }
    }

    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }

    private GradientDrawable shape(int fill, int border) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill);
        d.setCornerRadius(dp(5));
        d.setStroke(dp(2), border);
        return d;
    }

    private void focusStyle(View v) {
        StateListDrawable d = new StateListDrawable();
        d.addState(new int[]{android.R.attr.state_pressed}, shape(0xff285b55, GREEN));
        d.addState(new int[]{android.R.attr.state_focused}, shape(0xff234e62, GREEN));
        d.addState(new int[]{android.R.attr.state_selected}, shape(0xff234e62, GREEN));
        d.addState(new int[]{}, shape(PANEL, 0xff345065));
        v.setBackground(d);
        v.setPadding(dp(10), dp(8), dp(10), dp(8));
    }

    private TextView label(String text, int size) {
        TextView v = new TextView(this);
        v.setText(text); v.setTextColor(INK); v.setTextSize(size);
        v.setPadding(0, dp(6), 0, dp(6));
        return v;
    }

    private Button button(String text, Runnable click) {
        Button b = new Button(this);
        b.setText(text); b.setTextColor(INK); b.setAllCaps(false);
        b.setMinHeight(dp(48)); b.setFocusable(true); focusStyle(b);
        b.setOnClickListener(v -> click.run());
        return b;
    }

    private EditText edit(String hint, boolean multi) {
        EditText e = new EditText(this);
        e.setId(View.generateViewId());
        e.setSaveEnabled(false); // State is saved explicitly below, without duplicate large text parcels.
        e.setHint(hint); e.setHintTextColor(0xffa6bbc9); e.setTextColor(INK);
        e.setTextSize(18); e.setSingleLine(!multi);
        e.setInputType(InputType.TYPE_CLASS_TEXT | (multi ? InputType.TYPE_TEXT_FLAG_MULTI_LINE
                | InputType.TYPE_TEXT_FLAG_CAP_SENTENCES : InputType.TYPE_TEXT_FLAG_CAP_SENTENCES));
        e.setGravity(android.view.Gravity.TOP | android.view.Gravity.START);
        focusStyle(e);
        return e;
    }

    private LinearLayout scrollBody() {
        ScrollView scroll = new ScrollView(this);
        scroll.setFillViewport(true);
        LinearLayout content = new LinearLayout(this);
        content.setOrientation(LinearLayout.VERTICAL);
        scroll.addView(content);
        body.addView(scroll, new LinearLayout.LayoutParams(-1, -1));
        return content;
    }

    private void row(LinearLayout parent, Button... buttons) {
        // Vertical actions stay readable at narrow phone widths and large font scales.
        for (Button b : buttons) {
            LinearLayout.LayoutParams p = new LinearLayout.LayoutParams(-1, -2);
            p.topMargin = dp(5); parent.addView(b, p);
        }
    }

    private ArrayAdapter<String> adapter(ArrayList<String> items) {
        return new ArrayAdapter<String>(this, android.R.layout.simple_list_item_1, items) {
            @Override public View getView(int position, View convert, ViewGroup parent) {
                TextView v = (TextView) super.getView(position, convert, parent);
                v.setTextColor(INK); v.setTextSize(17); v.setMinHeight(dp(52));
                v.setPadding(dp(12), dp(10), dp(12), dp(10));
                return v;
            }
            @Override public View getDropDownView(int position, View convert, ViewGroup parent) {
                TextView v = (TextView) super.getDropDownView(position, convert, parent);
                v.setTextColor(INK); v.setBackgroundColor(0x00000000); v.setMinHeight(dp(48));
                return v;
            }
        };
    }

    private void showNotes() {
        body.removeAllViews();
        try { notes = new JSONArray(prefs.getString("notes", "[]")); }
        catch (JSONException e) {
            body.addView(label("Saved notes could not be read. Existing data has been preserved. "
                    + "Do not clear app data if you need to recover those notes.", 18));
            return;
        }
        if (restored != null && restored.getBoolean("note_open")) {
            openNote(restored.getString("note_id", ""), restored.getString("note_title", ""),
                    restored.getString("note_body", ""));
            return;
        }
        if (prefs.getBoolean("draft_open", false)) {
            openNote(prefs.getString("draft_id", ""), prefs.getString("draft_title", ""),
                    prefs.getString("draft_body", ""));
            return;
        }
        editingNote = false;
        body.addView(label("Private on-device notes. Open a note to edit or delete it.", 15));
        body.addView(button("Add note", () -> openNote("", "", "")));
        ArrayList<String> titles = new ArrayList<>();
        for (int i = 0; i < notes.length(); i++) {
            JSONObject n = notes.optJSONObject(i);
            if (n != null) titles.add(n.optString("title", "Untitled") + "\n"
                    + preview(n.optString("body")));
            else titles.add("Unreadable note");
        }
        notesList = new ListView(this);
        notesList.setAdapter(adapter(titles));
        notesList.setSelector(shape(0xff285b55, GREEN));
        notesList.setDrawSelectorOnTop(false);
        notesList.setOnItemClickListener((parent, view, position, id) -> {
            JSONObject n = notes.optJSONObject(position);
            if (n != null) openNote(n.optString("id"), n.optString("title"), n.optString("body"));
        });
        body.addView(notesList, new LinearLayout.LayoutParams(-1, 0, 1));
        TextView empty = label("No notes yet. Choose Add note.", 18);
        body.addView(empty); notesList.setEmptyView(empty);
        if (restored != null) notesList.setSelection(restored.getInt("note_selection", 0));
        restored = null;
    }

    private String preview(String text) {
        text = text.replace('\n', ' ');
        return text.length() > 70 ? text.substring(0, 70) + "…" : text;
    }

    private void openNote(String id, String title, String text) {
        editingNote = true; editingId = id;
        body.removeAllViews();
        LinearLayout content = scrollBody();
        content.addView(label(id.isEmpty() ? "New note" : "Edit note", 20));
        content.addView(label("Title", 15));
        noteTitle = edit("Note title", false); noteTitle.setText(title); content.addView(noteTitle);
        noteTitle.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(200)});
        content.addView(label("Text", 15));
        noteBody = edit("Write a note", true); noteBody.setMinLines(6); noteBody.setText(text);
        noteBody.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(65536)});
        content.addView(noteBody);
        content.addView(label("Save keeps this note. An unfinished draft is recovered when you return.", 13));
        row(content, button("Save", this::saveNote), button("Discard changes", this::discardNote));
        if (!id.isEmpty()) content.addView(button("Delete note…", () ->
                new AlertDialog.Builder(this).setTitle("Delete note?")
                        .setMessage("Permanently delete this note and its current draft?")
                        .setNegativeButton("Cancel", null).setPositiveButton("Delete", (d, w) -> {
                            try {
                                JSONArray updated = new JSONArray(prefs.getString("notes", "[]"));
                                int index = findNote(updated, editingId);
                                if (index >= 0) updated.remove(index);
                                if (persistNotes(updated)) { closeEditor(); showNotes(); }
                            } catch (JSONException e) { toast("Could not delete this note."); }
                        }).show()));
        noteTitle.requestFocus();
    }

    private int findNote(JSONArray items, String id) {
        for (int i = 0; i < items.length(); i++) {
            JSONObject n = items.optJSONObject(i);
            if (n != null && id.equals(n.optString("id"))) return i;
        }
        return -1;
    }

    private void saveNote() {
        String title = noteTitle.getText().toString().trim();
        String text = noteBody.getText().toString();
        if (title.isEmpty() && text.trim().isEmpty()) { toast("Enter a title or note text."); return; }
        try {
            JSONObject n = new JSONObject();
            if (editingId.isEmpty()) editingId = UUID.randomUUID().toString();
            n.put("id", editingId);
            n.put("title", title.isEmpty() ? "Untitled" : title); n.put("body", text);
            JSONArray updated = new JSONArray(prefs.getString("notes", "[]"));
            int index = findNote(updated, editingId);
            if (index < 0) updated.put(n); else updated.put(index, n);
            if (persistNotes(updated)) { closeEditor(); showNotes(); toast("Note saved"); }
        } catch (JSONException e) { toast("Could not save this note."); }
    }

    private boolean persistNotes(JSONArray updated) {
        boolean ok = prefs.edit().putString("notes", updated.toString())
                .remove("draft_open").remove("draft_id").remove("draft_title").remove("draft_body").commit();
        if (ok) notes = updated;
        if (!ok) toast("Storage is unavailable. Your draft is still open; try Save again.");
        return ok;
    }

    private void closeEditor() {
        editingNote = false; restored = null;
        prefs.edit().remove("draft_open").remove("draft_id").remove("draft_title").remove("draft_body").apply();
    }

    private void discardNote() {
        new AlertDialog.Builder(this).setTitle("Discard changes?")
                .setMessage("Unsaved changes to this note will be lost.")
                .setNegativeButton("Keep editing", null).setPositiveButton("Discard", (d, w) -> {
                    closeEditor(); showNotes();
                }).show();
    }

    private void showCalculator() {
        LinearLayout content = scrollBody();
        content.addView(label("Expression", 15));
        expression = edit("Example: (12 + 8) / 4", false);
        expression.setInputType(InputType.TYPE_CLASS_TEXT | InputType.TYPE_TEXT_FLAG_NO_SUGGESTIONS);
        expression.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(2048)});
        expression.setText(restored == null ? prefs.getString("expression", "") : restored.getString("expression", ""));
        lastAnswer = restored == null ? Double.longBitsToDouble(prefs.getLong("answer", 0))
                : restored.getDouble("answer", 0);
        content.addView(expression);
        answer = label(restored == null ? "Result: " + number(lastAnswer)
                : restored.getString("result", "Result: 0"), 24);
        answer.setTextIsSelectable(true); focusStyle(answer); content.addView(answer);
        row(content, button("Calculate (=)", this::calculate), button("Insert last answer", () -> {
            int a = Math.max(0, expression.getSelectionStart()), b = Math.max(0, expression.getSelectionEnd());
            expression.getText().replace(Math.min(a, b), Math.max(a, b), "ans");
        }),
                button("Clear", () -> { expression.setText(""); expression.requestFocus(); }));
        content.addView(label("Type with physical keys. Enter or = calculates; Backspace deletes. "
                + "Use + − * /, % (remainder), ^ (power), parentheses and decimals. "
                + "Functions: sqrt, abs, sin, cos, tan, log (base 10), ln. Trigonometry uses degrees. "
                + "Constants: pi, e, ans. Example: sqrt(81)+2^3. An operator is required: 2*pi.", 16));
        expression.setOnKeyListener((v, code, event) -> {
            if ((code == KeyEvent.KEYCODE_ENTER || code == KeyEvent.KEYCODE_NUMPAD_ENTER
                    || event.getUnicodeChar() == '=') && event.getAction() == KeyEvent.ACTION_DOWN) {
                if (event.getRepeatCount() == 0) calculate();
                return true;
            }
            return false;
        });
        expression.setOnEditorActionListener((v, action, event) -> { calculate(); return true; });
        expression.requestFocus();
    }

    private void calculate() {
        try {
            double value = new CalculatorEngine(expression.getText().toString(), lastAnswer).parse();
            lastAnswer = value; answer.setText("Result: " + number(value));
        } catch (IllegalArgumentException ex) { answer.setText("Error: " + ex.getMessage()); }
    }

    private String number(double value) {
        if (value == 0) return "0";
        DecimalFormat format = new DecimalFormat(Math.abs(value) >= 1e12 || Math.abs(value) < 1e-8
                ? "0.############E0" : "0.############", DecimalFormatSymbols.getInstance(Locale.US));
        return format.format(value);
    }



    private void showStopwatch() {
        if (restored != null) {
            elapsed = restored.getLong("elapsed"); started = restored.getLong("started");
            running = restored.getBoolean("running");
            long[] saved = restored.getLongArray("laps");
            if (saved != null) for (long lap : saved) laps.add(lap);
        } else {
            elapsed = prefs.getLong("stop_elapsed", 0); started = prefs.getLong("stop_started", 0);
            running = prefs.getBoolean("stop_running", false);
            // elapsedRealtime resets at boot; do not turn an old timer into a negative duration.
            int boot = android.provider.Settings.Global.getInt(getContentResolver(), "boot_count", -1);
            if (boot != prefs.getInt("stop_boot", -2) || started > SystemClock.elapsedRealtime()) running = false;
        }
        LinearLayout content = scrollBody();
        clock = label(formatTime(currentElapsed()), 36); clock.setTypeface(Typeface.MONOSPACE);
        clock.setTextColor(GREEN); content.addView(clock);
        Button toggle = button(running ? "Stop" : "Start", () -> {});
        toggle.setOnClickListener(v -> {
            if (running) { elapsed = currentElapsed(); running = false; }
            else { started = SystemClock.elapsedRealtime(); running = true; }
            toggle.setText(running ? "Stop" : "Start");
            handler.removeCallbacks(tick); tick.run(); persistStopwatch();
        });
        row(content, toggle, button("Lap", () -> {
            if (!running) { toast("Start the stopwatch before recording a lap."); return; }
            if (laps.size() >= 100) { toast("100 lap limit. Reset to clear laps."); return; }
            laps.add(currentElapsed()); renderLaps();
        }), button("Reset…", () -> new AlertDialog.Builder(this).setTitle("Reset stopwatch?")
                .setMessage("Stop the timer and clear all laps?").setNegativeButton("Cancel", null)
                .setPositiveButton("Reset", (d, w) -> {
                    running = false; elapsed = 0; laps.clear(); toggle.setText("Start");
                    handler.removeCallbacks(tick); tick.run(); renderLaps(); persistStopwatch();
                }).show()));
        content.addView(label("Uses monotonic elapsed time, including time in the background. "
                + "No background service or alarm. Running state survives reopening on the same boot. "
                + "After a reboot, the saved duration is paused. Laps survive screen rotation.", 15));
        lapText = label("", 17); lapText.setTypeface(Typeface.MONOSPACE); content.addView(lapText); renderLaps();
    }

    private long currentElapsed() {
        return elapsed + (running ? Math.max(0, SystemClock.elapsedRealtime() - started) : 0);
    }
    private static String formatTime(long ms) {
        return String.format(Locale.US, "%02d:%02d:%02d.%02d", ms / 3600000, ms / 60000 % 60,
                ms / 1000 % 60, ms / 10 % 100);
    }
    private void renderLaps() {
        StringBuilder text = new StringBuilder();
        for (int i = laps.size() - 1; i >= 0; i--) text.append(String.format(Locale.US, "Lap %02d  %s  (+%s)\n",
                i + 1, formatTime(laps.get(i)), formatTime(laps.get(i) - (i == 0 ? 0 : laps.get(i - 1)))));
        lapText.setText(text.length() == 0 ? "No laps recorded" : text.toString());
    }
    private void persistStopwatch() {
        prefs.edit().putLong("stop_elapsed", currentElapsed()).putLong("stop_started", SystemClock.elapsedRealtime())
                .putBoolean("stop_running", running).putInt("stop_boot",
                        android.provider.Settings.Global.getInt(getContentResolver(), "boot_count", -1)).apply();
    }

    private static final String[] CATEGORIES = {"Length", "Mass", "Temperature", "Area", "Volume", "Speed", "Data"};
    private static final String[][] UNITS = {
            {"metres", "kilometres", "centimetres", "millimetres", "inches", "feet", "yards", "miles"},
            {"kilograms", "grams", "milligrams", "pounds", "ounces"},
            {"Celsius", "Fahrenheit", "Kelvin"},
            {"square metres", "square kilometres", "hectares", "acres", "square feet"},
            {"litres", "millilitres", "cubic metres", "US gallons", "imperial gallons"},
            {"metres/second", "kilometres/hour", "miles/hour", "knots"},
            {"bytes", "kB (1000 bytes)", "MB (1000² bytes)", "GB (1000³ bytes)", "KiB (1024 bytes)", "MiB (1024² bytes)", "GiB (1024³ bytes)"}
    };
    private static final double[][] FACTORS = {
            {1, 1000, .01, .001, .0254, .3048, .9144, 1609.344},
            {1, .001, .000001, .45359237, .028349523125}, {},
            {1, 1000000, 10000, 4046.8564224, .09290304},
            {1, .001, 1000, 3.785411784, 4.54609},
            {1, 1 / 3.6, .44704, .5144444444444445},
            {1, 1000, 1000000, 1000000000, 1024, 1048576, 1073741824}
    };

    private void showConverter() {
        LinearLayout content = scrollBody();
        category = new Spinner(this); from = new Spinner(this); to = new Spinner(this);
        for (Spinner s : new Spinner[]{category, from, to}) { s.setId(View.generateViewId()); focusStyle(s); }
        category.setAdapter(adapter(strings(CATEGORIES)));
        amount = edit("Value", false);
        amount.setInputType(InputType.TYPE_CLASS_NUMBER | InputType.TYPE_NUMBER_FLAG_DECIMAL | InputType.TYPE_NUMBER_FLAG_SIGNED);
        amount.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(128)});
        amount.setText(restored == null ? "1" : restored.getString("amount", "1"));
        content.addView(label("Category", 15)); content.addView(category);
        content.addView(label("Value", 15)); content.addView(amount);
        content.addView(label("From", 15)); content.addView(from);
        content.addView(label("To", 15)); content.addView(to);
        conversion = label("Choose units and Convert", 23); conversion.setTextIsSelectable(true); focusStyle(conversion);
        content.addView(conversion);
        row(content, button("Convert", this::convert), button("Swap units", () -> {
            int previous = from.getSelectedItemPosition();
            from.setSelection(to.getSelectedItemPosition()); to.setSelection(previous); convert();
        }));
        content.addView(label("Focus a unit selector, press Centre / Enter, then choose with Up / Down. "
                + "Data units show decimal and binary sizes explicitly. US and imperial gallons differ.", 15));
        category.setOnItemSelectedListener(new AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(AdapterView<?> p, View v, int pos, long id) {
                settingUnits = true;
                from.setAdapter(adapter(strings(UNITS[pos]))); to.setAdapter(adapter(strings(UNITS[pos])));
                boolean restore = restored != null && restored.getInt("category", 0) == pos;
                from.setSelection(restore ? restored.getInt("from", 0) : 0);
                to.setSelection(restore ? restored.getInt("to", 1) : 1);
                if (restore) restored = null;
                settingUnits = false; conversion.setText("Choose units and Convert");
            }
            @Override public void onNothingSelected(AdapterView<?> p) { }
        });
        category.setSelection(restored == null ? 0 : restored.getInt("category", 0));
        amount.setOnEditorActionListener((v, action, event) -> { convert(); return true; });
    }

    private ArrayList<String> strings(String[] values) {
        ArrayList<String> result = new ArrayList<>();
        java.util.Collections.addAll(result, values); return result;
    }

    private void convert() {
        if (settingUnits || from.getSelectedItemPosition() < 0 || to.getSelectedItemPosition() < 0) return;
        try {
            double n = Double.parseDouble(amount.getText().toString().trim());
            if (Double.isNaN(n) || Double.isInfinite(n)) throw new NumberFormatException();
            int c = category.getSelectedItemPosition(), f = from.getSelectedItemPosition(), t = to.getSelectedItemPosition();
            double result;
            if (c == 2) {
                double kelvin = f == 0 ? n + 273.15 : f == 1 ? (n - 32) * 5 / 9 + 273.15 : n;
                if (kelvin < -1e-10) { conversion.setText("Temperature cannot be below absolute zero."); return; }
                kelvin = Math.max(0, kelvin);
                result = t == 0 ? kelvin - 273.15 : t == 1 ? (kelvin - 273.15) * 9 / 5 + 32 : kelvin;
            } else {
                if (n < 0) { conversion.setText("Enter a nonnegative value for this category."); return; }
                result = n * FACTORS[c][f] / FACTORS[c][t];
            }
            if (Double.isNaN(result) || Double.isInfinite(result)) { conversion.setText("Result is too large."); return; }
            conversion.setText(number(n) + " " + UNITS[c][f] + " =\n" + number(result) + " " + UNITS[c][t]);
        } catch (NumberFormatException e) { conversion.setText("Enter a finite number. Use a dot for decimals."); }
    }

    private void showHelp() {
        LinearLayout content = scrollBody();
        TextView text = label("D-pad and Centre\nMove between controls with Up / Down / Left / Right. "
                + "The green outline marks focus. Centre or Enter activates a focused button or list item. "
                + "In a text field, arrows move the caret; Tab / Shift+Tab move between controls.\n\n"
                + "Typing\nUse the Android input method configured for your physical keyboard. "
                + "Numeric-key multi-tap or T9 depends on your installed keyboard. "
                + "These utilities do not simulate phone keys. Backspace deletes text.\n\n"
                + "Notes\nAdd note, enter title/text, then Save. Open a saved note to edit or delete it. "
                + "Back asks whether to save or discard changes before returning to the list. "
                + "Leaving with Home keeps a recoverable draft. Delete always asks for confirmation.\n\n"
                + "Calculator\nType an expression and press Enter or =. The D-pad Centre key still selects "
                + "the focused control. Use * for multiplication, / for division, ^ for powers and ans for "
                + "the previous result. Trigonometry is in degrees.\n\n"
                + "Stopwatch\nFocus Start / Stop, Lap or Reset and press Centre. Elapsed time continues while "
                + "you use other apps; this is not an alarm and does not keep the screen awake.\n\n"
                + "Files\nChoose a folder in Android's system picker and allow access. Open folders with "
                + "Centre, use Up folder or Back to return, and focus an action for the selected item. "
                + "The system picker controls which folders are available. Files are opened by installed apps.\n\n"
                + "Navigation\nBack returns to the previous screen; Home returns to your configured Android "
                + "home app. Soft key mappings depend on your device. These tools run on Android and "
                + "do not emulate original Sony Ericsson firmware or its protected services.", 17);
        text.setFocusable(true); focusStyle(text); content.addView(text);
    }

    private void toast(String message) { Toast.makeText(this, message, Toast.LENGTH_LONG).show(); }

    @Override protected void onResume() {
        super.onResume(); if ("stopwatch".equals(tool)) { handler.removeCallbacks(tick); tick.run(); }
    }
    @Override protected void onPause() {
        if (editingNote) prefs.edit().putBoolean("draft_open", true).putString("draft_id", editingId)
                .putString("draft_title", noteTitle.getText().toString()).putString("draft_body", noteBody.getText().toString()).apply();
        if ("calculator".equals(tool)) prefs.edit().putString("expression", expression.getText().toString())
                .putLong("answer", Double.doubleToRawLongBits(lastAnswer)).apply();
        if ("stopwatch".equals(tool)) persistStopwatch();
        handler.removeCallbacks(tick); super.onPause();
    }
    @Override protected void onDestroy() { handler.removeCallbacks(tick); super.onDestroy(); }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        state.putBoolean("note_open", editingNote);
        if (editingNote) {
            state.putString("note_id", editingId); state.putString("note_title", noteTitle.getText().toString());
            state.putString("note_body", noteBody.getText().toString());
        } else if (notesList != null) state.putInt("note_selection", Math.max(0, notesList.getSelectedItemPosition()));
        if (expression != null) {
            state.putString("expression", expression.getText().toString()); state.putDouble("answer", lastAnswer);
            state.putString("result", answer.getText().toString());
        }
        if (clock != null) {
            state.putLong("elapsed", elapsed); state.putLong("started", started); state.putBoolean("running", running);
            long[] values = new long[laps.size()]; for (int i = 0; i < values.length; i++) values[i] = laps.get(i);
            state.putLongArray("laps", values);
        }
        if (category != null) {
            state.putInt("category", category.getSelectedItemPosition()); state.putInt("from", from.getSelectedItemPosition());
            state.putInt("to", to.getSelectedItemPosition()); state.putString("amount", amount.getText().toString());
        }
    }

    @Override public void onBackPressed() {
        if (editingNote) {
            new AlertDialog.Builder(this).setTitle("Leave note?")
                    .setMessage("Save your changes or discard them before returning to the list.")
                    .setPositiveButton("Save", (d, w) -> saveNote())
                    .setNegativeButton("Discard", (d, w) -> { closeEditor(); showNotes(); })
                    .setNeutralButton("Keep editing", null).show();
        } else super.onBackPressed();
    }
}
