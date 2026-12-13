# Contacts > Options > Groups

From the repository root, run `.venv\Scripts\python.exe android-launcher\fidelity\contact-group-tests\check.py`.
The check uses JDK 17 with Java 8 source compatibility and the existing Android
API 35 jar under ANDROID_HOME or ANDROID_SDK_ROOT. It first compiles the two
production classes against the real shell. A second compilation substitutes
host drawing, clock and preference doubles. The key sequences use the actual
SonyEditor, PhoneLogic, PhoneData.Contact, GroupStore, ContactGroups and English
LNG decoder. Temporary build output stays inside this directory.

## Integration

The parent creates `ContactGroups(SonyUi, Consumer<PhoneData.Contact>, Runnable)`.
After READ_CONTACTS is granted, call `open(contacts)` on entry, then
`refresh(contacts)` on replacement snapshots. Forward `key(key, unicode, repeat)`,
`writingKeys()` and `draw(canvas)`. The center key sends the current resolved
contact to the consumer. Keep the controller alive while displaying the
contact so returning preserves the selected member. Call `close()` on revocation
or disposal. BACK at the group list clears state and invokes the exit callback.
There is no controller state restoration on process restart.

## Isolated key check

Start with empty private preferences and at least one contact with a unique
lookup key. SELECT is the center key. LSK and RSK are the left and right softkeys.

1. From Groups, press SELECT, 2, LSK. The title becomes A. Press SELECT on New,
   SELECT on the first contact, then RSK for Done. The list returns to New group.
2. Press DOWN, SELECT, DOWN. SELECT now opens that member. From the selected
   member, LSK or CLEAR asks **Delete from group?** RSK cancels and LSK confirms.
   Done returns to the highlighted group.
3. On the group, RSK, DOWN, SELECT opens Rename group. Press 3 twice quickly,
   then LSK for Save. The list returns to New group with Ae below it.
4. DOWN, CLEAR asks **Delete group?** RSK cancels and LSK confirms. RSK, UP,
   SELECT on a group reaches the same confirmation through More. BACK exits.
5. In the contact picker, RSK enters Mark sev. Toggle with SELECT or LSK,
   finish with RSK, or discard the marks with BACK.

## Storage and scope

`phone_contact_groups.xml` has one string key, `groups.v1`. Its Base64 value
encodes a DataOutputStream group count and, per group, a UTF group name,
member count and ordered pairs of UTF Android lookup key and long contact ID.
Deleting the last group removes the key. The app-private value is unencrypted.
No member display names, phone values or number rows are serialized. The
controller never queries or mutates a provider. The test decodes the complete
preference, checks the end of the stream and exercises corrupt data, duplicate
selection, multiple groups, ID reuse, refresh during marking and close.

Existing members resolve by matching ID plus lookup key or a unique matching
lookup key after an ID change. An ID alone cannot establish identity. Unresolved
members remain removable as Not found. The picker omits absent or ambiguous
keys. A vanished picker selection returns to the member list. New groups are
drafts until Done. Existing group edits persist on addition, confirmed removal,
or explicit Save for rename. Names are trimmed, case-insensitively unique and
limited to 64 UTF-16 units by the editor.

## Evidence and limits

The reference is `artifacts/native-offline-exhaustive/pim-followup-01`.
Steps 1013–1026 show creation and picking, 1028–1036 removal, 1038–1048 More
and rename, and 1050–1054 deletion and exit. Steps 1056–1065 concern deletion
of actual contacts and are outside this controller. Key group slots include
2485, 2548, 2482, 2547, 2483 and 2395–2397. The small editor uses context
60206. The selected picker's first number is a transient preview. Membership
is per contact. Center-key member activation, name validation, multi-selection
details and editor More actions are adaptations beyond the captured sequence.
Send message stays disabled. The editor supports multi-tap and the recovered
symbol palette. These host checks do not verify device pixels, Android permission
dispatch or parent routing.
