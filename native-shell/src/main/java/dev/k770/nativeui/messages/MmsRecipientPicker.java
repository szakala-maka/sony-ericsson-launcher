package dev.k770.nativeui.messages;

import android.graphics.Canvas;
import android.os.Handler;
import android.os.Looper;
import dev.k770.nativeui.SonyUi;
import dev.k770.nativeui.mms.MmsMessage;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;

import static dev.k770.nativeui.SonyApp.*;

/** Read-only recipient selection for picture and voice message editors. */
public final class MmsRecipientPicker {
    public interface Host {
        void selected(String number);
        void cancel();
    }

    /** Test source, called synchronously on the reader thread with a fresh row sink. */
    public interface Source { void read(Rows rows); }
    public interface Rows { void add(long contactId, long dataId, String name, String number); }

    private enum Page { CLOSED, PAUSED, ACCESS, LOADING, PROBLEM, CONTACTS, NUMBERS, DESTROYED }

    private final SonyUi ui;
    private final Host host;
    private final Source source;
    private final Handler main = new Handler(Looper.getMainLooper());
    private FutureTask<List<MessageContacts.Contact>> pending;
    private Page page = Page.CLOSED;
    private List<MessageContacts.Contact> contacts = Collections.emptyList();
    private List<MessageContacts.Contact> matches = Collections.emptyList();
    private List<String> labels = Collections.emptyList();
    private String query = "";
    private int contactIndex, numberIndex;
    private boolean presented, requested;

    public MmsRecipientPicker(SonyUi ui, Host host) {
        this(ui, host, null);
    }

    /** A supplied synthetic source never touches the contacts provider or requests permission. */
    public MmsRecipientPicker(SonyUi ui, Host host, Source source) {
        this.ui = ui;
        this.host = host;
        this.source = source;
    }

    public void open() {
        if (page != Page.DESTROYED) load();
    }

    private boolean readable() {
        return source != null || SmsAccess.canReadContacts(ui.activity);
    }

    private List<MessageContacts.Contact> read() {
        List<MessageContacts.Contact> all;
        if (source == null) {
            all = new MessageRepository(ui.activity).contacts();
        } else {
            MessageContacts.Builder rows = new MessageContacts.Builder();
            source.read(rows::add);
            all = rows.build();
        }
        // The shared SMS reader normalizes formatting but accepts longer numbers than MMS.
        List<MessageContacts.Contact> valid = new ArrayList<>();
        for (MessageContacts.Contact contact : all) {
            List<MessageContacts.Number> numbers = new ArrayList<>();
            for (MessageContacts.Number number : contact.numbers) {
                if (MmsMessage.recipient(number.value)) numbers.add(number);
            }
            if (!numbers.isEmpty()) valid.add(new MessageContacts.Contact(contact.id, contact.name, numbers));
        }
        return valid;
    }

    private void load() {
        reset(readable() ? Page.LOADING : Page.ACCESS);
        if (page == Page.LOADING) {
            pending = new FutureTask<List<MessageContacts.Contact>>(this::read) {
                @Override protected void done() {
                    // Queue only a wake-up. A cancelled or replaced task cannot publish its rows.
                    if (!isCancelled()) main.post(MmsRecipientPicker.this::finishLoad);
                }
            };
            MessageRepository.IO.execute(pending);
        }
        ui.invalidate();
    }

    private void finishLoad() {
        if (pending == null || !pending.isDone()) return;
        FutureTask<List<MessageContacts.Contact>> task = pending;
        pending = null;
        if (!readable()) {
            reset(Page.ACCESS);
        } else {
            try {
                contacts = task.get();
                filter();
            } catch (ExecutionException unavailable) {
                reset(Page.PROBLEM);
            } catch (InterruptedException interrupted) {
                Thread.currentThread().interrupt();
                reset(Page.PROBLEM);
            }
        }
        ui.invalidate();
    }

    private void filter() {
        matches = MessageContacts.filter(contacts, query);
        contactIndex = 0;
        showContacts();
    }

    private void showContacts() {
        page = Page.CONTACTS;
        presented = false;
        labels = new ArrayList<>(matches.size());
        for (MessageContacts.Contact contact : matches) {
            labels.add(contact.name.isEmpty() ? contact.numbers.get(0).value : contact.name);
        }
    }

    private String t(String text) {
        try { return ui.text(text); }
        catch (IOException missing) { return text; }
    }

