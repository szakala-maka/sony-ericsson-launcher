package dev.k770.nativeui.writing;

import dev.k770.nativeui.KeypadLetters;
import dev.k770.nativeui.OriginalLanguage;

import java.io.IOException;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/** Immutable local fallback. No personal data is retained between lookups. */
public final class WordIndex {
    private static final int MAX_LENGTH = 32, MAX_WORDS = 16384, MAX_RESULTS = 64;
    private static final int MAX_RESOURCES = 12000, MAX_UNITS = 1000000, MAX_USER_WORDS = 512;

    // Hand-written conversation starters, in preference order. English 3/E
    // reflects an observed single tap. These are not decoded Tegic word lists.
    private static final String[] EVERYDAY = {
        "a e i k o s t y "
        + "hi hello hey good home gone hood food world how are you yes no ok okay thanks thank please "
        + "the and to of is in it on at an my me we he she be am as so if do go up us or by for can "
        + "your our they them this that was has have had here there what when where why who will "
        + "would could should may come going get back see soon later now today tomorrow tonight morning "
        + "afternoon evening night day time happy birthday love miss dear friend friends family mum mom "
        + "dad baby name great fine well nice welcome sorry bye take care right all more much too very "
        + "just like want need know think still with from out about down after before then not but only "
        + "call text message send phone meet work school bus train car way late wait dinner lunch coffee "
        + "new best cool free help stop start done test testing cat dog book red blue quick brown fox",
        "a e i k o s t y merhaba selam günaydın iyi akşamlar geceler nasılsın iyiyim teşekkür ederim "
        + "teşekkürler lütfen evet hayır tamam peki ben sen biz siz bu bir ve de da ne nasıl nerede "
        + "neredesin zaman şimdi bugün yarın sonra görüşürüz görüşelim hoşça kal güle güle çok güzel "
        + "seni seviyorum özledim canım arkadaş anne baba eve evde ev iş okul yolda yoldayım geliyorum "
        + "geldim ara beni mesaj telefon sağ ol var yok için mı mi mu mü dünya ışık çay",
        "а е и к о с у я в "
        + "привет здравствуй здравствуйте пока спасибо пожалуйста да нет хорошо как дела что кто где "
        + "когда почему ты вы мы он она они это не на по из за до от мне тебя тебе меня мой уже ещё "
        + "очень можно сейчас сегодня завтра потом скоро буду жду дома домой работе работа школа мама "
        + "папа друг люблю скучаю позвони напиши встреча время доброе утро день вечер спокойной ночи мир",
        "ا ب ت ج ح خ ع س ر ي م ل و في من إلى على عن مع أنا أنت هو هي نحن هذا هذه لا نعم طيب تمام "
        + "مرحبا أهلا السلام عليكم كيف حالك بخير الحمد لله شكرا لك عفوا صباح مساء الخير النور "
        + "تصبح خير أحبك أمي أبي صديقي اليوم غدا الآن بعد قليل متى أين ماذا لماذا هنا هناك البيت "
        + "العمل المدرسة اتصل بي رسالة هاتف عندي إن شاء الله سلام مع السلامة عالم",
        "а е і к о с у я в й з и є та не до на за по від це ти ми ви він вона вони що як де коли "
        + "привіт вітаю добрий ранок день вечір добраніч дякую будь ласка так ні добре справи чому "
        + "мені тебе тобі мене мій вже ще дуже можна зараз сьогодні завтра потім скоро буду чекаю "
        + "вдома додому роботі робота школа мама тато друг люблю сумую подзвони напиши зустріч час "
        + "побачення бувай світ україна київ"
    };

    private static final class Entry {
        final String word, digits;

        Entry(String word, String digits) {
            this.word = word;
            this.digits = digits;
        }
    }

    private final int mode;
    private final Locale locale;
    // Partitioning by the first key keeps even a one-digit search bounded and
    // stores each word only once, without a separate list for every prefix.
    private final List<List<Entry>> buckets = new ArrayList<>();

    private WordIndex(int mode) {
        this.mode = mode;
        locale = mode == 1 ? new Locale("tr") : Locale.ROOT;
        for (int i = 0; i < 8; i++) buckets.add(new ArrayList<>());
    }

