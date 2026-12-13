package android.database;

public interface Cursor extends java.io.Closeable {
    int getCount();
    int getColumnIndexOrThrow(String column);
    boolean moveToNext();
    int getType(int column);
    long getLong(int column);
    String getString(int column);
    void close();
}
