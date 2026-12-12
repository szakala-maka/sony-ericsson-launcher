# Call history list evidence

Run `python android-launcher/fidelity/call-history-view-tests/check.py` from the repository root with JDK 17 and Android API 35 available through ANDROID_HOME or ANDROID_SDK_ROOT. The script compiles the production view with Java 8 compatibility, then recompiles the same source against a recording canvas. Temporary classes stay in this directory and are removed after the run. No device, provider, role, call or permission is needed.

## Resource bindings

The host test resolves `CL_*_CALLS_TXT`, `CALLS_*_TAB_ICN`, `CALLS_*_TAB_INACTIVE_ICN` and the direction-specific `CALLS_*_ICN` through the original packed text and icon symbol tables. It decodes the numeric bank records and reads each title from the ar, az, en, ru, tr and uk LNG packs.

| Controller tab | Symbol stem | Title slot | Active | Inactive | Row |
| --- | --- | --- | --- | --- | --- |
| All | ALL | 974 | 58860 | 58861 | Per record |
| Missed | MISSED | 991 | 58869 | 58870 | 58866 |
| Dialled | OUTGOING | 992 | 58873 | 58874 | 58872 |
| Answered | INCOMING | 989 | 58863 | 58864 | 58862 |

The active and inactive artwork is 65×35 and 44×29 respectively. The three directional icons are 25×25. Other Android call types use the plain phone at 58856, chosen by visual inspection to avoid attributing a direction. The view reads only `Recent.label()` for identity. The controller provides the empty or loading text, keys, filtering, details and global empty popup.

## Placement and limits

No populated call history LCD was verified. The 48-pixel tab pitch, 11-pixel overlap, y=30 icons and title offset follow the Settings and Alarm tabs. The 234×68 header and 194×58 focused highlight use the Alarm theme scaling. Reference images inspected include `fidelity/native-tabs/011-display.png` and the retained offline frames `alarms-deep-retry/step-006.png` and `pim-followup-01/step-936.png` under `artifacts/native-offline-exhaustive`.

The five-row viewport at y=96, 31-pixel compact rows, expanded timestamp, scrollbar, empty layout and touch regions are estimates for this screen. The timestamp uses Sony clock settings. Duration remains in details. Touch uses settled coordinates during animation.

The API 35 compilation and host checks passed for 15 symbol bindings, 11 directional and tab record dimensions, 24 localized tab renders, 516 selection positions, restricted identity, 500-row scrolling, selected-label pan, focus travel and wraparound in both directions. The host uses the real MenuMotion and PhoneData.Recent classes with synthetic records. Doubles supply text widths, clock strings, drawing calls and the shared motion hook. Device rasterization, actual frame pacing and populated handset fidelity remain unverified.
