package android.database;

public interface Cursor extends AutoCloseable {
    boolean moveToNext();
    void close();
    boolean isNull(int index);
    int getInt(int index);
    long getLong(int index);
    String getString(int index);
    int getColumnIndexOrThrow(String name);
}
