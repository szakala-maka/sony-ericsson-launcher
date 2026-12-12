package dev.k770.nativeui;

import android.content.res.AssetManager;
import java.io.ByteArrayInputStream;
import java.io.EOFException;
import java.io.FileNotFoundException;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.util.Arrays;
import java.util.Base64;
import java.util.HashSet;
import java.util.Set;

public final class LanguagePackTest {
    private static final String DIR = "tpa/preset/system/language/";

    private static void check(boolean ok, String detail) {
        if (!ok) throw new AssertionError(detail);
    }

    private interface Operation { void run() throws IOException; }

    private static void reject(Operation operation, String detail) {
        try {
            operation.run();
            throw new AssertionError("Accepted " + detail);
        } catch (IOException expected) {
            // Invalid input must fail explicitly.
        }
    }

    private static Set<Integer> menu(Path assets, Path links, OriginalLanguage english) throws IOException {
        OriginalSymbolTable table = new OriginalSymbolTable(
                Files.readAllBytes(assets.resolve("sony/linked/text.tbl")), "Original MAIN text table");
        Set<Integer> ids = new HashSet<>();
        for (String line : Files.readAllLines(links, StandardCharsets.UTF_8)) {
            String[] row = line.split("\t", -1);
            int id = Integer.parseInt(row[1]);
            check(table.primaryId(row[0]) == id, row[0]);
            String text = new String(Base64.getDecoder().decode(row[2]), StandardCharsets.UTF_8);
            check(english.slot(id).text.equals(text), "English menu " + id);
            ids.add(id);
        }
        check(ids.size() == 300, "MAIN menu coverage");
        return ids;
    }

    private static void verify(OriginalLanguage language, OriginalLanguage english, Set<Integer> menu,
                               String tag, int tails, int changedMenu, String digest,
                               String name, String phone, String tips, String first, String last)
            throws Exception {
        check(language.languageName.equals(name), tag + " native name");
        check(language.resourceCount() == 8898 && language.slotCount() == 8898 + tails, tag + " bounds");
        reject(() -> language.slot(8898), tag + " tail as resource");
        check(language.slot(3736).text.equals(phone), tag + " phone language");
        check(language.slot(3790).text.equals(tips), tag + " tips menu");
        check(language.slot(7328).text.equals(first), tag + " first tip");
        check(language.slot(7326).text.equals(last), tag + " last tip");
        MessageDigest sha = MessageDigest.getInstance("SHA-256");
        int changed = 0, extended = 0, previousEnd = 0;
        for (int id = 0; id < language.resourceCount(); id++) {
            if (id == 8897 && tag.equals("az")) {
                // This exact original ends partway through the terminal "Last label." string.
                try {
                    language.slot(id);
                    throw new AssertionError("Azerbaijani sentinel crossed into the index");
                } catch (EOFException expected) {
                    continue;
                }
            }
            OriginalLanguage.Slot slot = language.slot(id);
            check(slot.bitStart == previousEnd, tag + " bit boundary " + id);
            previousEnd = slot.bitEnd;
            check(slot.text.isEmpty() == (id == 0), tag + " empty slot " + id);
            if (slot.extended) extended++;
            if (menu.contains(id) && !slot.text.equals(english.slot(id).text)) changed++;
            if (id >= 7321 && id <= 7353)
                check(!slot.text.equals(english.slot(id).text), tag + " untranslated tip " + id);
            sha.update((slot.text + '\0').getBytes(StandardCharsets.UTF_16LE));
        }
        check(changed == changedMenu && extended == tails, tag + " menu or long string count");
        check(Arrays.equals(sha.digest(), hexBytes(digest)), tag + " complete decoded corpus");
        System.out.println(tag + " passed, " + changed + "/300 menu strings and 33/33 tips differ");
    }

    private static byte[] hexBytes(String value) {
        byte[] result = new byte[value.length() / 2];
        for (int i = 0; i < result.length; i++)
            result[i] = (byte) Integer.parseInt(value.substring(2 * i, 2 * i + 2), 16);
        return result;
    }

