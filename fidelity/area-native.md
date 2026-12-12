# Area info

The native directory accepts three decimal digits, including leading zeroes.
Use Add, type the number, press Save, enter a description and press Save again.
New entries are marked. The left softkey toggles the selected record.
More opens Info, Edit description and Delete. Only a fresh Yes softkey confirms
deletion. Restoring an interrupted confirmation returns to the list.
On New subscription, Index looks up a saved number. Number lookup, numeric
ordering and the 64 UTF-16 unit label limit are Android adaptations.

The legacy Msg_Sett_CB route and all four original unified settings entries
are registered. Channel data and preferences are launcher-private. They do
not configure the SIM, radio, carrier subscriptions or Android emergency
alerts. There is no live cell broadcast inbox. The launcher shows this
boundary on the directory and preference screens. Android permissions are
unchanged.

## Original evidence

The offline pim-followup-01 frames 109 through 153 show the directory,
000/A creation, marked and unmarked entries, rename to Ae, deletion,
Off for both switches and Any language. Five individual language names
are visible. The observed list is the supported subset. The language
preference is a local bit mask. Unmark Any language to choose individual
languages. Marking it again clears individual selections.

The comparison in area-native-tests/study_icons.py reads the reference
captures from the research workspace. area-icons.json contains frame
and record hashes for the number graphic, numeric indicator, check boxes
and radio buttons. The comparison covers opaque source pixels. Android
text metrics, inactive controls and popup compositing remain approximations.
The original T9 engine and editor More commands are unavailable.

IntegratedAppsDeviceTest renders all five routes and calls AreaChecks
with a temporary private store. The fixture checks the 000 sequence,
duplicate handling, rename, marking, lookup, stale and held confirmations,
preference changes and cancellation. It removes the temporary preferences
after use. No broadcasts are sent and no modem changes are attempted.
