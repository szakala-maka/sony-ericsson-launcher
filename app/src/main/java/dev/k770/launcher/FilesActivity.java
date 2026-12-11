package dev.k770.launcher;

import android.app.Activity;
import android.app.AlertDialog;
import android.content.ActivityNotFoundException;
import android.content.ClipData;
import android.content.ContentResolver;
import android.content.Context;
import android.content.Intent;
import android.content.SharedPreferences;
import android.database.Cursor;
import android.graphics.drawable.GradientDrawable;
import android.graphics.drawable.StateListDrawable;
import android.net.Uri;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.os.Handler;
import android.os.Looper;
import android.os.OperationCanceledException;
import android.os.ParcelFileDescriptor;
import android.os.SystemClock;
import android.provider.DocumentsContract;
import android.provider.DocumentsContract.Document;
import android.view.View;
import android.view.ViewGroup;
import android.widget.ArrayAdapter;
import android.widget.Button;
import android.widget.EditText;
import android.widget.LinearLayout;
import android.widget.ListView;
import android.widget.PopupMenu;
import android.widget.TextView;
import android.widget.Toast;

import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.HashSet;
import java.util.Set;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/** Storage Access Framework browser. No filesystem paths or storage permissions. */
public final class FilesActivity extends Activity {
    private static final int PICK_TREE = 301, PICK_FILE = 302;
    private static final int BG = 0xff091d30, PANEL = 0xff12344a, INK = 0xffeef8ef, GREEN = 0xff9ee8aa;
    private static boolean partial(int flags) {
        return android.os.Build.VERSION.SDK_INT >= 29 && (flags & Document.FLAG_PARTIAL) != 0;
    }
    private BrowserSession session;
    private LinearLayout root;
    private TextView breadcrumb, status, selection, clipboardStatus;
    private ListView list;
    private ArrayAdapter<Entry> adapter;
    private Button up, refresh, open, actions, choose;
    private int selected = -1;
    private AlertDialog editor;
    private EditText nameInput, textInput;
    private String editorAction;
    private Entry editorEntry;
    private Bundle restoreEditor;
    private boolean resumed;

    @Override public void onCreate(Bundle state) {
        setTheme(android.R.style.Theme_Material_NoActionBar);
        super.onCreate(state);
        setTitle("Files");
        Object retained = getLastNonConfigurationInstance();
        session = retained instanceof BrowserSession ? (BrowserSession) retained : new BrowserSession(getApplicationContext());
        if (retained == null) session.restore(state);
        selected = state == null ? -1 : state.getInt("selection", -1);
        if (state != null && state.containsKey("editor_action")) restoreEditor = state;
        createUi();
        session.owner = this;
        render();
        if (retained == null && session.tree != null) session.load();
    }

    private int dp(int value) { return Math.round(value * getResources().getDisplayMetrics().density); }

    private GradientDrawable shape(int fill, int border) {
        GradientDrawable d = new GradientDrawable();
        d.setColor(fill); d.setCornerRadius(dp(5)); d.setStroke(dp(2), border); return d;
    }

    private void focusStyle(View v) {
        StateListDrawable d = new StateListDrawable();
        d.addState(new int[]{-android.R.attr.state_enabled}, shape(BG, 0xff243b4c));
        d.addState(new int[]{android.R.attr.state_pressed}, shape(0xff285b55, GREEN));
        d.addState(new int[]{android.R.attr.state_focused}, shape(0xff234e62, GREEN));
        d.addState(new int[]{}, shape(PANEL, 0xff345065));
        v.setBackground(d); v.setPadding(dp(9), dp(6), dp(9), dp(6));
    }

    private TextView label(String text, int size) {
        TextView v = new TextView(this); v.setText(text); v.setTextSize(size); v.setTextColor(INK);
        v.setPadding(0, dp(4), 0, dp(4)); return v;
    }

    private Button button(String text, Runnable click) {
        Button b = new Button(this); b.setText(text); b.setTextSize(14); b.setAllCaps(false);
        b.setTextColor(new android.content.res.ColorStateList(new int[][]{{-android.R.attr.state_enabled}, {}},
                new int[]{0xff81939e, INK}));
        b.setMinHeight(dp(48)); b.setMinimumWidth(0); b.setMinWidth(0); focusStyle(b);
        b.setOnClickListener(v -> click.run()); return b;
    }

    private void row(Button a, Button b) {
        LinearLayout row = new LinearLayout(this);
        LinearLayout.LayoutParams left = new LinearLayout.LayoutParams(0, -2, 1);
        left.setMarginEnd(dp(5));
        row.addView(a, left); row.addView(b, new LinearLayout.LayoutParams(0, -2, 1));
        root.addView(row);
    }

