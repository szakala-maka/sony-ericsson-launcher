package dev.k770.nativeui.messages;

import android.graphics.Canvas;
import android.os.Bundle;
import android.os.Handler;
import android.os.Looper;
import dev.k770.nativeui.SonyEditor;
import dev.k770.nativeui.SonyUi;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;
import java.util.concurrent.*;
import static dev.k770.nativeui.SonyApp.*;

/** A search belongs to one open mailbox or thread. No second provider query or disk index. */
final class MailFinder {
    private static final ThreadPoolExecutor WORKER = new ThreadPoolExecutor(0, 1, 15, TimeUnit.SECONDS,
            new LinkedBlockingQueue<>(), r -> new Thread(r, "Sony SMS search"));
    private final SonyUi ui;
    private final MessageListView list;
    private final Handler main = new Handler(Looper.getMainLooper());
    private final SonyEditor query = new SonyEditor();
    private boolean letters, failed;
    private Future<?> job;
    private int generation, position, presented = -1;
    private final List<Snapshot> hits = new ArrayList<>();
    private final List<String> names = new ArrayList<>(), previews = new ArrayList<>();
    private int[] icons = new int[0];

    // Neither a row index nor an Android SMS ID alone identifies the reviewed content.
    static final class Snapshot {
        final long id, thread, date;
        final int type;
        final String address, body;
        Snapshot(MessageRepository.Message row) {
            id = row.id;
            thread = row.thread;
            date = row.date;
            type = row.type;
            address = row.address;
            body = row.body;
        }
        boolean matches(MessageRepository.Message row) {
            return row != null && id == row.id && thread == row.thread && date == row.date
                    && type == row.type && Objects.equals(address, row.address) && Objects.equals(body, row.body);
        }
    }

    MailFinder(SonyUi ui, MessageListView list) {
        this.ui = ui;
        this.list = list;
        query.maximum = 64;
    }

    private String label(String key) { return MailActionLabels.text(ui, key); }

    void reset() {
        cancel();
        query.set("");
        letters = false;
    }

    void cancel() {
        generation++;
        if (job != null) {
            job.cancel(true);
            WORKER.purge();
            job = null;
        }
        hits.clear();
        names.clear();
        previews.clear();
        failed = false;
        position = 0;
        presented = -1;
    }

    void save(Bundle state) {
        state.putString("find", query.text);
        state.putBoolean("find_letters", letters);
        state.putInt("hits", job == null ? hits.size() : -1);
    }

    void restore(Bundle state) {
        String text = state.getString("find", "");
        query.set(text.length() <= query.maximum ? text : "");
        letters = state.getBoolean("find_letters");
    }

    boolean ready() { return !query.text.trim().isEmpty(); }

    void edit(int key, int unicode, int repeat) {
        if (unicode == '*') {
            if (repeat == 0) {
                letters = !letters;
                query.commit();
            }
        } else if (unicode == '#') {
            if (repeat == 0) query.insertText(" ");
        } else if (!letters && unicode >= '0' && unicode <= '9') {
            if (repeat == 0) query.insertText(String.valueOf((char) unicode));
        } else {
            query.key(key, unicode, repeat);
        }
    }

    void drawInput(Canvas c, String scope) throws IOException {
        ui.smallEditor(c, scope, label("Find"), query, ready() ? label("Find") : "", label("Cancel"));
        int ink = ui.artwork.color("Input_text");
        ui.text(c, letters ? "abc" : "123", 18, 102, 21, ink);
        ui.text(c, letters ? "*  123" : "*  abc", 150, 102, 19, ink);
    }

    void search(List<MessageRepository.Message> rows, long keep) {
        cancel();
        query.commit();
        String term = query.text.trim();
        int request = generation;
        List<Snapshot> source = new ArrayList<>();
        List<Integer> envelopes = new ArrayList<>();
        for (MessageRepository.Message row : rows) {
            if (source.size() >= 1000) break;
            source.add(new Snapshot(row));
            envelopes.add(list.icon(row.type, row.read, row.saved));
        }
        job = WORKER.submit(() -> {
            ArrayList<Integer> indices = new ArrayList<>();
            ArrayList<String> snippets = new ArrayList<>();
            try {
                for (int i = 0; i < source.size(); i++) {
                    if (Thread.currentThread().isInterrupted()) return;
                    Snapshot row = source.get(i);
                    String text = MailSearch.match(term, row.address, row.body);
                    if (text != null) {
                        indices.add(i);
                        snippets.add(text);
                    }
                }
            } catch (RuntimeException error) {
                main.post(() -> {
                    if (request != generation) return;
                    job = null;
                    failed = true;
                    ui.invalidate();
                });
                return;
            }
            main.post(() -> {
                if (request != generation) return;
                job = null;
                icons = new int[indices.size()];
                String empty = label("Message");
                for (int i = 0; i < indices.size(); i++) {
                    int index = indices.get(i);
                    Snapshot row = source.get(index);
                    if (row.id == keep) position = i;
                    hits.add(row);
                    String address = row.address;
                    if (address != null && address.length() > 256) address = address.substring(0, 256);
                    names.add(address == null || address.isEmpty() ? empty : address.replace('\n', ' ').replace('\r', ' '));
                    previews.add(snippets.get(i));
                    icons[i] = envelopes.get(index);
                }
                ui.invalidate();
            });
        });
    }

    void drawResults(Canvas c) throws IOException {
        String title = label("Results");
        if (job != null || hits.isEmpty()) {
            String status = job != null ? label("Please wait") : failed ? "Search unavailable" : label("No matches");
            ui.message(c, title, status, 0, "", label("Edit"));
            return;
        }
        list.draw(c, title + " (" + hits.size() + ")", names, previews, icons, position, label("Open"), label("Edit"));
        presented = position;
    }

    long selected() { return hits.isEmpty() ? Long.MIN_VALUE : hits.get(position).id; }

    void move(int delta) {
        if (hits.isEmpty()) return;
        position = Math.floorMod(position + delta, hits.size());
        presented = -1;
    }

    Snapshot open(int delta) {
        int next = position + delta;
        if (next < 0 || next >= hits.size() || delta == 0 && position != presented) return null;
        position = next;
        presented = -1;
        return hits.get(next);
    }
}
