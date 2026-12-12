package android.content;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.CancellationSignal;
import java.util.*;
public final class ContentResolver {
    public static final String QUERY_ARG_SQL_SELECTION = "where", QUERY_ARG_SQL_SORT_ORDER = "order",
        QUERY_ARG_LIMIT = "limit";
    public final List<String> queries = new ArrayList<>();
    public final Queue<Cursor> results = new ArrayDeque<>();
    public CancellationSignal signal;
    public Thread reader;
    public Cursor query(Uri uri, String[] columns, Bundle args, CancellationSignal token) {
        reader = Thread.currentThread();
        signal = token;
        queries.add(uri.path + " " + Arrays.toString(columns) + " " + args.get("where"));
        assert "date DESC, _id DESC".equals(args.get("order")) && args.get("limit").equals(5001);
        return results.poll();
    }
}