    private void createUi() {
        root = new LinearLayout(this); root.setOrientation(LinearLayout.VERTICAL); root.setBackgroundColor(BG);
        root.setPadding(dp(12), dp(8), dp(12), dp(8));
        root.setOnApplyWindowInsetsListener((v, insets) -> {
            v.setPadding(dp(12) + insets.getSystemWindowInsetLeft(), dp(8) + insets.getSystemWindowInsetTop(),
                    dp(12) + insets.getSystemWindowInsetRight(), dp(8) + insets.getSystemWindowInsetBottom());
            return insets.consumeSystemWindowInsets();
        });
        setContentView(root); root.requestApplyInsets();
        if (android.os.Build.VERSION.SDK_INT >= 33) {
            getOnBackInvokedDispatcher().registerOnBackInvokedCallback(
                    android.window.OnBackInvokedDispatcher.PRIORITY_DEFAULT, this::onBackPressed);
        }
        TextView heading = label("Files", 24); heading.setTextColor(GREEN); root.addView(heading);
        breadcrumb = label("Choose a folder to browse", 15); breadcrumb.setMaxLines(2); root.addView(breadcrumb);
        status = label("", 13); status.setMaxLines(3);
        status.setAccessibilityLiveRegion(View.ACCESSIBILITY_LIVE_REGION_POLITE); root.addView(status);
        choose = button("Choose folder…", this::pickFolder);
        row(choose, button("System file picker…", this::pickFile));
        list = new ListView(this); list.setId(View.generateViewId());
        list.setSelector(shape(0xff285b55, GREEN)); list.setDrawSelectorOnTop(false);
        list.setChoiceMode(ListView.CHOICE_MODE_SINGLE);
        adapter = new ArrayAdapter<Entry>(this, android.R.layout.simple_list_item_1, new ArrayList<>()) {
            @Override public View getView(int position, View recycled, ViewGroup parent) {
                TextView view = (TextView) super.getView(position, recycled, parent);
                view.setTextColor(INK); view.setTextSize(17); view.setMinHeight(dp(50));
                view.setPadding(dp(10), dp(8), dp(10), dp(8));
                return view;
            }
        };
        list.setAdapter(adapter);
        list.setOnItemSelectedListener(new android.widget.AdapterView.OnItemSelectedListener() {
            @Override public void onItemSelected(android.widget.AdapterView<?> p, View v, int position, long id) {
                selected = position; updateActions();
            }
            @Override public void onNothingSelected(android.widget.AdapterView<?> p) { }
        });
        list.setOnItemClickListener((parent, view, position, id) -> {
            selected = position; updateActions(); openSelected();
        });
        list.setOnItemLongClickListener((parent, view, position, id) -> {
            selected = position; list.setItemChecked(position, true); updateActions();
            if (open.isEnabled()) open.requestFocus();
            return true;
        });
        root.addView(list, new LinearLayout.LayoutParams(-1, 0, 1));
        clipboardStatus = label("", 13); clipboardStatus.setMaxLines(2); root.addView(clipboardStatus);
        selection = label("No item selected", 13); selection.setMaxLines(2); root.addView(selection);
        up = button("Up folder", this::navigateUp);
        open = button("Open selected", this::openSelected);
        row(up, open);
        refresh = button("Refresh", () -> session.load());
        actions = button("Actions…", this::showActions); row(actions, refresh);
    }

    private void render() {
        if (isFinishing() || isDestroyed()) return;
        StringBuilder trail = new StringBuilder();
        for (Folder folder : session.path) {
            if (trail.length() > 0) trail.append(" / ");
            trail.append(folder.name);
        }
        breadcrumb.setText(trail.length() == 0 ? "Choose a folder to browse" : trail.toString());
        updateStatus();
        int previous = selected;
        adapter.clear(); adapter.addAll(session.entries); adapter.notifyDataSetChanged();
        selected = adapter.getCount() == 0 ? -1 : Math.max(0, Math.min(previous, adapter.getCount() - 1));
        if (selected >= 0) { list.setSelection(selected); list.setItemChecked(selected, true); }
        updateActions();
        if (restoreEditor != null && !session.loading && !session.mutating) root.post(() -> {
            if (restoreEditor != null && !session.loading && !session.mutating) restoreInput(restoreEditor);
        });
    }

    private Entry selectedEntry() {
        return selected >= 0 && selected < session.entries.size() ? session.entries.get(selected) : null;
    }

    private void updateStatus() {
        Transfer transfer = session.transfer;
        status.setText(transfer != null ? transfer.status() : session.loading ? "Loading folder…"
                : session.mutating ? "Working…" : session.message);
        actions.setText(transfer != null ? "Cancel transfer" : session.loading && !session.lastTransferResult.isEmpty()
                ? "Transfer result" : "Actions…");
        actions.setEnabled(transfer != null ? !transfer.cancelled && !transfer.deletionStarted : actions.isEnabled());
    }

    private void updateActions() {
        if (selection == null) return;
        Entry entry = selectedEntry();
        boolean ready = !session.loading && !session.mutating;
        choose.setEnabled(!session.mutating); // A different folder can recover from a stalled provider query.
        up.setEnabled(ready && session.path.size() > 1);
        refresh.setEnabled(ready && session.tree != null);
        open.setEnabled(ready && entry != null);
        boolean create = ready && session.tree != null && (session.folderFlags & Document.FLAG_DIR_SUPPORTS_CREATE) != 0;
        actions.setEnabled(session.transfer != null ? !session.transfer.cancelled && !session.transfer.deletionStarted
                : !session.mutating && (!session.lastTransferResult.isEmpty()
                || ready && (entry != null || create || session.clipboard != null)));
        Clipboard clip = session.clipboard;
        clipboardStatus.setVisibility(clip == null ? View.GONE : View.VISIBLE);
        clipboardStatus.setText(clip == null ? "" : (clip.cut ? "Cut: " : "Copy: ") + clip.source.name
                + (clip.source.size < 0 ? " (size unknown)" : " (" + clip.source.size + " bytes)")
                + "\nBrowse destination, then Actions → Paste.");
        selection.setText(entry == null ? "No item selected" : "Selected: " + entry.name);
        if (entry != null) list.setItemChecked(selected, true);
    }

