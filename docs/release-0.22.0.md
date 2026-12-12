# K770 native launcher v0.22.0 preview

![Call history, number actions and counter screens](https://raw.githubusercontent.com/szakala-maka/sony-ericsson-launcher/v0.22.0-shell-preview/docs/calls-0.22.0.gif)

## Call history

Press **Calls** on standby. If Android access is missing, choose **Allow** to request it. Some phones restrict call-log access to the default dialer. The original **Call lists empty** popup appears only after a successful read of an empty All tab.

Use **Left** and **Right** to switch between All, Missed, Dialled and Answered. The tabs remember their own selections. Use **View** for date, time and duration. **More** can start an SMS, create a contact draft, edit a number before calling or refresh the list. Withheld callers have no number actions. Press Back to close a panel or leave the history.

## Settings > Calls > Time & cost

- **Call timers** shows the last call, total time and outgoing time. **More** offers separate resets.
- **Messages counter** counts sent SMS records and sent MMS requests. All MMS media types count toward the picture-message field.
- **Data counters** shows mobile bytes and elapsed time since opening the page or resetting it, plus Android totals since boot. Press Down to see the rest. **More** offers Reset and a link to Android data usage.

Resets change only the launcher's counters. Timers and message counts use up to 5,000 retained Android records per type of query. Removed history, access restrictions and missing mobile statistics can affect the result. These figures are unsuitable for carrier billing.

## Verification and limits

This debug-signed APK updates the preceding preview. The walkthrough uses emulator LCD frames, synthetic callers and reading pauses. The call-list icons and labels come from K770 resources. The populated layout and animation timing are inferred from related screens. The original offline phone could only show an empty call list. Actual calls, message sends, carrier behavior and physical Qin keys remain unverified.
