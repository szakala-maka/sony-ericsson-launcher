package dev.k770.nativeui.messages;

import java.util.List;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

final class MessageRepository {
    static final ExecutorService IO = Executors.newSingleThreadExecutor();
    static int reads;

    MessageRepository(Object activity) {}
    List<MessageContacts.Contact> contacts() {
        reads++;
        MessageContacts.Builder rows = new MessageContacts.Builder();
        rows.add(1, 1, "Test", "+1 (202) 555-0100");
        return rows.build();
    }
}