    private boolean active() {
        return page != Page.CLOSED && page != Page.PAUSED && page != Page.DESTROYED;
    }

    private boolean lostAccess() {
        return (page == Page.LOADING || page == Page.CONTACTS || page == Page.NUMBERS) && !readable();
    }

    public void draw(Canvas c) throws IOException {
        if (!active()) return;
        if (lostAccess()) reset(Page.ACCESS);
        String title = t("Contacts look-up"), back = t("Back");
        switch (page) {
            case ACCESS:
                ui.message(c, title, "Allow access to contacts to choose a phone number.", 0,
                        requested ? "" : t("Allow"), back);
                break;
            case LOADING:
                ui.message(c, title, t("Loading..."), 0, "", back);
                break;
            case PROBLEM:
                ui.message(c, title, t("Contacts unavailable"), 0, t("Retry"), back);
                break;
            case CONTACTS:
                if (!query.isEmpty()) title = query;
                if (labels.isEmpty()) {
                    ui.message(c, title, query.isEmpty() ? t("No contacts") : t("No match"), 0,
                            query.isEmpty() ? t("Refresh") : t("Clear"), back);
                } else {
                    ui.list(c, title, labels, contactIndex, t("Select"), back);
                }
                break;
            case NUMBERS:
                String name = matches.get(contactIndex).name;
                ui.list(c, name.isEmpty() ? t("Contacts") : name, labels, numberIndex, t("Select"), back);
                break;
        }
        presented = true;
    }

    public boolean key(int key, int unicode, int repeat) {
        if (!active()) return false;
        boolean select = (key == SELECT || key == LSK) && repeat == 0 && presented;
        if (key == BACK || key == RSK || key == END) {
            if (page == Page.NUMBERS) showContacts();
            else {
                close();
                host.cancel();
                return true;
            }
        } else if (page == Page.ACCESS) {
            if (readable()) load();
            else if (select && !requested) {
                requested = true;
                try { SmsAccess.requestContacts(ui.activity); }
                catch (RuntimeException unavailable) { reset(Page.PROBLEM); }
            }
        } else if (lostAccess()) {
            reset(Page.ACCESS);
        } else if (page == Page.PROBLEM) {
            if (select) load();
        } else if (page == Page.NUMBERS || page == Page.CONTACTS) {
            if ((key == UP || key == DOWN) && !labels.isEmpty()) {
                int size = labels.size(), step = key == UP ? size - 1 : 1;
                if (page == Page.NUMBERS) numberIndex = (numberIndex + step) % size;
                else contactIndex = (contactIndex + step) % size;
                presented = false;
            } else if (select) {
                if (!labels.isEmpty()) choose();
                else if (query.isEmpty()) load();
                else { query = ""; filter(); }
            } else if (page == Page.CONTACTS) {
                if (key == CLEAR && !query.isEmpty()) {
                    query = query.substring(0, query.offsetByCodePoints(query.length(), -1));
                    filter();
                } else if (repeat == 0 && Character.isLetterOrDigit(unicode) && query.length() < 64) {
                    query += new String(Character.toChars(unicode));
                    filter();
                }
            }
        }
        ui.invalidate();
        return true;
    }

    private void choose() {
        List<MessageContacts.Number> numbers = matches.get(contactIndex).numbers;
        if (page == Page.CONTACTS && numbers.size() > 1) {
            labels = new ArrayList<>(numbers.size());
            for (MessageContacts.Number number : numbers) labels.add(number.value);
            numberIndex = 0;
            page = Page.NUMBERS;
            presented = false;
            return;
        }
        String number = numbers.get(page == Page.NUMBERS ? numberIndex : 0).value;
        close();
        host.selected(number);
    }

    private void reset(Page target) {
        if (pending != null) pending.cancel(true);
        pending = null;
        contacts = matches = Collections.emptyList();
        labels = Collections.emptyList();
        query = "";
        contactIndex = numberIndex = 0;
        presented = requested = false;
        page = target;
    }

    public void pause() {
        if (active()) reset(Page.PAUSED);
    }

    public void resume() {
        if (page == Page.PAUSED || (page == Page.ACCESS && readable())) load();
    }

    public void close() {
        if (page != Page.DESTROYED) reset(Page.CLOSED);
    }

    public void destroy() {
        reset(Page.DESTROYED);
    }
}
