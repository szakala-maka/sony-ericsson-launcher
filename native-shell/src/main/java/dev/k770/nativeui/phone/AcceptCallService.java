package dev.k770.nativeui.phone;

import android.app.role.RoleManager;
import android.net.Uri;
import android.os.Build;
import android.os.SystemClock;
import android.telecom.Call;
import android.telecom.CallScreeningService;
import android.telecom.TelecomManager;
import android.telephony.PhoneNumberUtils;
import android.telephony.TelephonyManager;

import java.util.Arrays;
import java.util.Locale;
import java.util.Set;
import java.util.concurrent.CancellationException;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.ScheduledFuture;
import java.util.concurrent.ScheduledThreadPoolExecutor;
import java.util.concurrent.SynchronousQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;

/** Android 10+ screening role. Always allow the call, optionally silence its ringer. */
public final class AcceptCallService extends CallScreeningService {
    private static final long LIMIT_MS = 3000;
    // A stalled disk or Binder call may ignore interruption, even across service restarts.
    private static final ThreadPoolExecutor WORK = new ThreadPoolExecutor(
            0, 2, 10, TimeUnit.SECONDS, new SynchronousQueue<>(), task -> {
                Thread thread = new Thread(task, "Accept checks");
                thread.setDaemon(true);
                return thread;
            });
    private final ScheduledThreadPoolExecutor timer = new ScheduledThreadPoolExecutor(1);
    private final Set<Screen> pending = ConcurrentHashMap.newKeySet();

    public AcceptCallService() {
        timer.setRemoveOnCancelPolicy(true);
    }

    /** Shared with the manual preview. No device, role or emergency queries here. */
    static boolean silence(AcceptStore.Snapshot state, String number, String countryIso) {
        if (state == null || state.damaged || state.numbers == null) return false;
        String caller = AcceptStore.number(number);
        if (caller.isEmpty()) return false;
        if (state.mode == AcceptStore.NONE) return true;
        if (state.mode != AcceptStore.LIST || state.numbers.isEmpty()
                || state.numbers.contains(caller)) return false;
        String iso = countryIso == null ? "" : countryIso.toUpperCase(Locale.ROOT);
        try {
            boolean country = Arrays.asList(Locale.getISOCountries()).contains(iso);
            boolean modern = Build.VERSION.SDK_INT >= 31;
            String international = country && !modern
                    ? PhoneNumberUtils.formatNumberToE164(caller, iso) : null;
            for (String saved : state.numbers) {
                boolean mixed = caller.startsWith("+") != saved.startsWith("+");
                if (!country) {
                    if (mixed) return false;
                } else if (modern) {
                    if (PhoneNumberUtils.areSamePhoneNumber(caller, saved, iso)) return false;
                } else {
                    String other = PhoneNumberUtils.formatNumberToE164(saved, iso);
                    if (international == null || other == null) {
                        if (mixed) return false;
                    } else if (international.equals(other)) return false;
                }
            }
            return true;
        } catch (RuntimeException unavailable) {
            return false;
        }
    }

    private boolean check(Call.Details details) {
        if (Build.VERSION.SDK_INT < 29 || details.getCallDirection() != Call.Details.DIRECTION_INCOMING
                || details.getHandlePresentation() != TelecomManager.PRESENTATION_ALLOWED
                || (details.getCallProperties() & (Call.Details.PROPERTY_SELF_MANAGED
                | Call.Details.PROPERTY_EMERGENCY_CALLBACK_MODE
                | Call.Details.PROPERTY_NETWORK_IDENTIFIED_EMERGENCY_CALL
                | Call.Details.PROPERTY_IS_EXTERNAL_CALL | Call.Details.PROPERTY_CONFERENCE)) != 0)
            return false;
        Uri handle = details.getHandle();
        if (handle == null || !"tel".equals(handle.getScheme()) || !handle.isOpaque()
                || handle.getFragment() != null) return false;
        String caller = AcceptStore.number(handle.getSchemeSpecificPart());
        if (caller.isEmpty()) return false;

        RoleManager roles = getSystemService(RoleManager.class);
        if (roles == null || !roles.isRoleAvailable(RoleManager.ROLE_CALL_SCREENING)
                || !roles.isRoleHeld(RoleManager.ROLE_CALL_SCREENING)) return false;
        TelephonyManager radio = getSystemService(TelephonyManager.class);
        if (radio == null || radio.isEmergencyNumber(caller)
                || (caller.startsWith("+") && radio.isEmergencyNumber(caller.substring(1))))
            return false;

        AcceptStore.Snapshot state = new AcceptStore(this).read();
        String iso = state.mode == AcceptStore.LIST ? radio.getNetworkCountryIso() : null;
        return silence(state, caller, iso) && roles.isRoleHeld(RoleManager.ROLE_CALL_SCREENING);
    }

    @Override public void onScreenCall(Call.Details details) {
        if (details == null) return;
        Screen screen = new Screen(details);
        pending.add(screen);
        try {
            screen.timeout = timer.schedule(() -> screen.cancel(true), LIMIT_MS, TimeUnit.MILLISECONDS);
            try {
                WORK.execute(screen);
            } catch (java.util.concurrent.RejectedExecutionException busy) {
                // Both workers can still be returning from respondToCall. Allow one
                // short handoff interval without extending the original deadline.
                timer.schedule(() -> {
                    if (screen.isDone()) return;
                    try { WORK.execute(screen); }
                    catch (RuntimeException saturated) { screen.cancel(false); }
                }, 30, TimeUnit.MILLISECONDS);
            }
        } catch (RuntimeException busy) {
            screen.cancel(false);
        }
    }

    // FutureTask invokes done exactly once, including cancellation while a check is blocked.
    private final class Screen extends FutureTask<Boolean> {
        final Call.Details details;
        final long deadline = SystemClock.elapsedRealtime() + LIMIT_MS;
        ScheduledFuture<?> timeout;

        Screen(Call.Details details) {
            super(() -> check(details));
            this.details = details;
        }

        @Override protected void done() {
            pending.remove(this);
            if (timeout != null) timeout.cancel(false);
            boolean quiet = false;
            try {
                quiet = get() && SystemClock.elapsedRealtime() < deadline;
            } catch (CancellationException | ExecutionException unavailable) {
                // Includes timeout, role loss, storage failures and denied emergency checks.
            } catch (InterruptedException stopped) {
                Thread.currentThread().interrupt();
            }
            try {
                CallResponse.Builder response = new CallResponse.Builder();
                if (Build.VERSION.SDK_INT >= 29 && quiet) response.setSilenceCall(true);
                respondToCall(details, response.build());
            } catch (RuntimeException disconnected) {
                // Telecom may already have unbound. Never retry a response.
            }
        }
    }

    @Override public void onDestroy() {
        for (Screen screen : pending) screen.cancel(true);
        timer.shutdownNow();
        super.onDestroy();
    }
}
