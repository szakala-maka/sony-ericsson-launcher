package dev.k770.nativeui.media;

import android.content.SharedPreferences;

import java.util.HashMap;
import java.util.Map;

import static dev.k770.nativeui.media.RadioChannels.*;

public final class RadioChannelsTest {
    public static void main(String[] args) {
        frequencies();
        edits();
        names();
        capacity();
        malformedPreferences();
        System.out.println("PASS RadioChannels (3,201 frequencies, edits, names, capacity, malformed data)");
    }

    private static void frequencies() {
        assert parse("760") == 7600 && parse("76,00") == 7600;
        assert parse("875") == 8750 && parse("8750") == 8750 && parse("87.5") == 8750;
        assert parse("1017") == 10170 && parse("10170") == 10170;
        assert parse("101,75") == 10175 && parse("101.75") == 10175;
        assert parse("1080") == 10800 && parse("10800") == 10800;
        assert format(7600).equals("76.0") && format(10800).equals("108.0");
        assert format(10170).equals("101.7") && format(10175).equals("101.75");
        assert format(8005).equals("80.05") && digits(8005).equals("8005");
        assert digits(8750).equals("875") && digits(10170).equals("1017");
        for (int f = 7600; f <= 10800; f++) {
            assert parse(format(f)) == f : f;
            assert parse(format(f).replace('.', ',')) == f : f;
            assert parse(digits(f)) == f : f;
            assert parse(Integer.toString(f)) == f : f;
        }
        for (String bad : new String[]{null, "", "76", "108", "759", "7599", "75.99", "108.01",
                "1081", "10801", "0875", "087.5", "07600", "87.", "87,500", "87.5.0", "87.,5",
                "8.75", "875.0", "1017,5", " 875", "875 ", "+875", "-875", "8e2", "８７５",
                "٨٧٥", "87\n5", "87.5 MHz", "2147483648", "999999"}) {
            assert parse(bad) == -1 : bad;
        }
        for (int bad : new int[]{Integer.MIN_VALUE, -1, 0, 7599, 10801, Integer.MAX_VALUE}) {
            assert format(bad).isEmpty() && digits(bad).isEmpty();
        }
    }

    private static void edits() {
        Memory prefs = new Memory();
        prefs.edit().putString("radio.app", "chosen").putInt("volume", 5).apply();
        Map<String, Object> initial = new HashMap<>(prefs.data);
        RadioChannels a = new RadioChannels(prefs);
        RadioChannels b = new RadioChannels(prefs);
        assert SIZE == 20 && a.count() == 0 && a.find(0) == -1;
        for (int i : new int[]{-1, SIZE}) {
            assert a.frequency(i) == 0 && a.name(i).isEmpty();
            assert !a.put(i, 0, "", 8750, "Outside") && !a.delete(i, 0, "");
        }
        assert !a.put(0, 0, "", 7599, "") && !a.put(0, 0, "", 10801, "");
        assert !a.delete(0, 0, "") && !a.put(0, 0, null, 8750, "");
        assert a.put(0, 0, "", 8750, "One");
        assert b.find(8750) == 0 && b.frequency(0) == 8750 && b.name(0).equals("One");
        assert !b.put(0, 0, "", 9000, "Stale add");
        assert !b.put(19, 0, "", 8750, "Duplicate");
        assert b.put(19, 0, "", 10800, "");
        assert !a.put(0, 8750, "One", 10800, "Duplicate edit");
        assert a.put(0, 8750, "One", 8750, "Two");
        assert !b.put(0, 8750, "One", 9000, "Stale name");
        assert !b.delete(0, 8750, "One");
        assert b.put(0, 8750, "Two", 7600, "Two");
        assert !a.put(0, 8750, "Two", 9000, "Stale frequency");
        assert !a.delete(0, 8750, "Two");
        assert a.count() == 2 && a.find(8750) == -1 && a.find(7600) == 0;
        assert a.delete(0, 7600, "Two");
        assert !b.put(0, 7600, "Two", 7601, "Stale edit after delete");
        assert b.frequency(0) == 0 && b.name(0).isEmpty() && b.find(10800) == 19;
        assert b.delete(19, 10800, "") && a.count() == 0;
        assert prefs.data.equals(initial);
    }

    private static void names() {
        RadioChannels book = new RadioChannels(new Memory());
        String limit = "123456789012345678901234567890📻";
        assert limit.length() == 32 && book.put(1, 0, "", 8000, limit);
        for (String bad : new String[]{null, limit + "a", "a\nb", "a\t", "\0", "\u007f", "\u0085",
                "\ud800", "\udfff"}) {
            assert !book.put(1, 8000, limit, 8500, bad);
            assert book.frequency(1) == 8000 && book.name(1).equals(limit);
        }
        assert book.put(1, 8000, limit, 8000, " 東京 FM ");
        assert book.name(1).equals(" 東京 FM ");
        assert book.put(1, 8000, " 東京 FM ", 8000, "") && book.name(1).isEmpty();
    }

    private static void capacity() {
        RadioChannels book = new RadioChannels(new Memory());
        for (int i = 0; i < SIZE; i++) assert book.put(i, 0, "", 7600 + i, "FM");
        assert book.count() == SIZE;
        assert book.delete(8, 7608, "FM") && book.count() == SIZE - 1;
        assert book.put(8, 0, "", 9050, "New") && book.count() == SIZE;
        for (int i = 0; i < SIZE; i++) assert book.find(i == 8 ? 9050 : 7600 + i) == i;
    }

    private static void malformedPreferences() {
        Memory prefs = new Memory();
        RadioChannels book = new RadioChannels(prefs);
        assert book.put(0, 0, "", 7600, "Station");
        prefs.data.replaceAll((key, value) -> value instanceof String ? 42 : value);
        assert book.name(0).isEmpty() && !book.delete(0, 7600, "");
        prefs.data.replaceAll((key, value) -> "bad");
        assert book.frequency(0) == 0 && book.count() == 0;
        assert !book.put(0, 0, "", 8750, "");
    }

    private static final class Memory implements SharedPreferences {
        final Map<String, Object> data = new HashMap<>();

        public int getInt(String key, int fallback) {
            return (Integer) data.getOrDefault(key, fallback);
        }

        public String getString(String key, String fallback) {
            return (String) data.getOrDefault(key, fallback);
        }

        public Editor edit() {
            return new Editor() {
                final Map<String, Object> pending = new HashMap<>();

                public Editor putInt(String key, int value) {
                    pending.put(key, value);
                    return this;
                }

                public Editor putString(String key, String value) {
                    pending.put(key, value);
                    return this;
                }

                public Editor remove(String key) {
                    pending.put(key, null);
                    return this;
                }

                public void apply() {
                    pending.forEach((key, value) -> {
                        if (value == null) data.remove(key);
                        else data.put(key, value);
                    });
                    pending.clear();
                }
            };
        }
    }
}
