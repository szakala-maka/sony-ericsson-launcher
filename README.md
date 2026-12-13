# K770 Native Launcher

Native Android HOME launcher for physical-key phones such as the Qin F22. The Sony interface uses the original K770 resources and recovered behavior in a 240×320 Canvas, scaled with its aspect ratio preserved. No phone bezel, software numeric keypad, QEMU, executable firmware or PC connection is required.

`native-shell` is the active application. The retained `app` directory contains historical prototype sources and secondary adapters; the Sony applications use native Canvas screens.

## Find a file

Open a folder in **File manager** and press **Star** to search its subfolders. Type **2583#6666** for *Blue Moon*, then press **Centre**. Choose **Information** to inspect a match or **Go to** to highlight it in its folder. Typing directly in a folder still filters only that folder.

[File search walkthrough and controls](docs/release-0.49.0.md)

## Find music on the keypad

In **Music player**, start typing digits or open **Tracks > More > Find**. Type **966337385** for *Wonderful* and press **Centre**. The player searches titles, artists and albums. Use **#** for a space or **Star** to switch to multi-tap. Press **Play** on the result you want. **Back** from Now playing returns to the selected result.

[Music search controls and walkthrough](docs/release-0.48.0.md)

## Radio

Open **Entertainment > Radio**. Press **Choose**, use the keypad to find your Android radio app, then **Save**. Press **Open** to launch it. **Down** opens 20 local channel slots. Enter **1017** for 101.7 MHz. Your radio app handles tuning and audio. Enter the frequency there to listen.

[Radio controls and walkthrough](docs/release-0.47.0.md)

## Screen updates

Static menus now wait between redraws. Physical keys, incoming results and menu animations still request their own frames.

[Screen and TrackID measurements](docs/release-0.46.0.md)

## Search text messages

Open a folder in **Messaging** and type digits or choose **More > Find**. Enter **6338** to find "meet", press **Star** for multi-tap or **#** for a space. Press **Centre** to search. In a text, use **Down** to highlight a number or **More > Use number** for a list. Check the number before opening the dial editor, a message draft or a new contact.

[Search controls and reader walkthrough](docs/release-0.45.0.md)

## Faster startup

You can press **Centre** while the launcher is loading. When the Sony screen is ready, the main menu opens. A local build step prepares the original theme images and a compact resource index so the phone can read them directly.

[Cold-start measurements and limits](docs/release-0.44.0.md)

## Sound files in File manager

Highlight an audio file in a chosen folder or on mounted storage. Press **Play** to listen, **Centre** to pause or resume and **Back** to return to the same file. **More > Play all** follows the current list, including any search filter.

[File manager controls and walkthrough](docs/release-0.43.0.md)

## Playing Android music

Open **Music player > Tracks**, highlight a song and press **Play**. To grant music access, press **Allow** on the Music player menu. Once access is granted, that softkey changes to **Refresh**. Android 10 and newer can supply cover thumbnails. If a thumbnail is unavailable, the launcher only attempts direct artwork extraction for tracks up to 8 MiB.

## Local TrackID

Open **Entertainment > TrackID**. Press **Down** and select **Try example** for an offline demonstration. Choose **Music library** to mark songs, then **Save** and confirm. Use **Start** to identify music through the microphone or **Identify file** to compare a local clip. Recognition is limited to the music you select.

[Keypad controls, walkthrough and privacy](docs/release-0.42.0.md)

## Contacts options

In **Contacts**, highlight **New contact** and press the right softkey for **Options**. Edit and share **My business card**, browse read-only **SIM contacts** on Android 12 or later, or check **Special numbers**. In **Advanced** choose the starting list, check counts, review a SIM copy or change name order.

[Keypad controls and Android walkthrough](docs/release-0.41.0.md)

## Business cards

Highlight a contact and press **More > Send contact**. Choose **As text message**, **Share vCard** or **Save to file**. Only the name and preferred number start checked for a vCard. Press Centre to mark fields, then Right to review.

