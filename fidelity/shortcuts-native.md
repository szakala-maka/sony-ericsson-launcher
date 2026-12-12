# Standby shortcuts and the Android app catalog

The Sony source declares SetShortcuts_Id in General. Original native-offline-settings/third captures 002 and 003 show four directions in Up, Right, Down, Left order. Captures 004 through 006 show the desktop picker with Select and Shortcut. They establish the picker layout and focus movement. The file names alone do not prove an assignment or subsequent launch.

The launcher keeps its previous defaults of options, Android apps, Contacts and Inbox. The original captured Up row was disabled. The Android adaptation allows all four keys and adds More for Android components, None, default restoration and help. Hold Menu always reaches launcher options. Single Back remains independent of the right softkey.

Edit browses a separate navigation tree. Each target uses the original XML occurrence path, so duplicate IDs stay distinct. Select enters a branch. Shortcut saves the highlighted branch or leaf. Assignment never activates the target. Opening a branch from standby uses its connected menu ancestry. A leaf opens through the same module router as the menu and can still be unavailable. A missing Android launcher component shows a message. The app catalog uses visible enabled launcher components in the current Android user profile.

More in the Android app list offers a persistent grid using the recovered three-column, four-row Sony geometry. Star and hash page the results. Digit filtering uses Latin keypad groups. These Android extensions are adaptations.

The DisplayDeviceTest instrumentation saves and restores the tested key and grid preference. It exercises the assignment picker and nested navigation, intercepts the external Android launch, verifies its exact component, then checks the grid and search. Physical Qin dispatch and successful startup of other apps still require separate checks.
