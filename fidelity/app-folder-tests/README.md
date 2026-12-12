# Android app folders

This launcher extension uses the Sony list, small editor and message panels.
The host supplies the app catalog, logical Sony keys, repaint and status bar.
Call `open(currentFolder, componentId, label)` with empty strings for missing
values. After a key closes the panel, reapply `selection()` and refresh the
app list even when the folder ID stayed the same. A membership may have changed.
Pass through unconsumed keys such as End to the host.

## Integration sequences

Select and the left softkey activate the highlighted action. Up and Down wrap.
Back or the right softkey cancel one level. Clear erases in the editor and
otherwise backs out. Edits take effect on Save, Add, Remove or confirmed Yes.
Backing out of the list retains the prior filter if the folder still exists.

* From All apps, the initial highlight is New folder. For a selected app,
  press Select, 2, 2, 3, Select, Select, Select. Two quick taps on 2 and
  one on 3 produce “Bd”. The last three presses save, add the app, then open
  the new folder. Without an app, Save focuses Open directly.
* Rows are All apps, New folder, then folders in creation order. With a
  current folder, the list starts on that folder. Select opens its actions
  with Open highlighted. Select again to use that filter.
* Down once from Open reaches Add or Remove for the supplied component.
  Select toggles membership and returns the highlight to Open. Back twice
  returns to the host. The same app may belong to multiple folders.
* Up twice from Open reaches Rename with or without an app. Select, edit
  the prefilled name with Clear and the keypad, then Select to save. Left
  and Right move the caret. Star cycles case. Holding a digit enters it.
* Up once from Open reaches Delete folder. Select asks for confirmation.
  Back cancels. A fresh Select or left softkey confirms. Deleting the active
  folder clears the filter. Installed apps are unaffected.
* For the first folder, Up twice from the folder list reaches All apps.
  Select closes with an empty filter. From New folder it takes one Up.

## Storage and lifecycle

One string preference, `android-app-folders`, holds versioned, checksummed
rows. Limits are 32 folders, 24 UTF-16 units per name, 256 exact flattened
component IDs per folder, 512 units per ID and 65,536 units total. Folder
UUIDs survive renames. Names are compared after normalization and lowercasing.
Invalid or unknown stores stay read-only. The launcher is the single UI-thread
writer. The pre-write comparison detects stale panels and the checksum detects
accidental corruption. Neither provides transactional multi-process locking.

The host filters its current launchable apps. Uninstalled components therefore
drop out of view. Their IDs remain until removed or the folder is deleted, so
reinstalling the same component restores membership. The manager does not
query packages. It stores no app labels in preferences. Saved instance state
retains the active label, component and draft for recreation. A changed store
invalidates a pending rename, action or deletion when restoring the panel.

## Host verification

Run from the repository root with a JDK supporting `--release 8` and API 35
installed under `ANDROID_HOME`.

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File android-launcher/fidelity/app-folder-tests/run.ps1
```

The runner compiles the real manager, store, SonyApp and SonyEditor with
small host doubles. It checks keys, draw calls, descriptions, persistence,
restoration, limits, stale commands and damaged stores. When prior debug
classes exist, it also compiles against API 35 and the cached SonyUi.
The tests do not exercise Android rendering, disk I/O or activity dispatch.
