package android.database;
public final class Cursor implements AutoCloseable {
    private final long[][] rows;
    public int index = -1;
    public boolean closed;
    public Cursor(long[]... rows) { this.rows = rows; }
    public boolean moveToNext() { return ++index < rows.length; }
    public long getLong(int i) { return rows[index][i]; }
    public int getInt(int i) { return (int) getLong(i); }
    public void close() { closed = true; }
}
