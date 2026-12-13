package android.database;

import java.util.ArrayList;
import java.util.List;

public final class MatrixCursor implements Cursor {
    private final String[] columns;
    private final List<Object> cells = new ArrayList<>();
    private int count;
    public MatrixCursor(String[] columns, int capacity) { this.columns = columns; }
    public String[] getColumnNames() { return columns; }
    public RowBuilder newRow() { count++; return new RowBuilder(); }
    public int getCount() { return count; }
    public boolean moveToFirst() { return count > 0; }
    public String getString(int column) { return (String) cells.get(column); }
    public long getLong(int column) { return (Long) cells.get(column); }
    public boolean isNull(int column) { return cells.get(column) == null; }
    public void close() {}
    public final class RowBuilder {
        public RowBuilder add(Object value) { cells.add(value); return this; }
    }
}
