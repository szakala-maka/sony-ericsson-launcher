package dev.k770.nativeui.phone;

import android.content.Context;
import android.content.SharedPreferences;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.DataInputStream;
import java.io.DataOutputStream;
import java.io.IOException;
import java.util.ArrayList;
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/** Private ordered groups. The persistence boundary never receives contact rows. */
final class GroupStore {
    private static final String KEY = "groups.v1";
    private final SharedPreferences prefs;

    static final class Group {
        String name;
        // A lookup key survives aggregation. The ID is only a hint, never a fallback
        // for a changed or missing key.
        final Map<String, Long> members = new LinkedHashMap<>();

        Group(String name) { this.name = name; }
    }

    GroupStore(Context context) {
        prefs = context.getSharedPreferences("phone_contact_groups", Context.MODE_PRIVATE);
    }

    List<Group> read() throws IOException {
        List<Group> groups = new ArrayList<>();
        try {
            String encoded = prefs.getString(KEY, null);
            if (encoded == null) return groups;
            DataInputStream in = new DataInputStream(new ByteArrayInputStream(Base64.getDecoder().decode(encoded)));
            int count = in.readInt();
            if (count < 0) throw new IOException();
            for (int i = 0; i < count; i++) {
                Group group = new Group(in.readUTF());
                int size = in.readInt();
                if (group.name.trim().isEmpty() || size < 0) throw new IOException();
                for (int j = 0; j < size; j++) {
                    String lookup = in.readUTF();
                    long id = in.readLong();
                    if (lookup.isEmpty() || id <= 0 || group.members.put(lookup, id) != null)
                        throw new IOException();
                }
                groups.add(group);
            }
            if (in.read() != -1) throw new IOException();
            return groups;
        } catch (IllegalArgumentException | ClassCastException malformed) {
            throw new IOException(malformed);
        }
    }

    void write(List<Group> groups) throws IOException {
        if (groups.isEmpty()) {
            prefs.edit().remove(KEY).apply();
            return;
        }
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        DataOutputStream out = new DataOutputStream(bytes);
        out.writeInt(groups.size());
        for (Group group : groups) {
            out.writeUTF(group.name);
            out.writeInt(group.members.size());
            for (Map.Entry<String, Long> member : group.members.entrySet()) {
                out.writeUTF(member.getKey());
                out.writeLong(member.getValue());
            }
        }
        prefs.edit().putString(KEY, Base64.getEncoder().encodeToString(bytes.toByteArray())).apply();
    }
}