    private void showActions() {
        if (session.transfer != null) { session.transfer.requestCancel(); updateStatus(); return; }
        if (session.loading && !session.lastTransferResult.isEmpty()) { showLastTransferResult(); return; }
        Entry entry = selectedEntry();
        if (session.loading || session.mutating) return;
        PopupMenu menu = new PopupMenu(this, actions);
        boolean create = session.tree != null && (session.folderFlags & Document.FLAG_DIR_SUPPORTS_CREATE) != 0;
        menu.getMenu().add(0, 1, 0, "New text document…").setEnabled(create);
        menu.getMenu().add(0, 2, 1, "New folder…").setEnabled(create);
        menu.getMenu().add(0, 3, 2, "Rename selected…").setEnabled(entry != null && (entry.flags & Document.FLAG_SUPPORTS_RENAME) != 0);
        menu.getMenu().add(0, 4, 3, "Delete selected…").setEnabled(entry != null && (entry.flags & Document.FLAG_SUPPORTS_DELETE) != 0);
        menu.getMenu().add(0, 5, 4, "Share selected…").setEnabled(entry != null && !entry.directory && !entry.virtual);
        boolean regular = entry != null && !entry.directory && !entry.virtual
                && !partial(entry.flags);
        menu.getMenu().add(0, 6, 5, "Copy selected").setEnabled(regular);
        menu.getMenu().add(0, 7, 6, "Cut selected").setEnabled(regular && (entry.flags & Document.FLAG_SUPPORTS_DELETE) != 0);
        menu.getMenu().add(0, 8, 7, "Paste into this folder…").setEnabled(create && session.clipboard != null);
        menu.getMenu().add(0, 9, 8, "Clear file clipboard").setEnabled(session.clipboard != null);
        menu.getMenu().add(0, 10, 9, "Last transfer result…").setEnabled(!session.lastTransferResult.isEmpty());
        menu.setOnMenuItemClickListener(item -> {
            switch (item.getItemId()) {
                case 1: editOperation("text", null, null, null); break;
                case 2: editOperation("folder", null, null, null); break;
                case 3: editOperation("rename", selectedEntry(), null, null); break;
                case 4: confirmDelete(); break;
                case 5: shareSelected(); break;
                case 6: rememberFile(false); break;
                case 7: rememberFile(true); break;
                case 8: editOperation("paste", null, null, null); break;
                case 9: session.clipboard = null; updateActions(); break;
                case 10: showLastTransferResult(); break;
                default: return false;
            }
            return true;
        });
        menu.show();
    }

    private void showLastTransferResult() {
        new AlertDialog.Builder(this).setTitle("Last transfer result")
                .setMessage(session.lastTransferResult).setPositiveButton("OK", null).show();
    }

    private void rememberFile(boolean cut) {
        Entry entry = selectedEntry();
        if (session.loading || session.mutating || entry == null || entry.directory || entry.virtual
                || (entry.flags & Document.FLAG_PARTIAL) != 0
                || (cut && (entry.flags & Document.FLAG_SUPPORTS_DELETE) == 0)) return;
        session.clipboard = new Clipboard(entry, cut);
        updateActions();
        toast((cut ? "Cut queued; source is unchanged. " : "Copy queued. ")
                + "Browse to a destination and choose Actions → Paste.");
    }