Open a .vcf file in **File manager** or select **New contact > Options > Advanced > Import vCard**. Review the fields and edit the contact before Save.

[Business card walkthrough and format limits](docs/release-0.40.0.md)

## Message alerts

Select **Messaging > Settings > Message alert** or **Settings > Sounds & alerts > Message alert**. Press Right to preview, Centre to review, then Save. **#** opens options. Choose **No sound** to keep notifications visible or **Off** to suppress future incoming alerts.

[Keypad walkthrough and channel settings](docs/release-0.39.0.md)

## Android app shortcuts

From standby press **Right** to open Android apps with the default shortcuts. Tap **Centre** to launch an app or hold **Centre** to see its published shortcuts. Use **More > App shortcuts** if the phone intercepts a long press. Select an action to review it, then choose **Open**.

[Keypad walkthrough and Home access](docs/release-0.38.0.md)

## Music playback fix

**v0.37.0** fixes an Android 9-11 crash when starting playback. Test a bundled track under **Music player > Sony Ericsson**. [Playback checks on a muted emulator](docs/native-validation.md#music-playback-on-a-muted-emulator)

## Accept calls

![Managing the accepted list with the D-pad and simulated call screening](docs/accept-calls-0.37.0.gif)

Open **Settings > Calls > Manage calls > Accept calls**. Highlight **Only from list** and press **Right** to add numbers. On **All callers** or **None**, press **Right** for More and Test number.

Optional screening on Android 10 or later silences eligible calls and leaves them answerable. All callers is the default. [Setup, privacy and Android limits](docs/release-0.37.0.md)

## Voice control

![Voice name training, number review and headset answering using synthetic input](docs/voice-control-0.36.0.gif)

Open **Settings > General > Voice control > Voice dialling**. Pick a contact or type a number. Record a short name twice and save it. **Start** listens on request. Check the matched number before calling.

Enable **Volume +** to open the prompt by holding Volume Up on standby. **Magic word** adds a spoken phrase before the name. **Voice answer** offers Answer and Busy with confirmation on an unlocked incoming headset call. [Setup, privacy and limitations](docs/release-0.36.0.md)

## Video call

![Video number review, contact lookup and video shortcuts with simulated apps](docs/video-calls-0.35.0.gif)

Open **Organizer > Video call** to enter a number or search Contacts with the keypad. **Open** hands the reviewed number to the system dialer. Confirm video there if the dialer and carrier support it. The Sony in-call screen handles audio only.

**Video apps** lets you save up to six app shortcuts. Filter by typing the digits for an app name, confirm the app and press Centre to open it. Shortcuts never receive the number. See [keys and Android limits](docs/release-0.35.0.md).

## Remote control

![K770 Desktop, Media player and Presenter profiles with a simulated computer](docs/remote-0.34.0.gif)

Open **Entertainment > Remote control**. Highlight a profile and press **Help**, then **Try** to practise offline. D-pad directions move the pointer. Centre clicks. The number keys send the original desktop, media or presentation shortcuts.

To control a computer, select the profile, choose a paired computer and confirm its name and address. Back disconnects. Live use requires Android 9 or later and Bluetooth HID Device support. See [setup and keys](docs/release-0.34.0.md).

## Picture message settings

![MMS validity, download choices and acceptance filters](docs/mms-settings-0.33.0.gif)

Open **Messaging > Settings** to choose how long the carrier should retain outgoing picture and voice messages. Use **Accept messages** to silence advertisements or anonymous senders. Press Centre to toggle a mark and the right softkey to save.

Downloads start in **Always ask**. Automatic retrieval can incur data charges. It requires a successful manual download followed by approval of the SIM and server. See [MMS settings](docs/release-0.33.0.md) for roaming and carrier limits.

## Voice messages and contact lookup

![Voice message recording and recipient lookup with generated sound and sample contacts](docs/voice-0.32.0.gif)

Choose **Messaging > Write new > Voice message**. Select **Record**, then **Stop**. Press Centre to listen, **Record new** to try again, or **Down** for draft options. The first **Send** opens addressing. Only the final **Send** softkey on the recipient review submits the message.

In a picture message, choose **More > Add sound > From recorder**. The number editor now has a **Contacts** softkey. Search by keypad spelling or digits, then select the number to review.

See [voice messages](docs/release-0.32.0.md) for recording limits and cancellation.

## Camera and video

![Sony camera controls on Android with a simulated viewfinder](docs/camera-0.31.0.gif)

Open **Camera** and press **Allow** for preview access. Press **Up** or **Down** to switch between photos and video. **Center** captures or starts and stops a recording. **Left** and **Right** adjust brightness. Use volume or **7** and **9** to zoom. **0** shows shortcuts.

Open **Settings** with the right softkey to choose lens, size, effects and more. Movie audio starts off. In a picture message, choose **Camera** and then **Use** to attach the saved photo to the current slide.

See [the camera guide](docs/release-0.31.0.md) for recording limits and device requirements.

## Android alerts and recent apps

![Activity menu, Android alert counts and recent apps on the Android emulator](docs/events-0.30.0.gif)

- **F3, Left, Left** opens **New events**. Select **Android** with the right softkey to choose which apps can show counts. To start from an app, highlight it in **Android apps** and choose **More > App alerts**.
- **F3, Left** opens **Running apps**. The right softkey **Recent** offers a list of the last eight apps opened through K770 during this session.
- Both features start off. Android grants broad notification access. K770 uses notification metadata for counts and shows no message content. App badges appear in the Android list and grid.

See [the Activity menu guide](docs/release-0.30.0.md) for setup, access and privacy.

## Physical keys

![Testing a button and assigning the left softkey on the Android emulator](docs/keys-0.29.0.gif)

- From standby, press **Up** and choose **Physical keys**. With the default shortcuts, **Up, Up, Centre** takes you straight there. Holding **Menu** also opens launcher options.
- Open **Test keys** and press a button to see its Android code, scan code, action and repeats. Press **Back** to finish.
- Pick an action, choose **Change**, then press and release a spare button. Use **Up** and **Centre** to confirm. **Remove** clears one assignment. **Restore defaults** clears all custom key assignments.
- An external number pad works for dialing and entering text. Multiply types `*` and Add types `+`. The controls stay within the launcher and its built-in activities.

See [physical key setup](docs/release-0.29.0.md) for supported buttons and Android restrictions.

## File manager views and marking

![Changing File manager views and marking files on Android](docs/files-0.28.0.gif)

- In a populated folder choose **More > View mode** for either grid, the thumbnail list or the compact list. The launcher remembers your choice per folder.
- **More > Mark > Mark several** lets you select files with Centre. Use **More** to send them, copy or move them under **Manage file**, or request deletion.
- Press Centre on a video to open the internal player. **More > Open with** offers an Android viewer.

See [the File manager preview notes](docs/release-0.28.0.md) for permissions, transfer limits and cancellation.

## Music player

![Music player on the Android emulator](docs/music-0.27.0.gif)

- Open **Music player** and press Centre for **Now playing**. The first screen stays silent until you press **Play**. **Sony Ericsson** opens three bundled sounds. Choose **Allow** on the music menu to browse your Android audio library.
- In **Now playing**, press **More > Settings** for Play mode, Equalizer or Stereo widening. Select **Manual** in Equalizer, use Left and Right to select a band and Up and Down to adjust it. Press **Done** to save.
- Choose **Playlists > New playlist**, name the list and mark tracks with Centre. Press **Add** to save the selection.

See [the music preview notes](docs/release-0.27.0.md) for all playback keys and audio compatibility.

## Contacts

![Phonebook on the Android emulator](docs/phonebook-0.26.0.gif)

- Select **New contact** or choose **More > Edit contact**. Left and Right switch between five tabs. Press **Save** to submit changes.
- Highlight a contact and press Left or Right to switch numbers. Centre opens details. The left softkey calls the displayed number.
- On **New contact**, open **Options > Search** to type part of a number or one digit per letter. **Options > Groups** organizes contacts locally.

See [the phonebook preview notes](docs/release-0.26.0.md) for storage, permissions and device limits.

## Activity menu

Press **F3** or hold **Menu** and choose **Activity menu**. Aperture,
Clarity and Grid line now use the full window. The top row shows the
earlier layout and the bottom row shows the fix.

![Activity menu window comparison](docs/activity-0.25.0.png)

## Light, answering and connections

![Settings on the Android emulator](docs/connectivity-0.25.0.gif)

- **Organizer > Light** offers timed or continuous light while the page is open.
- **Settings > Calls > Handsfree > Answering mode** can add number keys, star and D-pad directions to the answer keys.
- **General > Voice control > Play caller name** can announce a matched contact when unlocked. This is off by default.
- In **Connectivity > Bluetooth**, open a device to see headset and stereo audio status. On carrier and network pages, press **Help** for guidance before opening Android settings.

See the [preview notes](docs/release-0.25.0.md) for permissions and limitations.

## Applications, Games and voice calls

![Adding one app to Applications and Games](docs/app-shortcuts-0.24.0.png)

Highlight an app in **Android apps** and press **More > Add to Applications**
or **Add to Games**. You can add it to both. Press **Select** to launch the
shortcut, or **More > Remove shortcut** to remove it from one menu.

![Voice calls and a simulated carrier response](docs/in-call-0.24.0.gif)

- Incoming calls use **Answer / Busy**. Press **#** to silence ringing.
- During a call use **End call / More**. Hold **C** to mute or unmute.
- Enter a carrier code such as `*102#` on standby. Press **Call**, choose
  the SIM when prompted and confirm with **Send**. Charges may apply.
  Android handles a single reply. Interactive menus are unsupported.

## Picture templates

![Picture templates on Android](docs/picture-messages-0.24.0.gif)

Open **Messaging > Templates**. **More > Preview** plays either original
presentation, including audio. **Edit template** on an original saves a
separate copy. **Use** creates a recipient-free picture draft.
See [controls, permissions and device limits](docs/release-0.24.0.md).

## Messaging, drafts and templates

![Drafts, templates and inbox on Android](docs/messages-0.23.0.gif)

- **Drafts > More > View** reads a draft without editing it. Press Left or Right to browse adjacent messages.
- **More > Save message > Templates** saves a titled copy. In **Templates**, press **Use** for the message type or **More** for Preview, Edit template and Delete.
- **Mark several** selects saved text drafts. The confirmation shows the number selected. Unfinished edits and multimedia drafts stay separate.
- Inbox remembers the sender and message as new rows arrive. Choose **SMS setup** if Android access is missing.

See [the controls and limits](docs/release-0.23.0.md).

## Calls and Time & cost

![Calls, history tabs, number actions and timers on the Android emulator](docs/calls-0.22.0.gif)

- Press **Calls** on standby. Use **Left** and **Right** for All, Missed,
  Dialled and Answered. **View** opens details and **More** offers actions
  for the selected number. Withheld numbers have no callback or draft actions.
- **Send message** opens an editable SMS. **Save number** starts a contact
  draft. **Edit before call** opens number entry. Only the Call key or a
  softkey labelled Call starts a call.
- **Settings > Calls > Time & cost** shows call timers, sent message counts
  and mobile data. Android history access needs approval. Counter resets
  leave Android records intact.

See [the controls and limits](docs/release-0.22.0.md).

## Applications and Android apps

![Opening Android apps, filtering and creating a folder with the keypad](docs/apps-0.21.0.gif)

Open **Organizer > Applications > Android apps** or press **Right** on
standby with the default shortcuts. FaceWarp and Photo Mate remain the first
two entries. In Applications and Games, use **More** for information about
a suite and its permissions.

- Type digits once per letter. For example, 946642 finds Zinnia. You can
  also type a name, initials or part of a package name with a keyboard.
- Select an app and press **More > Folders > New folder**. Enter a name
  using multi-tap, save, confirm **Add** and select **Open**. Folders and
  favourites refer to individual Android launcher activities. Deleting a
  folder leaves all apps installed.
- Press **Clear** to erase a digit. Each **Back** clears one level, from
  search to favourites to the folder and then the screen you opened from.
  Returning from another app keeps the same selection if still available.
- See [the release notes](docs/release-0.21.0.md) for limitations.

## Calculator, Stopwatch and Timer

![K770 utility screens on Android](docs/tools-0.20.0.gif)

Open **Organizer**. In Calculator use Left and Right to pick an operator, then press Select. In Stopwatch press New lap while running, then Stop to browse splits. In Timer type six digits and press Start to see the countdown on standby. See the [key guide and Android alert requirements](docs/release-0.20.0.md).

## Alarms

![Alarm list, tab motion and animated alert on Android](docs/alarms-0.19.0.gif)

Open **Alarms** and select a slot. Left and Right switch between time,
recurrence and signal settings on one tab and text, picture and silent
mode on the other. **Save turns the alarm on.** Press star on the alarm
list for Android access settings. See [alarm controls and limits](docs/release-0.19.0.md).

## Organizer

![Notes, Tasks and Calendar on Android](docs/organizer-0.18.0.gif)

Choose **Notes > More > Show in standby** on a saved note. In Calendar,
press **More > View week**, or open a day and choose **New appointm.**
Use Left and Right to switch between General and Details. Tasks can hold
a phone number and a reminder. See [keypad controls and reminder limits](docs/release-0.18.0.md).

## Display and animated themes

![Display on Android](docs/display-0.17.0.gif)

Open **Settings > Display > Wallpaper > Picture** for Camera album or
Pictures. In **Themes**, use **More > Information** to inspect a theme.
Imported GIF artwork can animate inside the menu, editor and popup screens.
See [the controls and compatibility limits](docs/release-0.17.0.md).

## File manager and picture playback

![Android File manager motion](docs/files-0.16.0.gif)

Use **Left/Right** to switch storage tabs and **More** on a folder for
sorting, Memory status and information. The selected GIF animates inside
the picture grid. Open **More > Edit in PhotoDJ** to edit a copy. In the
viewer, **Slide show** supports portrait, landscape, pause and hidden
controls. See [the controls and limits](docs/release-0.16.0.md).

## Physical keypad writing and menu animation

![Writing menu and language selection on Android](docs/writing-0.15.0.gif)

Use **Settings > General > Language > Writing language** to mark the modes
you use. In an SMS body or Organizer text field, hold **#** to switch modes
without inserting a space. In SMS, open **More > Writing options > Dictionary
(T9) > On** for local predictions. Try **43556** for Hello. **Up/Down**
cycles suggestions and **centre** accepts a word. Long focused labels now
scroll in the original menus, Settings tabs, Android app list and shared lists.

The predictions use original Sony language text, common words and your own
saved spellings. See [the controls and limits](docs/release-0.15.0.md).

## Animated setup and languages

![Keypad tutorials on Android](docs/setup-0.14.0.gif)

**Settings > General > Setup wizard > Basic setup** restores the original
key demonstrations and the five progress strips. **Phone language** offers
six Sony packs. **Flight mode** can show the original chooser at startup.
**Phone status** shows live Android readings. See the [preview notes](docs/release-0.14.0.md)
for the controls and Android-specific differences.

## Standby keypad and Security

![Keypad lock, phone panel, original tips and certificate viewer](docs/keypad-0.13.0.png)

- From standby press **Star** and then **Lock keys** on the right. Repeat to unlock. The optional **Settings > General > Security > Automatic keylock** guards against accidental launcher input after about 26.5 seconds. Android controls device security.
- Hold **0** for +, **1** for voicemail review, **2 through 9** for Contacts by initial, or **#** to choose a ringer mode. Type a number and press **More** to start a new contact or message. **Clear** deletes a digit. One **Back** clears the number.
- Open **Settings > General > Setup wizard > Tips and tricks** for [nine original pages](fidelity/tips-native.md). **Security > Certificates** shows the [factory certificate catalog](fidelity/keypad-native.md) as historical records only.

## Menu animation and keypad shortcuts

![K770 launcher menu motion](docs/motion-0.12.0.gif)

Open **Menu** and pause on an icon to see its corners pulse. Use the D-pad to move the frame. In **Settings**, press Left or Right to switch tabs. **Messaging > Write new** shows the moving divider and highlight. [Animation measurements and limits](fidelity/menu-motion.md)

- In **Settings > Calls > Speed dial**, assign a contact to a digit. In standby, press the digit and then **Call** to review the saved number. Press **Call** again to dial.
- In a File manager folder, type on the keypad to search by name. Press Back to clear the filter. **More > Sort by** keeps the selected file in view.

## Try a theme before applying it

![Theme preview, Clarity, brightness and SMS selection](docs/display-0.11.0.png)

In **Settings > Display > Themes**, choose a bundled theme or browse for a Sony Ericsson .thm file. Use **Left** and **Right** to preview standby, the main menu, Display and three messaging screens. Press **0** for a full-screen view. In full screen, the arrows keep browsing and a softkey or Back brings back the controls.

If the theme supplies wallpaper, **Up** or **Down** switches between Android home only and home plus lock screen. **Set** applies it. A theme without wallpaper keeps the current picture. [Display controls](fidelity/display-native.md) also cover picture framing and animated wallpaper.

## Clock, contacts and messaging

![Time and date editors, phonebook and SMS review options](docs/clock-0.10.0.png)

- **Settings > General > Time & date** opens the [Sony clock editors](fidelity/settings-native.md). Change fields with the D-pad or type digits. Press **Format** to customize the clock or date on standby. Press **#** for automatic time and access settings.
- In Contacts, press a number key to jump by initial. Choose **More > Send contact > As text message** to draft a text containing the name and preferred number. Add the recipient yourself.
- In a text message, the phone number editor and Send message review both have **More** menus. Edit the number or body, remove the recipient, or choose a contact. Only the displayed **Send** softkey dispatches the message.

## Activity menu and File manager

![My shortcuts, Internet, File manager and Demo tour](docs/activity-0.9.0.png)

- **F3** or **hold Menu > Activity menu** opens [My shortcuts](fidelity/activity-native.md). Press Up for New shortcut. Select browses the Sony menu and the right softkey chooses Android apps. Move or delete an existing shortcut with More.
- Left and Right change tabs. **Settings > General > New events** chooses the panel or a pop-up for supported foreground alerts.
- In File manager, Left and Right switch between All files, Memory Stick and Phone memory. Existing media folders appear with their original icons. The [Demo tour](fidelity/demo-native.md) is available under Entertainment and My shortcuts.

## Physical shortcuts and Android apps

![Standby shortcuts, Android app grid, File manager and wallpaper adjustment](docs/shortcuts-0.8.0.png)

- **Settings > General > Shortcuts** edits the four standby directions. Browse the original Sony desktop with **Edit**. Use **Select** to enter a folder or the right softkey **Shortcut** to assign the highlighted target. **More** also offers installed Android apps, the full catalog, launcher options, None and Reset key.
- Standby **Right** opens the Android app list by default. **More > Grid view** switches to a 12-icon layout. Choose **List view** to switch back. Use the keypad to filter names, **\*** and **#** to switch pages, and Back to clear a search. Hold Menu to reach launcher options even if all four keys are reassigned.

## Display, storage and sounds

![Themes, Aperture desktop, Clarity standby and Grid line settings on the API 36 emulator](docs/display-0.7.0.png)

- **Settings > Display > Themes** previews and applies the four bundled themes or a local Sony .thm. Use Left and Right to inspect each preview. Use Up and Down to choose Android home plus lock or home only. See [theme support](fidelity/display-native.md).
- **Wallpaper > Picture** opens the Sony picture grid. In a picture preview, press **5** to adjust framing, **\*** or **#** to zoom, the D-pad to pan and **0** to reset. Done returns to the preview. Only Set applies the change. **Application > K770 live wallpaper** enables animation outside the launcher after Android confirmation. Set the [start-up screen, screen saver, clock and line names](fidelity/idle.md) on the same Display tab.
- **File manager > All files access** requests permission for shared volumes. **Choose folder** is the narrower alternative. Open a theme or use **More > Use as** on a picture. See [File manager](fidelity/files-native.md).
- [Original sounds](fidelity/sounds-native.md) include key feedback choices, ringtone and message alert previews. Key feedback starts off.

## Included

- Original VanillaGlow theme TAR, 51-frame standby GIF, wallpapers, purple selection frame, TrueType fonts, menu XML and compressed English LNG.
- Original MAIN symbol lookup tables and image records: all 300 menu label symbols and 102 menu icon symbols resolve to actual original resources. The complete 1,926-record icon bank also supplies status images.
- Recovered twelve-cell menu order, initial Messaging focus, exact settled icon rectangles, linear horizontal wrap, vertical stride and numeric accelerators.
- Original nested menus and five Settings tabs, saved navigation/focus, physical softkeys and original information text.
- Native phone, contacts, call history and in-call UI backed by Android Telecom; native SMS folders/composer/reader backed by Android's SMS provider and modem. Default phone/SMS roles require Android consent.
- Native music/video playback, named playlist editing/sorting, stopped queue restoration, recording, image browsing, Camera2 photo and video capture, PhotoDJ editing and embedded browsing. Restoring a saved queue never starts playback.
- Native notes, tasks, calendar, calculator, stopwatch, timer, alarms and encrypted Code memo.
- [Area info](fidelity/area-native.md) with a local three-digit channel directory and saved preferences. No live cell broadcasts or changes to emergency alerts.
- Native RSS2/Atom subscriptions, explicit refresh, cached articles and read state.
- Seven original named profiles with saved volume/silent/vibration values, rename, reset, and explicit Apply with real readback. Initial/reset values are the labeled captured Android baseline; complete Sony firmware defaults remain unknown.
- Native SMS settings for delivery reports, app-only service-centre/voicemail overrides, and incoming-alert On/Off. These do not modify SIM/carrier provisioning.
- Corrected nested title colors, sampled single-line menu spacing, and original small input artwork for Notes, contact names, and alarm text. Physical multiline editing keeps the cursor visible and moves through wrapped rows.
- Native system controls with actual readback and optional user-approved Shizuku access. If an OEM ROM cannot start the separate service, a direct settings compatibility connection is attempted; its [supported values and limits](fidelity/settings-native.md) are explicit. Required Android permission and role dialogs remain platform boundaries.
- Android apps catalog with component-specific launching, multilingual keypad search, folders, favourites and app information.
- Native shared-volume and scoped file browsing, create/rename/delete, previews, Copy/Cut/Paste with destination readback verification and cooperative cancellation; sharing and unsupported-format viewers are explicit secondary Android boundaries.

- SMS and MMS contact lookup, picture and recorded voice MMS drafts and explicit transport, plus Email accounts, local folders and explicit TLS mail operations. Carrier and server compatibility depend on the device and account.
- MusicDJ uses the four original MIDI banks. VideoDJ supports a local timeline and silent AVC/MP4 export. The Android export differs from the original 3GP output.
- Games and Applications open the bundled Java ME catalogs. Applications also links to installed Android apps. See [the adapter notes](fidelity/jme-native.md) for missing features and Photo Mate compatibility changes.

The full shell remains **incomplete**. Original commands, font rasterization, compositing, transitions and dynamic visibility still need work. The zero-delay original GIF currently assumes 50 ms per frame. See [application coverage](fidelity/app-scope/README.md), [validation](docs/native-validation.md) and [the fidelity contract](fidelity/README.md).

## Physical controls

| Screen | Keys |
| --- | --- |
| Standby | Centre or right softkey: original main menu; left softkey: native Calls; Call/digits: native number entry |
| Main menu | Arrows: original wrap rules; centre/left softkey: select; `1…9,*0#`: original cell selection and activation; Back: standby |
| Lists | Up/Down: selection; centre/left softkey: open; Back: previous menu |
| Settings tab pages | Left/Right: original tabs; Up/Down: rows; right softkey: original Info when present; Back: main menu |
| Android apps | Type name/T9 digits: filter; centre: launch; right softkey: shortcuts, favourites, folders, info and refresh |
| Qin F22 | Menu operates the left softkey. Hold Menu for options. Back or Escape navigates back. F2 or the mapped right softkey opens the displayed action. |
| Anywhere | End: hang up/standby; F1/F2 or Soft Left/Right: softkeys |

Standby Right opens Android apps; Left opens native Messages; Down opens native Contacts; Up opens launcher options. These shortcut assignments are Android adaptations. Menu acts on release, so holding it cannot first activate Send or Call. Press Back once to navigate. It never doubles as the right softkey. Options can map additional physical buttons and open Android's default Home selection. Android may consume Home, End, call or vendor keys before the launcher receives them; verify the actual Qin handset.

Bottom labels and menu entries also accept touch. Original phone screens retain their LCD geometry instead of reflowing into Android widgets.

## Build and install

Android 8/API26 minimum; SDK35, JDK17+, installed Gradle9.5 and AGP9.3.1. Official Shizuku API/provider 13.1.5 support optional privileged access; no native libraries or firmware runtime. Local build only, no GitHub Actions.

From the standalone launcher checkout, build with the included prepared Java ME suites.

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\Build-Launcher.ps1
powershell.exe -NoProfile -ExecutionPolicy Bypass -File .\Install-Launcher.ps1 -Serial YOUR_DEVICE_SERIAL
```

In the full emulator workspace, run `python jme-native-tests/prepare_originals.py` from its root first, then run these commands from `android-launcher`. The standalone checkout uses `native-shell/bundled-suites` and does not require the emulator.

APK: `../artifacts/android-launcher/native-shell/outputs/apk/debug/native-shell-debug.apk`. Open **K770 Native Launcher**, press Menu → Choose Home launcher, and select it. Installed application ID is `dev.k770.launcher`; the development APK updates the old prototype when signed with the same local debug key.

Use `Install-Launcher.ps1 -Serial SERIAL -Tests` on a disposable Android emulator to install and run the native regression suite. Separate resource and disposable SAF fixture runners are documented in [validation](docs/native-validation.md).

## Download and provenance

[GitHub Releases](https://github.com/szakala-maka/sony-ericsson-launcher/releases) contain locally compiled, debug-signed APKs and SHA-256 sums. The repository and release downloads are public.

[Original resources](fidelity/resources.md), [symbol linkage](fidelity/resource-linker/report.md), [desktop geometry](fidelity/desktop-behavior/README.md), [native navigation](fidelity/native-navigation/README.md), [artwork/GIF](fidelity/native-artwork.md), and [Android boundary](fidelity/native-bridge.md) describe source identities, recovered formats and limitations. Original resource bytes and provenance manifests are bundled in `native-shell/src/main/assets/sony/`. Executable firmware, the emulator, signing keys, SDKs and research device data are not included.
