package dev.k770.nativeui;

import java.nio.charset.StandardCharsets;
import java.text.Normalizer;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.Locale;
import java.util.Set;
import java.util.UUID;
import java.util.zip.CRC32;

/** Bounded, single-value format for launcher folders. No app labels or package lookups. */
final class AppFolderStore {
    static final int MAX_NAME = 24, MAX_FOLDERS = 32, MAX_MEMBERS = 256;
    private static final int MAX_STORE = 65536;
    final ArrayList<Folder> folders = new ArrayList<>();

    static final class Folder {
        final String id;
        String name;
        final Set<String> members = new LinkedHashSet<>();

        Folder(String id, String name) {
            this.id = id;
            this.name = name;
        }
    }

    Folder find(String id) {
        for (Folder folder : folders) if (folder.id.equals(id)) return folder;
        return null;
    }

    Folder create(String name) {
        String id;
        do {
            id = UUID.randomUUID().toString();
        } while (find(id) != null);
        Folder folder = new Folder(id, name);
        folders.add(folder);
        return folder;
    }

    private static String folded(String name) {
        return Normalizer.normalize(name, Normalizer.Form.NFKC).toLowerCase(Locale.ROOT);
    }

    String nameError(String name, Folder except) {
        if (name.isEmpty() || name.length() > MAX_NAME || !plain(name) || !name.equals(name.trim()))
            return "Enter a folder name.";
        String key = folded(name).trim();
        if (key.isEmpty()) return "Enter a folder name.";
        if (key.equals("all apps") || key.equals("new folder")) return "Choose another name.";
        for (Folder folder : folders)
            if (folder != except && folded(folder.name).trim().equals(key)) return "Name already in use.";
        return "";
    }

    // Reject invalid XML characters, field separators and broken UTF-16 before applying preferences.
    static boolean plain(String value) {
        for (int i = 0; i < value.length();) {
            int cp = value.codePointAt(i);
            if (Character.isISOControl(cp) || cp == 0x2028 || cp == 0x2029 || cp == 0xfffe
                    || cp == 0xffff || Character.getType(cp) == Character.SURROGATE
                    || Character.getType(cp) == Character.FORMAT) return false;
            i += Character.charCount(cp);
        }
        return true;
    }

    static boolean component(String id) {
        if (id == null || id.length() > 512 || !plain(id)) return false;
        int slash = id.indexOf('/');
        if (slash < 1 || slash == id.length() - 1 || id.lastIndexOf('/') != slash) return false;
        for (int i = 0; i < id.length(); i++)
            if (Character.isWhitespace(id.charAt(i)) || Character.isSpaceChar(id.charAt(i))) return false;
        return true;
    }

    private static String header(String rows) {
        CRC32 crc = new CRC32();
        crc.update(rows.getBytes(StandardCharsets.UTF_8));
        return "v1:" + Long.toHexString(crc.getValue());
    }

    // One tab-separated row per folder. A truncated store must never become a valid shorter list.
    String encode() {
        StringBuilder rows = new StringBuilder();
        for (Folder folder : folders) {
            rows.append('\n').append(folder.id).append('\t').append(folder.name);
            for (String id : folder.members) rows.append('\t').append(id);
        }
        if (rows.length() > MAX_STORE) return null;
        String body = rows.toString();
        String value = header(body) + body;
        return value.length() <= MAX_STORE ? value : null;
    }

    /** Missing key means first use. Any unrecognised value returns null and remains read-only. */
    static AppFolderStore decode(String value) {
        AppFolderStore store = new AppFolderStore();
        if (value == null) return store;
        if (value.length() > MAX_STORE) return null;
        int first = value.indexOf('\n');
        String body = first < 0 ? "" : value.substring(first);
        if (!value.equals(header(body) + body)) return null;
        String[] rows = value.split("\n", MAX_FOLDERS + 2);
        if (rows.length > MAX_FOLDERS + 1) return null;
        for (int i = 1; i < rows.length; i++) {
            String[] fields = rows[i].split("\t", MAX_MEMBERS + 3);
            if (fields.length < 2 || fields.length > MAX_MEMBERS + 2
                    || !fields[0].matches("[0-9a-f]{8}(-[0-9a-f]{4}){3}-[0-9a-f]{12}")
                    || store.find(fields[0]) != null || !store.nameError(fields[1], null).isEmpty()) return null;
            Folder folder = new Folder(fields[0], fields[1]);
            for (int j = 2; j < fields.length; j++)
                if (!component(fields[j]) || !folder.members.add(fields[j])) return null;
            store.folders.add(folder);
        }
        return store;
    }
}
