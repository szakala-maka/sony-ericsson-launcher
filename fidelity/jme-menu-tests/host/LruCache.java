package android.util;

import java.util.HashMap;

public final class LruCache<K, V> {
    private final HashMap<K, V> data = new HashMap<>();
    public LruCache(int size) {}
    public V get(K key) { return data.get(key); }
    public V put(K key, V value) { return data.put(key, value); }
    public V remove(K key) { return data.remove(key); }
}
