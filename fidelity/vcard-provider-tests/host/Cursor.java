package android.database;

public interface Cursor extends AutoCloseable {
    String[] getColumnNames();
    int getCount();
    boolean moveToFirst();
    String getString(int column);
    long getLong(int column);
    boolean isNull(int column);
    void close();
}