    /** Build off the UI thread. A null language selects the small starter list alone. */
    public static WordIndex build(OriginalLanguage language, int mode) throws IOException {
        if (mode < 0 || mode >= EVERYDAY.length) throw new IllegalArgumentException("Invalid writing mode");
        WordIndex index = new WordIndex(mode);
        Set<String> ranked = new LinkedHashSet<>();
        Collections.addAll(ranked, EVERYDAY[mode].split(" "));
        // Even a key without a preferred initial must offer individual letters.
        for (int digit = 2; digit <= 9; digit++) {
            String group = KeypadLetters.group(mode, digit, false);
            for (int i = 0; i < group.length(); i++) {
                if (Character.isLetter(group.charAt(i))) ranked.add(group.substring(i, i + 1));
            }
        }
        if (language != null) index.addResources(language, ranked);
        for (String word : ranked) {
            String digits = index.wordKeys(word);
            if (!digits.isEmpty()) index.buckets.get(digits.charAt(0) - '2').add(new Entry(word, digits));
        }
        return index;
    }

    // The multi-tap table also maps punctuation, numbers and Arabic-mode x on key 0.
    private String wordKeys(String word) {
        for (int i = 0; i < word.length(); i++) {
            if (!Character.isLetter(word.charAt(i))) return "";
        }
        String keys = KeypadLetters.signature(mode, word);
        return keys.indexOf('0') >= 0 || keys.indexOf('1') >= 0 ? "" : keys;
    }

    private final Map<String,List<String>> pairs = new HashMap<>();

    /** Only adjacent words in shipped UI strings. No learning from typing or drafts. */
    public List<String> following(String word) {
        List<String> choices = pairs.get(word.toLowerCase(locale));
        return choices == null ? Collections.emptyList() : Collections.unmodifiableList(choices);
    }

    private void addResources(OriginalLanguage language, Set<String> ranked) throws IOException {
        Map<String, Integer> counts = new HashMap<>();
        int remaining = MAX_UNITS;
        for (int id = 0; id < Math.min(language.resourceCount(), MAX_RESOURCES); id++) {
            String text = language.slot(id).text;
            remaining -= text.length();
            if (remaining < 0) break;
            int start = 0;
            String previous = null;
            for (int end = 0; end <= text.length(); end++) {
                if (end < text.length() && Character.isLetter(text.charAt(end))) continue;
                if (end - start >= 2 && end - start <= MAX_LENGTH) {
                    String word = text.substring(start, end).toLowerCase(locale);
                    if (previous != null && !previous.equals(word) && !wordKeys(word).isEmpty()) {
                        List<String> values = pairs.computeIfAbsent(previous, ignored -> new ArrayList<>());
                        if (values.size() < 8 && !values.contains(word)) values.add(word);
                    }
                    previous = word;
                    counts.put(word, counts.getOrDefault(word, 0) + 1);
                    if (counts.size() >= MAX_WORDS) break;
                } else previous = null;
                if (end < text.length() && text.charAt(end) != ' ') previous = null;
                start = end + 1;
            }
            if (counts.size() >= MAX_WORDS) break;
        }
        List<String> words = new ArrayList<>(counts.keySet());
        words.sort((a, b) -> {
            int frequency = Integer.compare(counts.get(b), counts.get(a));
            if (frequency != 0) return frequency;
            int length = Integer.compare(a.length(), b.length());
            return length != 0 ? length : a.compareTo(b);
        });
        ranked.addAll(words);
    }

    /** Exact signatures precede completions. Within each group caller order wins. */
    public List<String> candidates(String digits, List<String> userWords, int limit) {
        if (limit <= 0 || digits == null || digits.isEmpty() || digits.length() > MAX_LENGTH)
            return Collections.emptyList();
        for (int i = 0; i < digits.length(); i++) {
            if (digits.charAt(i) < '2' || digits.charAt(i) > '9') return Collections.emptyList();
        }
        limit = Math.min(limit, MAX_RESULTS);
        Set<String> exact = new LinkedHashSet<>(), longer = new LinkedHashSet<>();
        if (userWords != null) {
            int seen = 0;
            for (String raw : userWords) {
                if (++seen > MAX_USER_WORDS || exact.size() == limit) break;
                if (raw == null || raw.isEmpty() || raw.length() > MAX_LENGTH) continue;
                String word = raw.toLowerCase(locale);
                String keys = wordKeys(word);
                if (keys.equals(digits)) exact.add(word);
                else if (longer.size() < limit && keys.startsWith(digits)) longer.add(word);
            }
        }
        for (Entry entry : buckets.get(digits.charAt(0) - '2')) {
            if (exact.size() == limit) break;
            if (entry.digits.equals(digits)) exact.add(entry.word);
            else if (longer.size() < limit && entry.digits.startsWith(digits)) longer.add(entry.word);
        }
        for (String word : longer) {
            if (exact.size() == limit) break;
            exact.add(word);
        }
        return new ArrayList<>(exact);
    }
}
