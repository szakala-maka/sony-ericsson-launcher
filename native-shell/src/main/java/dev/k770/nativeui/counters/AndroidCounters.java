package dev.k770.nativeui.counters;

import android.Manifest;
import android.app.Activity;
import android.content.ContentResolver;
import android.content.Context;
import android.content.SharedPreferences;
import android.content.pm.PackageManager;
import android.database.Cursor;
import android.net.Uri;
import android.os.Bundle;
import android.os.CancellationSignal;
import android.provider.CallLog.Calls;
import android.provider.Telephony.Mms;
import android.provider.Telephony.Sms;

/** Read-only projections. No contact identifiers, SMS text, MMS parts or subjects. */
final class AndroidCounters implements CounterSource {
    private final Activity activity;

    AndroidCounters(Activity activity) {
        this.activity = activity;
    }

    private static String permission(boolean calls) {
        return calls ? Manifest.permission.READ_CALL_LOG : Manifest.permission.READ_SMS;
    }

    @Override public boolean granted(boolean calls) {
        return activity.checkSelfPermission(permission(calls)) == PackageManager.PERMISSION_GRANTED;
    }

    @Override public void request(boolean calls, int requestCode) {
        activity.requestPermissions(new String[]{permission(calls)}, requestCode);
    }

    private SharedPreferences cutoffs() {
        return activity.getSharedPreferences("sony_counter_since", Context.MODE_PRIVATE);
    }

    @Override public void reset(CounterTotals.Reset target, long now) {
        cutoffs().edit().putLong(target.name(), now).apply();
    }

    @Override public CounterTotals read(boolean calls, CancellationSignal signal) {
        SharedPreferences since = cutoffs();
        if (calls) {
            CounterTotals result = new CounterTotals(since.getLong(CounterTotals.Reset.TOTAL.name(), 0),
                since.getLong(CounterTotals.Reset.OUTGOING.name(), 0));
            Uri uri = Calls.CONTENT_URI.buildUpon()
                .appendQueryParameter(Calls.LIMIT_PARAM_KEY, String.valueOf(CounterTotals.LIMIT + 1)).build();
            String[] columns = {Calls.DATE, Calls.TYPE, Calls.DURATION};
            String selection = Calls.TYPE + " IN (" + Calls.INCOMING_TYPE + "," + Calls.OUTGOING_TYPE + ")";
            try (Cursor rows = query(uri, columns, selection, signal)) {
                while (rows.moveToNext()) {
                    signal.throwIfCanceled();
                    if (!result.call(rows.getLong(0), rows.getInt(1) == Calls.OUTGOING_TYPE, rows.getLong(2))) break;
                }
            }
            return result;
        }

        long after = since.getLong(CounterTotals.Reset.MESSAGES.name(), 0);
        CounterTotals result = new CounterTotals(0, 0);
        countMessages(result, false, after, signal);
        try {
            countMessages(result, true, after, signal);
        } catch (RuntimeException unavailable) {
            signal.throwIfCanceled();
            // Some devices provide sent SMS but no MMS store. Never report that as zero MMS.
            result.mms = -1;
        }
        return result;
    }

    private void countMessages(CounterTotals result, boolean mms, long after, CancellationSignal signal) {
        // MMS dates are seconds. Count only M-Send.req (0x80), excluding reports and notifications.
        Uri uri = mms ? Mms.Sent.CONTENT_URI : Sms.Sent.CONTENT_URI;
        String date = mms ? Mms.DATE : Sms.DATE;
        String selection = date + " > " + (mms ? after / 1000 : after);
        if (mms) selection += " AND " + Mms.MESSAGE_TYPE + " = 128";
        try (Cursor rows = query(uri, new String[]{date}, selection, signal)) {
            while (rows.moveToNext()) {
                signal.throwIfCanceled();
                if (!result.message(mms)) break;
            }
        }
    }

    private Cursor query(Uri uri, String[] columns, String selection, CancellationSignal signal) {
        signal.throwIfCanceled();
        Bundle args = new Bundle();
        args.putString(ContentResolver.QUERY_ARG_SQL_SELECTION, selection);
        args.putString(ContentResolver.QUERY_ARG_SQL_SORT_ORDER, columns[0] + " DESC, _id DESC");
        // Not all providers honor QUERY_ARG_LIMIT. The accumulator also enforces a hard stop.
        args.putInt(ContentResolver.QUERY_ARG_LIMIT, CounterTotals.LIMIT + 1);
        Cursor rows = activity.getContentResolver().query(uri, columns, args, signal);
        if (rows == null) throw new IllegalStateException("History unavailable");
        return rows;
    }
}