    private void pickFolder() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT_TREE);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION | Intent.FLAG_GRANT_PREFIX_URI_PERMISSION);
        if (session.tree != null) intent.putExtra(DocumentsContract.EXTRA_INITIAL_URI, session.tree);
        startPicker(intent, PICK_TREE);
    }

    private void pickFile() {
        Intent intent = new Intent(Intent.ACTION_OPEN_DOCUMENT);
        intent.setType("*/*"); intent.addCategory(Intent.CATEGORY_OPENABLE);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_PERSISTABLE_URI_PERMISSION);
        startPicker(intent, PICK_FILE);
    }

    private void startPicker(Intent intent, int request) {
        try { startActivityForResult(intent, request); }
        catch (ActivityNotFoundException | SecurityException ex) { toast("No system document picker is available."); }
    }

    @Override protected void onActivityResult(int request, int result, Intent data) {
        super.onActivityResult(request, result, data);
        if (result != RESULT_OK || data == null || data.getData() == null) return;
        Uri uri = data.getData();
        if (!"content".equals(uri.getScheme())) {
            toast("The provider returned an unsupported document URI."); return;
        }
        if (request == PICK_TREE) {
            try {
                if (!DocumentsContract.isTreeUri(uri)) throw new IllegalArgumentException("Not a folder grant");
                final int grant = (data.getFlags() & Intent.FLAG_GRANT_WRITE_URI_PERMISSION) != 0
                        ? Intent.FLAG_GRANT_READ_URI_PERMISSION | Intent.FLAG_GRANT_WRITE_URI_PERMISSION
                        : Intent.FLAG_GRANT_READ_URI_PERMISSION;
                String warning = "";
                try { getContentResolver().takePersistableUriPermission(uri, grant); }
                catch (SecurityException | IllegalArgumentException ex) { warning = "Provider granted temporary access only. Choose the folder again after reopening. "; }
                session.choose(uri, warning); selected = -1;
            } catch (RuntimeException ex) { toast("This provider did not return an accessible folder."); }
        } else if (request == PICK_FILE) {
            // This one-shot fallback needs no retained file grant.
            session.openPicked(uri);
        }
    }

    private void openSelected() {
        if (session.loading || session.mutating) return;
        Entry entry = selectedEntry(); if (entry == null) return;
        if (entry.directory) {
            session.path.add(new Folder(entry.uri, entry.name)); selected = -1; session.load();
        } else if (entry.virtual) {
            toast("This is a virtual document. Open it through its provider or the system file picker.");
        } else viewFile(entry.uri, entry.mime);
    }

    private void viewFile(Uri uri, String mime) {
        Intent intent = new Intent(Intent.ACTION_VIEW).setDataAndType(uri, mime);
        intent.addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        intent.setClipData(ClipData.newRawUri("Document", uri));
        try { startActivity(intent); }
        catch (ActivityNotFoundException ex) { toast("No installed app can open this file type. Try the system file picker."); }
        catch (SecurityException | IllegalArgumentException ex) { toast("The file could not be opened. Refresh or choose the folder again."); }
    }

    private void shareSelected() {
        Entry entry = selectedEntry();
        if (entry == null || entry.directory || entry.virtual || session.loading || session.mutating) return;
        Intent send = new Intent(Intent.ACTION_SEND).setType(entry.mime)
                .putExtra(Intent.EXTRA_STREAM, entry.uri).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION);
        send.setClipData(ClipData.newRawUri(entry.name, entry.uri));
        try { startActivity(Intent.createChooser(send, "Share " + entry.name)); }
        catch (ActivityNotFoundException | SecurityException | IllegalArgumentException ex) {
            toast("No available app can share this document.");
        }
    }

    private void navigateUp() {
        if (session.path.size() > 1 && !session.loading && !session.mutating) {
            session.path.remove(session.path.size() - 1); selected = -1; session.load();
        }
    }

    private void confirmDelete() {
        Entry entry = selectedEntry();
        if (entry == null || session.loading || session.mutating) return;
        new AlertDialog.Builder(this).setTitle(entry.directory ? "Delete folder?" : "Delete file?")
                .setMessage("Permanently delete “" + entry.name + "”?"
                        + (entry.directory ? "\nThe provider may also delete everything inside this folder." : "")
                        + "\nThis cannot be undone here.")
                .setNegativeButton("Cancel", null).setPositiveButton("Delete", (d, w) ->
                        session.mutate(resolver -> {
                            if (!DocumentsContract.deleteDocument(resolver, entry.uri)) throw new IOException("Provider refused deletion");
                            return "Deleted “" + entry.name + "”.";
                        })).show();
    }

    private void editOperation(String action, Entry entry, String savedName, String savedText) {
        if (session.loading || session.mutating) return;
        if (action.equals("rename") && entry == null) return;
        final Clipboard clip = action.equals("paste") ? session.clipboard : null;
        if (action.equals("paste") && clip == null) return;
        editorAction = action; editorEntry = entry;
        LinearLayout content = new LinearLayout(this); content.setOrientation(LinearLayout.VERTICAL);
        content.setPadding(dp(20), dp(8), dp(20), dp(8)); content.setBackgroundColor(BG);
        if (clip != null) content.addView(label((clip.cut ? "Move " : "Copy ") + clip.source.name
                + " into " + session.path.get(session.path.size() - 1).name
                + ". Existing names are refused."
                + (clip.cut ? "\nCut copies first, then deletes the source after successful close. Do not edit the source during transfer."
                : "\nThe original is kept."), 14));
        content.addView(label(action.equals("rename") ? "New name" : "Name", 15));
        nameInput = new EditText(this); nameInput.setSingleLine(true); nameInput.setTextColor(INK);
        nameInput.setHintTextColor(0xffa6bbc9); focusStyle(nameInput);
        nameInput.setHint(action.equals("text") ? "note.txt" : "Folder name");
        nameInput.setText(savedName != null ? savedName : clip != null ? clip.source.name : action.equals("rename") ? entry.name : "");
        content.addView(nameInput);
        textInput = null;
        if (action.equals("text")) {
            content.addView(label("Text (UTF-8)", 15));
            textInput = new EditText(this); textInput.setTextColor(INK); focusStyle(textInput);
            textInput.setInputType(android.text.InputType.TYPE_CLASS_TEXT
                    | android.text.InputType.TYPE_TEXT_FLAG_MULTI_LINE | android.text.InputType.TYPE_TEXT_FLAG_CAP_SENTENCES);
            textInput.setMinLines(3); textInput.setMaxLines(6);
            textInput.setFilters(new android.text.InputFilter[]{new android.text.InputFilter.LengthFilter(65536)});
            if (savedText != null) textInput.setText(savedText);
            content.addView(textInput);
        }
        android.widget.ScrollView scroll = new android.widget.ScrollView(this); scroll.addView(content);
        editor = new AlertDialog.Builder(this).setTitle(clip != null ? "Paste file" : action.equals("rename") ? "Rename document" :
                        action.equals("folder") ? "New folder" : "New text document")
                .setView(scroll).setNegativeButton("Cancel", null)
                .setPositiveButton(clip != null ? "Paste" : action.equals("rename") ? "Rename" : "Create", null).create();
        editor.setOnShowListener(d -> editor.getButton(AlertDialog.BUTTON_POSITIVE).setOnClickListener(v -> {
            String name = nameInput.getText().toString().trim();
            if (name.isEmpty() || name.equals(".") || name.equals("..") || name.contains("/")
                    || name.contains("\\") || name.indexOf('\0') >= 0 || name.length() > 255) {
                nameInput.setError("Use a name of 1–255 characters without slash or backslash."); return;
            }
            String text = textInput == null ? "" : textInput.getText().toString();
            if (text.length() > 65536) { textInput.setError("Keep new text documents below 65,536 characters."); return; }
            Uri parent = session.currentUri();
            if (parent == null) { toast("Choose a folder first."); return; }
            // Capture immutable values before closing the dialog or dispatching work.
            final String operation = action;
            final Uri target = entry == null ? null : entry.uri;
            editor.dismiss();
            if (clip != null) { session.paste(clip, parent, name); return; }
            session.mutate(resolver -> {
                if (operation.equals("rename")) {
                    Uri renamed = DocumentsContract.renameDocument(resolver, target, name);
                    if (renamed == null) throw new IOException("Provider refused rename");
                    return "Renamed to “" + name + "”.";
                }
                Uri created = DocumentsContract.createDocument(resolver, parent,
                        operation.equals("folder") ? Document.MIME_TYPE_DIR : "text/plain", name);
                if (created == null) throw new IOException("Provider refused creation");
                if (operation.equals("text")) {
                    try (OutputStream stream = resolver.openOutputStream(created, "wt")) {
                        if (stream == null) throw new IOException("Provider returned no output stream");
                        stream.write(text.getBytes(StandardCharsets.UTF_8));
                    } catch (Exception ex) {
                        // Keep the new artifact visible: deletion could fail or remove a provider-managed object.
                        throw new IOException("Document was created, but text could not be written. Refresh to inspect it.", ex);
                    }
                }
                return "Created “" + name + "”. Provider may adjust duplicate names.";
            });
        }));
        editor.setOnDismissListener(d -> { editorAction = null; editorEntry = null; });
        editor.show(); nameInput.requestFocus(); nameInput.selectAll();
    }

    private void restoreInput(Bundle state) {
        if (isFinishing() || isDestroyed()) return;
        Entry entry = null;
        String uri = state.getString("editor_uri");
        if (uri != null) entry = new Entry(Uri.parse(uri), state.getString("editor_old_name", "Document"),
                state.getString("editor_mime", "application/octet-stream"), state.getInt("editor_flags"), -1);
        editOperation(state.getString("editor_action", "text"), entry,
                state.getString("editor_name", ""), state.getString("editor_text", ""));
        restoreEditor = null;
    }

    private void toast(String message) { Toast.makeText(this, message, Toast.LENGTH_LONG).show(); }

    @Override public Object onRetainNonConfigurationInstance() { return session; }

    @Override protected void onResume() {
        super.onResume(); resumed = true; session.openPending();
    }

    @Override protected void onPause() { resumed = false; super.onPause(); }

    @Override protected void onSaveInstanceState(Bundle state) {
        super.onSaveInstanceState(state);
        session.save(state); state.putInt("selection", selected);
        if (editor != null && editor.isShowing() && editorAction != null) {
            state.putString("editor_action", editorAction); state.putString("editor_name", nameInput.getText().toString());
            if (textInput != null) state.putString("editor_text", textInput.getText().toString());
            if (editorEntry != null) {
                state.putString("editor_uri", editorEntry.uri.toString()); state.putString("editor_old_name", editorEntry.name);
                state.putString("editor_mime", editorEntry.mime); state.putInt("editor_flags", editorEntry.flags);
            }
        }
    }

    @Override protected void onDestroy() {
        if (session.owner == this) session.owner = null;
        if (editor != null) editor.dismiss();
        if (!isChangingConfigurations()) session.close();
        super.onDestroy();
    }

    @Override public void onBackPressed() {
        if (session.mutating) {
            toast(session.transfer != null ? "Use Cancel transfer, or wait for the provider to finish."
                    : "Please wait for the document operation to finish.");
            return;
        }
        if (session.path.size() > 1) {
            session.path.remove(session.path.size() - 1); selected = -1; session.load();
        } else super.onBackPressed();
    }

    private static final class Folder {
        final Uri uri; final String name;
        Folder(Uri uri, String name) { this.uri = uri; this.name = name; }
    }

    private static final class Entry {
        final Uri uri; final String name, mime;
        final int flags; final long size;
        final boolean directory, virtual;
        Entry(Uri uri, String name, String mime, int flags, long size) {
            this.uri = uri; this.name = name; this.mime = mime; this.flags = flags; this.size = size;
            directory = Document.MIME_TYPE_DIR.equals(mime);
            virtual = (flags & Document.FLAG_VIRTUAL_DOCUMENT) != 0;
        }
        @Override public String toString() {
            return (directory ? "[Folder] " : "") + name + (directory ? "" : "\n"
                    + (virtual ? "Virtual document" : size < 0 ? mime : size + " bytes · " + mime));
        }
    }

    /** In-app clipboard only: configuration changes retain it, process death discards it. */
    private static final class Clipboard {
        final Entry source;
        final boolean cut;
        Clipboard(Entry source, boolean cut) { this.source = source; this.cut = cut; }
    }

    private static final class Transfer {
        volatile boolean cancelled, deletionStarted;
        volatile long bytes, size = -1;
        volatile String phase = "Checking source and destination…";

        synchronized void requestCancel() { if (!deletionStarted) cancelled = true; }
        synchronized boolean beginDelete() {
            if (cancelled) return false;
            deletionStarted = true; return true;
        }
        void check() { if (cancelled) throw new OperationCanceledException(); }
        String status() {
            return (cancelled ? "Cancellation requested; waiting for provider…" : phase)
                    + "\n" + bytes + (size < 0 ? " bytes (total unknown)" : " / " + size + " bytes")
                    + (deletionStarted ? "\nFinishing source deletion…" : "\nCancel transfer keeps the source.");
        }
    }

    private static final class DocumentInfo {
        final String name, mime;
        final int flags;
        final long size, modified;
        DocumentInfo(String name, String mime, int flags, long size, long modified) {
            this.name = name; this.mime = mime; this.flags = flags; this.size = size; this.modified = modified;
        }
        boolean regular() {
            return mime != null && !Document.MIME_TYPE_DIR.equals(mime)
                    && (flags & Document.FLAG_VIRTUAL_DOCUMENT) == 0 && !partial(flags);
        }
        boolean sameVersion(DocumentInfo other) {
            return regular() && other.regular() && name.equals(other.name) && mime.equals(other.mime)
                    && size == other.size && modified == other.modified;
        }
    }

    private interface DocumentWork { String run(ContentResolver resolver) throws Exception; }

    /** Retained across configuration changes. Workers only retain application context. */
    private static final class BrowserSession {
        final ContentResolver resolver;
        final SharedPreferences prefs;
        final ExecutorService worker = Executors.newSingleThreadExecutor();
        // A stalled tree query must not block opening a file from the independent picker.
        final ExecutorService pickerWorker = Executors.newSingleThreadExecutor();
        final Handler main = new Handler(Looper.getMainLooper());
        final ArrayList<Folder> path = new ArrayList<>();
        final ArrayList<Entry> entries = new ArrayList<>();
        FilesActivity owner;
        Uri tree;
        int folderFlags, generation;
        boolean loading, mutating, closed;
        String message = "Choose a folder, or open a file through the system picker.";
        String grantWarning = "";
        String operationMessage = "";
        Clipboard clipboard;
        Transfer transfer;
        String lastTransferResult = "";
        CancellationSignal queryCancellation;
        Uri pendingOpen;
        String pendingMime;

        BrowserSession(Context app) {
            resolver = app.getContentResolver(); prefs = app.getSharedPreferences("k770_files", MODE_PRIVATE);
        }

        Uri currentUri() { return path.isEmpty() ? null : path.get(path.size() - 1).uri; }

        void restore(Bundle state) {
            String saved = state == null ? prefs.getString("tree", null) : state.getString("tree", prefs.getString("tree", null));
            if (saved == null) return;
            try {
                tree = Uri.parse(saved);
                if (!"content".equals(tree.getScheme()) || tree.getAuthority() == null
                        || !DocumentsContract.isTreeUri(tree)) throw new IllegalArgumentException();
                if (state != null) {
                    ArrayList<String> uris = state.getStringArrayList("folder_uris");
                    ArrayList<String> names = state.getStringArrayList("folder_names");
                    if (uris != null && names != null && uris.size() == names.size()) {
                        for (int i = 0; i < uris.size(); i++) {
                            Uri uri = Uri.parse(uris.get(i));
                            if (!tree.getAuthority().equals(uri.getAuthority()) || !DocumentsContract.isTreeUri(uri)
                                    || !DocumentsContract.getTreeDocumentId(tree).equals(DocumentsContract.getTreeDocumentId(uri)))
                                throw new IllegalArgumentException();
                            path.add(new Folder(uri, names.get(i)));
                        }
                    }
                }
                if (path.isEmpty()) path.add(new Folder(DocumentsContract.buildDocumentUriUsingTree(tree,
                        DocumentsContract.getTreeDocumentId(tree)), "Selected folder"));
            } catch (RuntimeException ex) { tree = null; path.clear(); message = "Saved folder is unavailable. Choose a folder again."; }
        }

        void save(Bundle state) {
            if (tree == null) return;
            state.putString("tree", tree.toString());
            ArrayList<String> uris = new ArrayList<>(), names = new ArrayList<>();
            for (Folder f : path) { uris.add(f.uri.toString()); names.add(f.name); }
            state.putStringArrayList("folder_uris", uris); state.putStringArrayList("folder_names", names);
        }

        void choose(Uri uri, String warning) {
            tree = uri; path.clear(); entries.clear(); grantWarning = warning; operationMessage = "";
            path.add(new Folder(DocumentsContract.buildDocumentUriUsingTree(uri, DocumentsContract.getTreeDocumentId(uri)), "Selected folder"));
            prefs.edit().putString("tree", uri.toString()).apply(); load();
        }

        void notifyUi() { if (owner != null) owner.render(); }

        void openPicked(Uri uri) {
            if (closed) return;
            pickerWorker.execute(() -> {
                String type;
                try { type = resolver.getType(uri); }
                catch (RuntimeException ex) { type = null; }
                final String mime = type == null || type.isEmpty() ? "application/octet-stream" : type;
                main.post(() -> {
                    if (closed) return;
                    pendingOpen = uri; pendingMime = mime; openPending();
                });
            });
        }

        void openPending() {
            if (owner == null || !owner.resumed || pendingOpen == null || closed) return;
            Uri uri = pendingOpen; String mime = pendingMime;
            pendingOpen = null; pendingMime = null;
            owner.viewFile(uri, mime);
        }

        void load() {
            if (closed || mutating || tree == null || currentUri() == null) return;
            int version = ++generation;
            if (queryCancellation != null) queryCancellation.cancel();
            CancellationSignal cancellation = new CancellationSignal(); queryCancellation = cancellation;
            Uri folder = currentUri(), chosenTree = tree;
            entries.clear(); folderFlags = 0; loading = true; notifyUi();
            worker.execute(() -> {
                ArrayList<Entry> result = new ArrayList<>();
                int flags = 0; String name = "Selected folder"; String error = null; boolean providerLoading = false;
                try {
                    try (Cursor metadata = resolver.query(folder,
                            new String[]{Document.COLUMN_DISPLAY_NAME, Document.COLUMN_FLAGS, Document.COLUMN_MIME_TYPE},
                            null, null, null, cancellation)) {
                        if (metadata == null || !metadata.moveToFirst()) throw new FileNotFoundException();
                        if (!Document.MIME_TYPE_DIR.equals(metadata.getString(2))) throw new IOException("The selected document is not a folder.");
                        name = metadata.isNull(0) ? "Unnamed folder" : metadata.getString(0);
                        flags = metadata.getInt(1);
                    }
                    Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(chosenTree, DocumentsContract.getDocumentId(folder));
                    try (Cursor cursor = resolver.query(children, new String[]{Document.COLUMN_DOCUMENT_ID,
                            Document.COLUMN_DISPLAY_NAME, Document.COLUMN_MIME_TYPE, Document.COLUMN_FLAGS, Document.COLUMN_SIZE},
                            null, null, null, cancellation)) {
                        if (cursor == null) throw new IOException("Provider returned no directory listing.");
                        while (cursor.moveToNext()) {
                            cancellation.throwIfCanceled();
                            String id = cursor.getString(0); if (id == null) continue;
                            String itemName = cursor.isNull(1) ? "Unnamed document" : cursor.getString(1);
                            String mime = cursor.isNull(2) ? "application/octet-stream" : cursor.getString(2);
                            result.add(new Entry(DocumentsContract.buildDocumentUriUsingTree(chosenTree, id), itemName,
                                    mime, cursor.getInt(3), cursor.isNull(4) ? -1 : cursor.getLong(4)));
                        }
                        Bundle extras = cursor.getExtras();
                        providerLoading = extras != null && extras.getBoolean(DocumentsContract.EXTRA_LOADING, false);
                    }
                    Collections.sort(result, Comparator.comparing((Entry e) -> !e.directory)
                            .thenComparing(e -> e.name, String.CASE_INSENSITIVE_ORDER));
                } catch (OperationCanceledException ex) {
                    if (cancellation.isCanceled()) return;
                    error = "The provider canceled this request. Refresh to try again.";
                }
                catch (Exception ex) { error = explain(ex); }
                final int finalFlags = flags; final String finalName = name, finalError = error;
                final boolean stillLoading = providerLoading;
                main.post(() -> {
                    if (closed || version != generation) return;
                    loading = false; entries.clear();
                    if (finalError == null) {
                        entries.addAll(result); folderFlags = finalFlags;
                        if (!path.isEmpty()) path.set(path.size() - 1, new Folder(folder, finalName));
                        message = (operationMessage.isEmpty() ? "" : operationMessage + "\n") + grantWarning
                                + (stillLoading ? "Provider is still loading. Refresh to see more items. " : "")
                                + (entries.isEmpty() ? stillLoading ? "" : "Folder is empty." : entries.size()
                                + " items. D-pad: select; Centre: open. Use Actions for the selected item.");
                    } else { folderFlags = 0; message = (operationMessage.isEmpty() ? "" : operationMessage + "\n") + finalError; }
                    operationMessage = "";
                    notifyUi();
                });
            });
        }

        void mutate(DocumentWork operation) {
            if (closed || loading || mutating) return;
            mutating = true; notifyUi();
            worker.execute(() -> {
                String result;
                try { result = operation.run(resolver); }
                catch (Exception ex) { result = explain(ex); }
                final String finalResult = result;
                main.post(() -> {
                    mutating = false;
                    if (closed) return;
                    message = finalResult; operationMessage = finalResult;
                    if (owner != null) owner.toast(finalResult);
                    // Refresh even on failure: providers may have completed part of an operation.
                    load();
                });
            });
        }

        void paste(Clipboard clip, Uri folder, String name) {
            if (closed || loading || mutating || clipboard != clip
                    || (folderFlags & Document.FLAG_DIR_SUPPORTS_CREATE) == 0) return;
            Transfer job = new Transfer();
            transfer = job;
            mutate(ignored -> {
                String result = copyFile(clip, folder, name, job);
                main.post(() -> {
                    lastTransferResult = result;
                    // A Cut must be selected afresh after any attempt, including a partial copy.
                    if (clip.cut && clipboard == clip) clipboard = null;
                    transfer = null;
                });
                return result;
            });
        }

        private DocumentInfo documentInfo(Uri uri) throws IOException {
            try (Cursor cursor = resolver.query(uri, new String[]{Document.COLUMN_DISPLAY_NAME,
                    Document.COLUMN_MIME_TYPE, Document.COLUMN_FLAGS, Document.COLUMN_SIZE,
                    Document.COLUMN_LAST_MODIFIED}, null, null, null)) {
                if (cursor == null || !cursor.moveToFirst()) throw new FileNotFoundException();
                return new DocumentInfo(cursor.isNull(0) ? "Unnamed document" : cursor.getString(0),
                        cursor.getString(1), cursor.getInt(2), cursor.isNull(3) ? -1 : cursor.getLong(3),
                        cursor.isNull(4) ? -1 : cursor.getLong(4));
            }
        }

        private static boolean sameDocument(Uri a, Uri b) {
            return a.getAuthority().equals(b.getAuthority())
                    && DocumentsContract.getDocumentId(a).equals(DocumentsContract.getDocumentId(b));
        }

        private Set<String> destinationIds(Uri folder, String name, Transfer job) throws IOException {
            Set<String> ids = new HashSet<>();
            Uri children = DocumentsContract.buildChildDocumentsUriUsingTree(folder, DocumentsContract.getDocumentId(folder));
            try (Cursor cursor = resolver.query(children,
                    new String[]{Document.COLUMN_DOCUMENT_ID, Document.COLUMN_DISPLAY_NAME}, null, null, null)) {
                if (cursor == null) throw new IOException("Cannot check destination names. Refresh and retry.");
                while (cursor.moveToNext()) {
                    job.check();
                    if (cursor.isNull(0)) throw new IOException("Provider returned an incomplete destination listing.");
                    ids.add(cursor.getString(0));
                    if (name.equalsIgnoreCase(cursor.getString(1)))
                        throw new IOException("That name already exists. Paste again using a different name.");
                }
                Bundle extras = cursor.getExtras();
                if (extras != null && (extras.getBoolean(DocumentsContract.EXTRA_LOADING, false)
                        || extras.getString(DocumentsContract.EXTRA_ERROR) != null))
                    throw new IOException("Destination listing is incomplete. Refresh and retry before pasting.");
            }
            return ids;
        }

        private void transferProgress(Transfer job) {
            main.post(() -> {
                if (!closed && transfer == job && owner != null) owner.updateStatus();
            });
        }

        private String copyFile(Clipboard clip, Uri folder, String requestedName, Transfer job) {
            Uri created = null;
            String destinationName = requestedName;
            boolean creationAttempted = false, completed = false;
            try {
                job.check();
                DocumentInfo source = documentInfo(clip.source.uri);
                if (!source.regular()) throw new IOException("Only complete, nonvirtual regular files can be copied.");
                if (clip.cut && (source.flags & Document.FLAG_SUPPORTS_DELETE) == 0)
                    throw new IOException("The provider no longer supports deleting this source. Use Copy instead.");
                DocumentInfo parent = documentInfo(folder);
                if (!Document.MIME_TYPE_DIR.equals(parent.mime) || (parent.flags & Document.FLAG_DIR_SUPPORTS_CREATE) == 0)
                    throw new IOException("This destination does not support creating documents.");
                Set<String> existing = destinationIds(folder, requestedName, job);
                MessageDigest writtenDigest = MessageDigest.getInstance("SHA-256");
                job.size = source.size;
                job.check();
                // Open the source before creating anything. Both descriptors and streams must close
                // successfully before completed becomes true; read/flush/close failures retain source.
                try (ParcelFileDescriptor inputFd = resolver.openFileDescriptor(clip.source.uri, "r");
                     InputStream input = inputFd == null ? null : new ParcelFileDescriptor.AutoCloseInputStream(inputFd)) {
                    if (input == null) throw new IOException("Provider returned no source stream.");
                    job.check();
                    creationAttempted = true;
                    created = DocumentsContract.createDocument(resolver, folder, source.mime, requestedName);
                    if (created == null) throw new IOException("Provider did not confirm document creation.");
                    // Never open a known existing document for writing, even if a broken provider
                    // returns one from createDocument. IDs are compared across tree URI aliases.
                    if (sameDocument(created, clip.source.uri) || !folder.getAuthority().equals(created.getAuthority())
                            || existing.contains(DocumentsContract.getDocumentId(created)))
                        throw new IOException("Provider did not return a new destination. Nothing was written.");
                    DocumentInfo destination = documentInfo(created);
                    destinationName = destination.name;
                    if (!destination.regular() || (destination.flags & Document.FLAG_SUPPORTS_WRITE) == 0)
                        throw new IOException("Created destination does not support regular file writing.");
                    job.check();
                    job.phase = "Copying “" + destinationName + "”…";
                    transferProgress(job);
                    try (ParcelFileDescriptor outputFd = resolver.openFileDescriptor(created, "w");
                         OutputStream output = outputFd == null ? null : new ParcelFileDescriptor.AutoCloseOutputStream(outputFd)) {
                        if (output == null) throw new IOException("Provider returned no destination stream.");
                        byte[] buffer = new byte[64 * 1024];
                        long lastUpdate = 0;
                        int count;
                        while (true) {
                            job.check();
                            count = input.read(buffer);
                            if (count < 0) break;
                            job.check();
                            if (source.size >= 0 && count > source.size - job.bytes)
                                throw new IOException("Source grew beyond its reported size during transfer.");
                            output.write(buffer, 0, count);
                            writtenDigest.update(buffer, 0, count);
                            job.bytes += count;
                            long now = SystemClock.elapsedRealtime();
                            if (now - lastUpdate >= 250) { transferProgress(job); lastUpdate = now; }
                        }
                        job.check();
                        if (source.size >= 0 && job.bytes != source.size)
                            throw new IOException("Source size changed or the provider returned incomplete data.");
                        output.flush();
                        inputFd.checkError(); outputFd.checkError();
                        job.phase = "Closing destination…"; transferProgress(job);
                    }
                }
                completed = true;
                String copied = "Copy completed: “" + destinationName + "” (" + job.bytes + " bytes). ";
                if (!clip.cut) return copied + "Source kept.";
                if (job.cancelled) return copied + "Cut cancelled; source kept.";
                job.phase = "Checking before source deletion…"; transferProgress(job);
                DocumentInfo destination = documentInfo(created);
                if (!destination.regular() || (destination.size >= 0 && destination.size != job.bytes))
                    return copied + "Source kept: provider has not confirmed the destination size/state. Inspect both files.";
                // A provider can accept writes without preserving their bytes. Read the closed
                // destination back before allowing Cut to remove the original.
                job.phase = "Verifying destination bytes…"; transferProgress(job);
                MessageDigest readDigest = MessageDigest.getInstance("SHA-256");
                long verifiedBytes = 0;
                try (ParcelFileDescriptor verifyFd = resolver.openFileDescriptor(created, "r");
                     InputStream verify = verifyFd == null ? null : new ParcelFileDescriptor.AutoCloseInputStream(verifyFd)) {
                    if (verify == null) throw new IOException("Cannot read the destination to verify it.");
                    byte[] buffer = new byte[64 * 1024];
                    int count;
                    while ((count = verify.read(buffer)) != -1) {
                        job.check();
                        if (count > job.bytes - verifiedBytes) throw new IOException("Destination contains unexpected extra bytes.");
                        readDigest.update(buffer, 0, count); verifiedBytes += count;
                    }
                    verifyFd.checkError();
                }
                if (verifiedBytes != job.bytes || !MessageDigest.isEqual(writtenDigest.digest(), readDigest.digest()))
                    return copied + "Source kept: destination byte verification failed. Inspect both files.";
                DocumentInfo after = documentInfo(clip.source.uri);
                if (!source.sameVersion(after) || (after.flags & Document.FLAG_SUPPORTS_DELETE) == 0)
                    return copied + "Source kept: its metadata or delete capability changed during transfer.";
                if (source.size < 0 || source.modified <= 0)
                    return copied + "Source kept: provider cannot verify the source size/modification time. Delete it manually after inspection.";
                // Atomically stop accepting cancellation before the irreversible provider call.
                if (!job.beginDelete()) return copied + "Cut cancelled; source kept.";
                job.phase = "Removing original…"; transferProgress(job);
                if (!DocumentsContract.deleteDocument(resolver, clip.source.uri))
                    return copied + "Source deletion was not confirmed. Inspect the source before retrying.";
                return "Moved to “" + destinationName + "” (" + job.bytes + " bytes); source deleted.";
            } catch (Exception ex) {
                String reason = ex instanceof OperationCanceledException ? "Transfer cancelled." : explain(ex);
                if (job.deletionStarted)
                    return "Copy completed: “" + destinationName + "”. Source deletion was not confirmed; inspect both locations. " + reason;
                if (completed)
                    return "Copy completed: “" + destinationName + "”. Source kept; final verification failed. " + reason;
                return "Source untouched. " + (created != null ? "Destination “" + destinationName
                        + "” may be incomplete; inspect or delete it before retrying. " : creationAttempted
                        ? "Provider may have created a destination; inspect the folder before retrying. " : "No destination created. ") + reason;
            }
        }

        static String explain(Exception ex) {
            if (ex instanceof SecurityException) return "Folder access was denied or revoked. Choose the folder again.";
            if (ex instanceof FileNotFoundException) return "Document or provider is unavailable. Refresh, go up, or choose another folder.";
            if (ex instanceof IllegalArgumentException || ex instanceof UnsupportedOperationException)
                return "This provider does not support the requested operation. Try the system file picker.";
            if (ex instanceof IOException && ex.getMessage() != null) return ex.getMessage();
            return "The document provider could not complete this request. Refresh or choose another folder.";
        }

        void close() {
            closed = true; generation++;
            if (queryCancellation != null) queryCancellation.cancel();
            // Let an already submitted write finish exactly once; no Activity is kept alive.
            worker.shutdown();
            pickerWorker.shutdown();
        }
    }
}