    private static void invalidInputs(byte[] bytes) {
        AssetManager missing = new AssetManager() {
            public InputStream open(String path) throws IOException { throw new FileNotFoundException(path); }
        };
        reject(() -> SonyLanguagePack.load(missing, "ru"), "missing pack");
        AssetManager forbidden = new AssetManager() {
            public InputStream open(String path) { throw new AssertionError("Opened " + path); }
        };
        for (String tag : new String[]{null, "", "../ru", "RU", "ru-RU", "en", "de", "tr.lng"})
            reject(() -> SonyLanguagePack.load(forbidden, tag), "invalid tag " + tag);
        for (int delta : new int[]{-1, 0, 1000}) {
            byte[] copy = Arrays.copyOf(bytes, bytes.length + delta);
            if (delta == 0) copy[1000] ^= 1;
            ByteArrayInputStream input = new ByteArrayInputStream(copy);
            AssetManager corrupted = new AssetManager() {
                public InputStream open(String path) { return input; }
            };
            reject(() -> SonyLanguagePack.load(corrupted, "ru"), "changed pack " + delta);
            check(input.available() == Math.max(0, delta - 1), "bounded reads");
        }
    }

    public static void main(String[] args) throws Exception {
        Path assets = Paths.get(args[0]), original = Paths.get(args[1]).resolve(DIR);
        AssetManager manager = new AssetManager() {
            public InputStream open(String path) throws IOException { return Files.newInputStream(assets.resolve(path)); }
        };
        OriginalLanguage en = OriginalLanguage.parse(Files.readAllBytes(original.resolve("en.lng")));
        check(Arrays.equals(en.originalBytes(), Files.readAllBytes(assets.resolve("sony/fs/" + DIR + "en.lng"))),
                "English asset");
        Set<Integer> menu = menu(assets, Paths.get(args[2]), en);
        for (String tag : new String[]{"ar", "az", "ru", "tr", "uk"}) {
            OriginalLanguage pack = SonyLanguagePack.load(manager, tag);
            check(Arrays.equals(pack.originalBytes(), Files.readAllBytes(original.resolve(tag + ".lng"))),
                    tag + " extracted bytes");
            switch (tag) {
                case "ar":
                    verify(pack, en, menu, tag, 21, 290,
                            "6b66510f07e5b5a29d1152f4c545af6138943b6058e386597dc9a9ea0eedf702",
                            "العربية", "لغة الهاتف", "النصائح والحيَل", "\"أسماء/أرقام\" مباشرة", "حول مفاتيح الكاميرا");
                    check(pack.slot(7331).text.equals("أسماء/أرقام>الخيارات> الاتصال السريع"), "Arabic tip spacing");
                    break;
                case "az":
                    verify(pack, en, menu, tag, 27, 289,
                            "1eecb5548cab6265ceb4e0fb6863d130148a669c1d21f3f96c61254550b199f6",
                            "Azərbaycan dili", "Telefonun dili", "Məsləh. və fəndlər", "Kont. birbaşa daxil ol", "Kam. tez dax. ol düy.");
                    break;
                case "ru":
                    verify(pack, en, menu, tag, 24, 289,
                            "299fb5a777a8aeb2e21814e4892163b13ce07f5abe5a2035f92679f3a4b44015",
                            "Русский", "Язык телефона", "Советы", "Прямой вызов", "Быстрые клавиши");
                    check(en.slot(3652).text.equals(en.slot(3741).text)
                            && !pack.slot(3652).text.equals(pack.slot(3741).text), "Settings context");
                    invalidInputs(pack.originalBytes());
                    break;
                case "tr":
                    verify(pack, en, menu, tag, 25, 286,
                            "f8d4db9ea35d250fc5a871c787cfe7bd5ccb224cefe21b3bdb522f192490380c",
                            "Türkçe", "Telefon dili", "İpuçları ve hileler", "Doğrudan kayıtlar", "Hızlı kamera tuşları");
                    break;
                case "uk":
                    verify(pack, en, menu, tag, 34, 287,
                            "048cb566ae3f4832d0d3346b0b8c5ec062725a8b50e80b59df040fe4370a1bc2",
                            "Українська", "Мова телефону", "Поради та підказки", "Прям. дос. до Конт.", "Швид. клав. камери");
                    break;
            }
        }
    }
}
