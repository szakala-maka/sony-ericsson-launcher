package android.database;
public interface Cursor extends AutoCloseable {
    boolean moveToFirst();
    boolean moveToNext();
    boolean isNull(int index);
    long getLong(int index);
    String getString(int index);
    void close();
}
