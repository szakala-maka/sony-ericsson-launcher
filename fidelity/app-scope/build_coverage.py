"""Bounded, source-only native application census. Python 3.12 stdlib; no builds/devices.

Run with --project-root <root>, optionally --check (read-only reproducibility).
Writes exclusively beside this script. Rules below are explicit reviewed judgments,
not a claim that regexes or a menu declaration establish working application code.
"""
from __future__ import annotations

import argparse
from collections import Counter
import hashlib
import json
from pathlib import Path
import re
import sys
import xml.etree.ElementTree as ET

BASE = "android-launcher/native-shell/src/main/"
JAVA = BASE + "java/dev/k770/nativeui/"
MENU = BASE + "assets/sony/fs/tpa/preset/system/menu/menu.ml"
REGISTRY = "research/offline-feature-inventory/registry.json"
OUT = "android-launcher/fidelity/app-scope"
MAX_FILE = 8 * 1024 * 1024
MAX_TOTAL = 32 * 1024 * 1024
MAX_FILES = 460
NATIVE = "native_functional_backend_implemented"
MENU_ONLY = "original_menu_only"
UNAVAILABLE = "explicit_unavailable_or_unsupported"
REDIRECT = "external_android_redirect"
UNKNOWN = "unverified"
CATEGORIES = [NATIVE, MENU_ONLY, UNAVAILABLE, REDIRECT, UNKNOWN]


class Audit:
    def __init__(self, root):
        self.root = root.resolve(strict=True)
        self.pins = {}
        self.cache = {}

    def path(self, rel):
        p = self.root / rel
        if not p.resolve().is_relative_to(self.root):
            raise ValueError(f"Outside project: {rel}")
        return p

    def read(self, rel):
        if rel not in self.cache:
            if self.path(rel).stat().st_size > MAX_FILE:
                raise ValueError(f"File bound exceeded before read: {rel}")
            data = self.path(rel).read_bytes()
            if len(data) > MAX_FILE:
                raise ValueError(f"File bound exceeded: {rel}")
            self.pins[rel] = {"path": rel, "bytes": len(data), "sha256": hashlib.sha256(data).hexdigest()}
            if len(self.pins) > MAX_FILES or sum(p["bytes"] for p in self.pins.values()) > MAX_TOTAL:
                raise ValueError("Input census bounds exceeded")
            self.cache[rel] = data.decode("utf-8-sig")
        return self.cache[rel]

    def evidence(self, rel, needle=None):
        text = self.read(rel)
        if needle is None:
            return {"path": rel}
        if needle not in text:
            raise ValueError(f"Reviewed source anchor missing: {rel}: {needle}")
        return {"path": rel, "line": text[:text.index(needle)].count("\n") + 1, "anchor": needle}


def build(a):
    registry = json.loads(a.read(REGISTRY))
    menu_text = a.read(MENU)
    original = "research/offline-feature-inventory/menu-00.xml"
    a.read(original)
    if a.pins[MENU]["sha256"] != a.pins[original]["sha256"]:
        raise ValueError("Bundled actual menu differs from original inventory bytes")
    if a.pins[MENU]["sha256"] != registry["original_menu_source"]["sha256"]:
        raise ValueError("Original menu provenance hash mismatch")
    if "<!DOCTYPE" in menu_text.upper() or "<!ENTITY" in menu_text.upper():
        raise ValueError("External XML declarations refused")
    root = ET.fromstring(menu_text)
    if sum(1 for _ in root.iter()) > 5000:
        raise ValueError("XML node bound exceeded")
    host = a.read(JAVA + "NativeLauncherActivity.java")
    registration = r"sonyApps\.add\(new dev\.k770\.nativeui\.(\w+\.Sony\w+App)\(sonyUi\)\);"
    direct = host.replace("\r\n", "\n")
    for field,impl in (("organizer","organizer.SonyOrganizerApp"),("idle","idle.SonyIdleApp"),("sounds","sounds.SonySoundsApp"),("keypad","keypad.SonyKeypadApp")):
        direct=direct.replace(f"{field}=new dev.k770.nativeui.{impl}(sonyUi);\n            sonyApps.add({field});",
                              f"sonyApps.add(new dev.k770.nativeui.{impl}(sonyUi));")
    direct = direct.replace("jme.SonyJmeApp(sonyUi,menuPins,bridge)", "jme.SonyJmeApp(sonyUi)")
    order = re.findall(registration, direct)
    if len(order) != host.count("sonyApps.add("):
        raise ValueError("Unreviewed registration form")
    expected_order = ["phone.SonyPhoneApp", "email.SonyEmailApp", "mms.SonyMmsApp", "area.SonyAreaApp", "push.SonyPushApp", "signature.SonySignatureApp", "messages.SonyMessagesApp",
                      "rss.SonyRssApp", "imaging.SonyImagingApp", "musicdj.SonyMusicDjApp", "videodj.SonyVideoDjApp",
                      "jme.SonyJmeApp", "media.SonyMediaApp", "codememo.SonyCodeMemoApp", "organizer.SonyOrganizerApp",
                      "files.SonyFilesApp", "profiles.SonyProfilesApp", "display.SonyDisplayApp", "idle.SonyIdleApp", "sounds.SonySoundsApp", "shortcuts.SonyShortcutsApp", "activity.SonyEventsApp", "demo.SonyDemoApp", "keypad.SonyKeypadApp", "security.SonyCertificatesApp", "tips.SonyTipsApp", "status.SonyStatusApp", "counters.SonyCountersApp", "light.SonyLightApp", "bluetooth.SonyBluetoothApp", "remote.SonyRemoteApp", "answer.SonyAnswerApp", "connections.SonyConnectionsApp", "settings.SonySettingsApp"]
    if order != expected_order:
        raise ValueError("Module precedence changed; review exact-ID ownership")
    for rel in sorted(a.path(JAVA).rglob("*.java")):
        a.read(rel.relative_to(a.root).as_posix())
    for name in ["email", "jme", "phone", "messages", "settings", "media", "organizer", "files", "imaging", "codememo", "rss", "profiles"]:
        a.read(f"android-launcher/fidelity/{name}-native.md")
    for rel in ["android-launcher/native-shell/build.gradle", "jme-native-tests/inspect_originals.py",
                "jme-native-tests/prepare_originals.py", "android-launcher/fidelity/mms-native-tests/README.md",
                "android-launcher/fidelity/build_musicdj_pack.py", BASE + "AndroidManifest.xml", "docs/k770-offline-functions.md",
                "docs/k770-offline-feature-inventory.md", "research/offline-feature-inventory/static-app-resources.json",
                "research/offline-feature-inventory/photomate.json", "research/offline-feature-inventory/game-java.json",
                "android-launcher/fidelity/shell-device-tests.md", "android-launcher/docs/native-validation.md"]:
        a.read(rel)
    manifest = a.read(BASE + "AndroidManifest.xml")
    E = a.evidence
    HOST = E(JAVA + "NativeLauncherActivity.java", 'for(SonyApp app:sonyApps)if(app.open(')
    DISPATCH = E(JAVA + "NativeLauncherActivity.java", "openSonyApp(action.entryId,new Bundle())")
    FALLBACK = E(JAVA + "NativeLauncherActivity.java", 'This firmware application has not been implemented')
    MODULES = {
        "light": ("light/SonyLightApp.java", ["light/CameraLightBackend.java","light/LightSession.java"]),
        "remote": ("remote/SonyRemoteApp.java", ["remote/RemotePeers.java", "remote/RemoteLink.java", "remote/AndroidRemoteLink.java", "remote/RemoteReports.java", "remote/RemoteProfile.java", "remote/RemoteLabels.java", "remote/RemoteView.java"]),
        "bluetooth": ("bluetooth/SonyBluetoothApp.java", ["bluetooth/AndroidBluetoothBackend.java"]),
        "answer": ("answer/SonyAnswerApp.java", ["answer/CallerAnnouncer.java","phone/InCallPanel.java","phone/SonyInCallService.java"]),
        "connections": ("connections/SonyConnectionsApp.java", ["connections/NetworkSnapshot.java","connections/SystemPage.java"]),
        "phone": ("phone/SonyPhoneApp.java", ["phone/PhoneData.java", "phone/SonyInCallService.java", "phone/SpeedDial.java", "phone/CallHistory.java", "phone/CallHistoryView.java", "phone/CallHistoryLabels.java", "phone/ContactPanel.java", "phone/ContactCard.java", "phone/ContactCardView.java", "phone/ContactLabels.java", "phone/ContactFieldView.java", "phone/ContactMedia.java", "phone/ContactCardStore.java", "phone/ContactGroups.java", "phone/GroupStore.java", "phone/ContactFinder.java", "phone/VideoPanel.java", "phone/VideoCallLabels.java", "phone/VideoCallView.java", "phone/VideoDialer.java", "phone/CommandPanel.java", "phone/CommandView.java", "phone/CommandStore.java", "phone/CommandMic.java", "phone/CommandLabels.java", "phone/VoicePrint.java", "phone/InCallPanel.java"]),
        "counters": ("counters/SonyCountersApp.java", ["counters/AndroidCounters.java", "counters/CounterTotals.java"]),
        "email": ("email/SonyEmailApp.java", ["email/EmailStore.java", "email/EmailEngine.java", "email/EmailTransport.java", "email/EmailMime.java"]),
        "mms": ("mms/SonyMmsApp.java", ["mms/MmsBackend.java", "mms/MmsPolicy.java", "mms/MmsNetwork.java", "mms/MmsSettingsLabels.java", "mms/MmsSettingsView.java", "mms/MmsStatusReceiver.java", "mms/MmsOperations.java", "mms/MmsStore.java", "mms/MmsPdu.java", "mms/MmsTransferProvider.java", "messages/MmsDeliverReceiver.java",
            "mms/VoicePanel.java", "mms/VoiceView.java", "mms/VoiceLabels.java", "mms/VoiceCapture.java",
            "mms/VoiceRecorder.java", "mms/VoiceClip.java", "messages/MmsRecipientPicker.java", "messages/MessageContacts.java"]),
        "musicdj": ("musicdj/SonyMusicDjApp.java", ["musicdj/MusicComposition.java", "musicdj/MusicMidi.java", "musicdj/OriginalMusicPatterns.java", "musicdj/MusicStore.java"]),
        "videodj": ("videodj/SonyVideoDjApp.java", ["videodj/VideoDjTimeline.java", "videodj/VideoDjRenderer.java", "videodj/VideoDjEncoder.java", "videodj/VideoDjStore.java", "videodj/VideoDjPreviewActivity.java"]),
        "jme": ("jme/SonyJmeApp.java", ["jme/JmeActivity.java", "jme/JmeRuntime.java"]),
        "signature": ("signature/SonySignatureApp.java", ["signature/SignatureStore.java", "signature/SignatureDisplay.java"]),
        "push": ("push/SonyPushApp.java", ["push/PushPolicy.java", "push/PushStore.java", "push/PushReceiver.java", "push/ServiceIndication.java"]),
        "area": ("area/SonyAreaApp.java", ["area/AreaStore.java"]),
        "messages": ("messages/SonyMessagesApp.java", ["writing/WritingSession.java","writing/WritingPanel.java","writing/WordIndex.java","KeypadLetters.java","SonyEditor.java","messages/MessageRepository.java", "messages/SmsAccess.java"]),
        "imaging": ("imaging/SonyImagingApp.java", ["imaging/NativeCameraActivity.java", "imaging/NativePhotoActivity.java", "imaging/NativeBrowserActivity.java", "imaging/ImagingStore.java",
            "imaging/CameraSession.java", "imaging/CameraControls.java", "imaging/CameraConfig.java", "imaging/CameraMovie.java",
            "imaging/CameraOption.java", "imaging/CameraPanel.java", "imaging/CameraLabels.java", "imaging/CameraView.java"]),
        "media": ("media/SonyMediaApp.java", ["media/MediaLibrary.java", "media/SonyPlaybackService.java", "media/NativeRecorder.java", "media/MusicLibraryView.java", "media/NowPlayingView.java", "media/MusicOptions.java", "media/MusicMoreView.java", "media/MusicLabels.java", "media/EqualizerView.java", "media/MusicSound.java", "media/SessionEffects.java", "media/TrackIdPanel.java", "media/TrackIdView.java", "media/TrackIdLabels.java", "media/SongLibrary.java", "media/SongMic.java", "media/SongDecoder.java", "media/SongPrint.java", "media/SongIndex.java","RadioApps.java","media/RadioPanel.java","media/RadioView.java","media/RadioChannels.java","media/RadioLabels.java","media/TrackSearch.java","media/TrackFinder.java","media/TrackSearchLabels.java"]),
        "organizer": ("organizer/SonyOrganizerApp.java", ["organizer/OrganizerStore.java", "organizer/OrganizerAlarms.java",
            "organizer/PlannerFields.java","organizer/NotesView.java","organizer/NotesViewLayout.java",
            "organizer/AlarmPanel.java","organizer/AlarmView.java","organizer/AlarmFace.java","organizer/AlarmActivity.java",
            "organizer/PocketCalculator.java","organizer/CalculatorView.java","organizer/StopwatchView.java","organizer/TimerView.java",
            "organizer/AlarmTone.java","idle/AlarmPictures.java","organizer/CalendarView.java","organizer/OrganizerData.java","organizer/OrganizerLogic.java"]),
        "display": ("display/SonyDisplayApp.java", ["display/ThemeStore.java","display/ThemeSkin.java","display/ThemeAnimation.java","display/WallpaperArt.java","display/SonyWallpaperService.java","NativeArtwork.java","swf/StandbyMovie.java","swf/DesktopMovie.java"]),
        "idle": ("idle/SonyIdleApp.java", ["idle/IdlePictures.java","idle/IdleStandby.java","idle/IdleLabel.java"]),
        "sounds": ("sounds/SonySoundsApp.java", ["sounds/AndroidTones.java","sounds/SoundPlayback.java","sounds/SoundCatalog.java"]),
        "files": ("files/SonyFilesApp.java", ["files/SafFiles.java", "files/FilesTransfer.java","files/LocalFiles.java","files/AndroidFiles.java","files/FilesShareProvider.java","files/PictureBrowser.java","files/PictureCanvas.java","files/PictureMotion.java","files/FilesSession.java","files/StorageLocations.java","files/MemoryStatus.java","files/MemoryStatusScan.java","files/FolderView.java","files/FolderLayouts.java","files/FileListView.java","files/FileOptionsView.java","files/FileOptionsLabels.java","files/FilesBatch.java","files/VideoThumbnail.java","files/SoundLabels.java","files/SoundSource.java","files/SoundEngine.java","files/SoundPanel.java","files/FileNameMatch.java","files/FileTreeSearch.java","files/FindLabels.java","files/FindFiles.java"]),
        "activity": ("activity/SonyEventsApp.java", ["activity/ActivityMenu.java","activity/ShortcutList.java","activity/EventFeed.java","activity/AlertSettings.java","activity/AppAlertService.java","activity/RecentApps.java"]),
        "keypad": ("keypad/SonyKeypadApp.java", ["keypad/KeyGuard.java","StandbyDial.java","keypad/HardwareKeys.java","keypad/KeySetup.java"]),
        "security": ("security/SonyCertificatesApp.java", []),
        "status": ("status/SonyStatusApp.java", ["status/AndroidStatus.java"]),
        "tips": ("tips/SonyTipsApp.java", ["tips/TipsBook.java"]),
        "demo": ("demo/SonyDemoApp.java", ["demo/DemoActivity.java","demo/DemoSession.java"]),
        "shortcuts": ("shortcuts/SonyShortcutsApp.java", ["NativeNavigation.java","NativeAndroidBridge.java","MenuMotion.java","NativeTabs.java"]),
        "settings": ("settings/SonySettingsApp.java", ["settings/MobileCounters.java","writing/WritingSettings.java","PhoneLanguage.java","SonyLanguagePack.java","settings/BasicSetup.java","setup/SetupArtwork.java","settings/FlightMenu.java","settings/SettingsBackend.java", "settings/SettingsUserService.java", "settings/DirectSettingsService.java", "settings/ShizukuSettings.java", "settings/SettingsPolicy.java"]),
        "codememo": ("codememo/SonyCodeMemoApp.java", ["codememo/CodeMemoVault.java", "codememo/AndroidCodeMemoStore.java", "codememo/AtomicCodeMemoFile.java"]),
        "rss": ("rss/SonyRssApp.java", ["rss/RssParser.java", "rss/RssHttp.java", "rss/RssStore.java", "rss/RssCodec.java"]),
        "profiles": ("profiles/SonyProfilesApp.java", ["profiles/ProfileModel.java", "profiles/ProfileStore.java", "profiles/ProfileApply.java", "profiles/AndroidProfileDevice.java", "settings/NativeSettingAccess.java"]),
    }
    module_reports = []
    for implementation in order:
        key = implementation.split(".")[0]
        front, backs = MODULES[key]
        args = "sonyUi,menuPins,bridge" if key == "jme" else "sonyUi"
        module_reports.append({"module": key, "registered_in_source": True,
            "registration_evidence": E(JAVA + "NativeLauncherActivity.java", f"new dev.k770.nativeui.{implementation}({args})"),
            "frontend": E(JAVA + front), "backends": [E(JAVA + p) for p in backs],
            "manifest_reviewed": BASE + "AndroidManifest.xml",
            "device_function_verified": False,
            "qualification": "Source implementation only; primary Canvas UI and Android backend are adaptations. Constructor success and live operation require runtime evidence."})

    # Exact original-ID judgments. Category refers to the stated implemented subset;
    # named-operation parity is separate so adaptations cannot silently close it.
    rules = {}
    def rule(ids, category, module, behavior, limits, parity="partial", reason="unfinished_native_port"):
        for id_ in ids.split():
            if id_ in rules:
                raise ValueError(f"Duplicate rule: {id_}")
            front, backs = MODULES[module]
            rules[id_] = {"classification": category, "module": module,
                "implemented_behavior": behavior, "remaining_or_runtime_limits": limits,
                "original_function_parity": parity, "gap_kind": reason,
                "evidence": [HOST, E(JAVA + ("sounds/SoundCatalog.java" if module=="sounds" else front), '"' + id_ + '"')] + [E(JAVA + b) for b in backs]}

    rule("Msg_Sett_WapPush Msg_Sett_WapPush_AllowPush Msg_Sett_WapPush_AcceptFrom", NATIVE, "push",
         "Private sender list, acceptance policy and opt-in passive service indication inbox.",
         "Requires default SMS role and Android delivery. Bounded SI subset only. No link execution or live carrier qualification.")
    rule("Msg_Sett_Unified_Signature", NATIVE, "signature", "Create, select, edit, preview and remove one local text signature. Explicit insertion in SMS Templates.",
         "Static preview. No implicit modification of outgoing data.")
    rule("Msg_Sett_Unified_ValidityPeriod Msg_Sett_Unified_Filter Msg_Sett_Unified_AutoDownload", NATIVE, "mms",
         "MMS validity, ad and anonymous filters, manual retrieval or approved automatic carrier downloads.",
         "No SMS expiry override. Filtered items stay private for review. Automatic downloads require explicit server and SIM approval and a known cellular state. No live carrier verification.")
    rule("Msg_Sett_Unified_Layout Msg_Sett_Unified_ResizeMode Msg_Sett_Unified_CreationMode", NATIVE, "mms",
         "Local MMS text position, import picture scaling and compatibility limits.", "Native image policy, carrier and firmware limits unverified.")
    rule("Msg_Sett_CB Msg_Sett_CB_Subscriptions", NATIVE, "area", "Local channel directory with add, lookup, edit, mark, information and confirmed removal.",
         "No broadcast receiver, modem configuration, live messages or emergency alert changes.")
    rule("Msg_Sett_CB_Reception Msg_Sett_CB_CellInfo Msg_Sett_CB_Language", UNAVAILABLE, "area",
         "Persistent launcher-only preferences with original radio and language controls.",
         "System cell broadcast configuration is unavailable. These preferences have no effect on radio delivery.")
    rule("Games Applications", NATIVE, "jme", "Two suites per list launch a dedicated activity with a DEX loader and local MIDP adapters. More shows suite details and permissions. Independent Android shortcuts appear below the built-in entries.",
         "Requires prepared original suites. No general installer, arbitrary JAR support, verified Android execution or suite completion. Camera, messaging and networking are blocked.")
    for id_ in ("Games", "Applications"):
        rules[id_]["evidence"].extend([DISPATCH, E(JAVA + "jme/SonyJmeApp.java", "ui.activity.startActivity"),
                                      E(JAVA + "AppMenuPins.java", "toggle("), E(JAVA + "jme/JmeActivity.java", "new DexClassLoader"),
                                      E(BASE + "AndroidManifest.xml", ".jme.JmeActivity")])
    rules["Applications"]["evidence"].extend([
        E(JAVA + "jme/SonyJmeApp.java", "AndroidAppsFromApplications"),
        E(JAVA + "NativeLauncherActivity.java", "AndroidAppsFromApplications"),
        E(JAVA + "AppActions.java", "apps.startShortcut("),
        E(JAVA + "AppActionPanel.java", "AppActions.query("),
        E(JAVA + "AppFolders.java", "android-app-folders"),
        E(JAVA + "AppSearch.java", "int rank(String query)")])
    rule("MidiComposer", NATIVE, "musicdj", "Four-lane block editor, pattern bank reader, tempo, local save/open, MIDI conversion, playback and document export.",
         "Requires packed patterns and Android media support. Imported MIDI compatibility, audible output, timing and original save parity remain unverified.")
    rule("VideoDJ", NATIVE, "videodj", "Picture, video and text timeline with editing, project storage, preview and silent MP4 encoding/export.",
         "No soundtrack. Android picker, codec support, saved project recovery, output playback and original transitions require qualification.")
    rule("Msg_Email_WriteNew Msg_Email_Inbox Msg_Email_Drafts Msg_Email_Outbox Msg_Email_SentItems Msg_Email_SavedItems Msg_Email_Settings", NATIVE, "email",
         "Local account settings, encrypted store, folders, drafts, reader, explicit SMTP submission and bounded IMAP/POP3 retrieval over TLS.",
         "Password authentication and bounded text MIME. No OAuth, attachment retrieval, push or full sync. Keystore, provider compatibility and delivery unverified.")
    rule("Msg_Email_AutoConfig", UNAVAILABLE, "email", "Manual setup guidance only.", "No automatic provider discovery.", "not_implemented")
    rule("Msg_Email_Debug", UNAVAILABLE, "email", "Displays local account and message counts.", "No diagnostic connection or verified Sony debug semantics.", "unverified")
    rule("Msg_Sett_MMS", NATIVE, "mms", "Local layout and message-size preferences, access to private drafts and inbox.",
         "Manual downloads by default. Carrier provisioning, supported parts and role restrictions apply.")
    rule("Msg_Sett_MMS_Profile", UNAVAILABLE, "mms", "SIM status and optional Android APN settings handoff.",
         "No native MMS profile editor. Carrier provisioning is external.", "not_implemented")
    rule("AllowedCallers_Id", NATIVE, "phone",
         "Private accepted list with contact lookup, keyed number entry, eligibility preview and optional Android call screening.",
         "Android 10+ can silence eligible calls with the screening role. Calls remain answerable. Delivery and OEM ringing behavior unverified.")
    rule("VoiceControl_VoiceDial_Id VoiceControl_AnswerCalls_Id VoiceControl_MagicWord_Id VoiceControl_EraseAll_Id", NATIVE, "phone",
         "Private voice templates, number review, two-stage magic word sessions, headset answer or reject with confirmation and local deletion.",
         "Explicit short foreground recordings only. Voice names store number snapshots. Audio capture, headset routing and recognition accuracy need hardware checks.")
    rule("MultimediaTelephony", NATIVE, "phone", "Sony video call number entry, contact search, dialer review and local video app shortcuts.",
         "Only the explicit external system dialer receives a number. Video depends on the dialer and network. No native video streams. Video apps open without recipient data.")
    rule("SpeedDial", NATIVE, "phone", "Nine private number snapshots with contact selection, replacement, deletion and digit plus Call review.",
         "Contacts permission for the picker. Saved numbers do not track provider edits. An additional explicit Call is required.")
    rule("Phonebook", NATIVE, "phone", "Provider phonebook with five-tab editor, field reader, multiple numbers, keypad search, local groups, personal business card, selective vCard import and export, read-only SIM lists, sort preferences and confirmed deletion.",
         "Requires access. Editor targets one writable raw contact. Picture and ringtone use Android Contacts. SIM browsing requires Android 12 and provider support. Copies require explicit Save. Voice commands use local templates. Provider mutations unverified on hardware.")
    rules["Phonebook"]["evidence"].extend([E(JAVA + "phone/ContactPanel.java", "source.save(card.copy()"),
                                          E(JAVA + "phone/ContactCardStore.java", "resolver.applyBatch"),
                                          E(JAVA + "phone/VCardPanel.java", "VCardCodec.encode(fields.selected())"),
                                          E(JAVA + "phone/VCardPanel.java", "VCardCodec.read(input)"),
                                          E(JAVA + "phone/BookOptions.java", "store().save(before,draft)"),
                                          E(JAVA + "phone/SimBook.java", "SimRecords.getContentUri"),
                                          E(JAVA + "phone/ContactFinder.java", "new AppSearch("),
                                          E(JAVA + "phone/SonyPhoneApp.java", "groups.open(contacts)"),
                                          E(JAVA + "phone/PhoneData.java", "resolver.applyBatch"),
                                          E(JAVA + "phone/PhoneData.java", "RAW_CONTACT_IS_READ_ONLY")])
    rule("UICLH_MenuItem_CallInfo_CallTime UICLH_MenuItem_CallInfo_SMSCounter", NATIVE, "counters",
         "Read-only Android call timers and sent SMS/MMS counters. Explicit launcher-only resets.",
         "Requires access. Retained provider history only, up to 5000 rows per kind. No carrier billing.")
    rule("UINW_PS_DATA_COUNTERS", NATIVE, "settings", "Mobile byte totals and deltas, Android data usage link.",
         "Android traffic counters can be unavailable. Since opening and since boot replace original session accounting.")
    rule("Calls", NATIVE, "phone", "Four history tabs, number actions, draft messaging, animated voice controls and SIM-specific USSD requests.",
         "Default dialer role, contacts/call-log/call permissions and enabled account/SIM gate operations. No live call, provider mutation or incoming-call qualification established here. One-shot USSD requires phone permissions. Interactive USSD, SIM contacts and conference/video UI remain absent.")
    rules["Calls"]["evidence"] += [E(JAVA+"phone/"+name+".java") for name in
                                    ("UssdPanel","InCallPanel","InCallLabels","VoiceCall")]
    rule("Msg_WriteNew Msg_Inbox Msg_Drafts Msg_Outbox Msg_SentItems Msg_SavedItems Msg_Templates Msg_VoiceMail", NATIVE, "messages",
         "Original four-type chooser and body-first single-recipient SMS flow through Send to, number and explicit Send review; native folders/read/reply/forward/delete, drafts, saved references/templates, first symbol page and three-choice exit; voicemail prefills native Dial without calling.",
         "SMS role, permission and subscription/carrier required for actual send/receive. Snapshot limited to latest 1000 SMS; picture/voice and email use separate modules. Voicemail number requires phone permission. No real send/delivery established.")
    for id_ in ("Msg_Templates", "Msg_Drafts", "Msg_Inbox"):
        rules[id_]["evidence"] += [E(JAVA+"messages/"+name+".java") for name in
                                     ("TemplatePanel","TemplateStore","MessageListView","MessageReader")]
    rules["Msg_Templates"]["implemented_behavior"] += " Named text and picture templates, preview, edit, use, deletion and two protected stock presentations."
    rules["Msg_Templates"]["evidence"] += [E(JAVA+"mms/"+name+".java") for name in
                                           ("PictureTemplates","StockMms","MmsComposerView","MmsPreview")]
    for id_ in "Msg_Inbox Msg_SentItems Msg_Drafts Msg_Outbox Msg_SavedItems".split():
        rules[id_]["implemented_behavior"] += " Find SMS by text, number or keypad digits. Review sender, recipient and body numbers to prefill the dial editor, SMS composer or new contact."
        rules[id_]["remaining_or_runtime_limits"] += " Search covers the first 1000 loaded SMS in scope. Number extraction is heuristic. No automatic call, send or contact write."
        rules[id_]["evidence"] += [E(JAVA+"messages/"+name+".java") for name in
                                     ("MailFinder","MailSearch","MailNumbers","MailActionLabels")]
    rules["Msg_Drafts"]["implemented_behavior"] += " View, details, marked deletion and template copies."
    rules["Msg_Inbox"]["implemented_behavior"] += " Direction icons and selection by conversation and message identity."
    for id_, target in [("Msg_WriteNew", "MmsCompose"), ("Msg_Inbox", "MmsInbox"), ("Msg_Drafts", "MmsInbox")]:
        row = rules[id_]
        row["implemented_behavior"] += (" Picture message opens a slide composer with photo capture, file import and recording. Voice message opens an AMR recorder with replay, retake, draft save and contact lookup. Email opens its composer." if id_ == "Msg_WriteNew"
                                        else " Separate MMS row opens private " + ("drafts." if id_ == "Msg_Drafts" else "non-draft records including outgoing results."))
        row["remaining_or_runtime_limits"] += " MMS uses bounded PDUs and SmsManager send and manual or approved automatic download. Real microphone input, audible playback and carrier transactions require device verification."
        row["evidence"] += [E(JAVA + "messages/SonyMessagesApp.java", f'ui.open("{target}"'),
                            E(JAVA + "mms/SonyMmsApp.java", f'"{target}"'),
                            E(JAVA + "mms/MmsBackend.java", "sms.sendMultimediaMessage"),
                            E(JAVA + "mms/MmsBackend.java", "sms.downloadMultimediaMessage")]
    rules["Msg_WriteNew"]["evidence"].append(E(JAVA + "messages/SonyMessagesApp.java", 'ui.open("Msg_Email_WriteNew"'))
    for id_ in "Msg_Sett_SMS Msg_Sett_SMS_ServiceCentre Msg_Sett_Unified_DeliveryReport Msg_Sett_VoiceMail Msg_Sett_MessageAlert".split():
        rules[id_] = {"classification": NATIVE, "module": "messages",
            "implemented_behavior": "Native app-local SMS settings: per-send delivery-report policy, service-centre override passed to SmsManager, native voicemail number prefill, incoming-alert gate, selectable Sony tones and Android channel controls.",
            "remaining_or_runtime_limits": "Does not read or modify SIM/carrier SMSC, network voicemail provisioning or MMS/email settings. Saved policy applies to future sends only; Android channel/carrier behavior requires separate qualification.",
            "original_function_parity": "partial", "gap_kind": "unfinished_native_port",
            "evidence": [HOST, E(JAVA + "messages/MessageSettingsPolicy.java", '"' + id_ + '"'), E(JAVA + "messages/MessageSettings.java"), E(JAVA + "messages/SonyMessagesApp.java", 'drawSettings(c)'), E(JAVA + "messages/MessageDispatchPolicy.java")]}
    alert=rules["Msg_Sett_MessageAlert"]
    alert["evidence"].extend(E(JAVA+"messages/"+name+".java") for name in
        ("MessageTones","MessageTonePanel","MessageToneDevice","MessageToneLabels","MessageToneView","MessageChannels","MessageNotifications"))
    rule("Camera PictureEditor InternetServices", NATIVE, "imaging",
         "Camera2 stills and MP4 video, lens-dependent settings, timed shutter, review and MMS photo return, sampled PhotoDJ rotate/crop/brightness/contrast/red-eye/undo/save-copy, or own-activity WebView address/bookmark/history browsing, respectively.",
         "Hardware/permission/MediaStore/network/WebView dependent. Live camera recording and photo publication depend on hardware and permissions. Finder geometry and PhotoDJ algorithms are adaptations. No full-resolution/decorative editor. PictureEditor reaches imaging before media viewer. No live camera/edit-export/browser qualification here.")
    rule("PlayNow", UNAVAILABLE, "imaging", "Explicit online-service-unavailable screen with optional generic address entry.",
         "No verified Sony PlayNow endpoint/account/content service; generic browsing does not implement PlayNow.", "not_implemented", "service_availability_unverified")
    rule("RSS_Reader", NATIVE, "rss", "Native subscription CRUD, explicit bounded RSS2/Atom refresh, cached article reading and read state; optional article links open own browser.",
         "Ten subscriptions/30 items per feed, bounded plain-text rendering; no background scheduling, enclosures, authentication or original-layout fidelity claim. Android parser/network/persistence require separate device qualification.")
    rule("MusicRecognition", NATIVE, "media", "TrackID recognizes excerpts of user-selected local songs from microphone or file, with private history and playback.",
         "Local comparisons only. Up to 128 tracks, first 180 seconds each. Hardware accuracy and codec availability vary. No Sony online service.")
    rules["MusicRecognition"]["evidence"].extend([E(JAVA+"media/TrackIdPanel.java", "SongPrint.match(fingerprint,prints)"),
            E(JAVA+"media/SongLibrary.java", "SongDecoder.read(context,uri,seconds)"),
            E(JAVA+"media/SongMic.java","new AudioRecord(")])
    rule("MediaPlayer MediaPlayer_Video SoundRecorder LatestPicture", NATIVE, "media",
         "Real MediaStore music/video/picture queries, keypad search by title, artist or album, service-owned audio queue/transport, own video surface, private AAC recording; LatestPicture selects newest image.",
         "Media/microphone permissions, hardware/codecs/focus/storage apply. Named playlist CRUD/order/sort and queue snapshots are app-local adaptations. Cold queues restore stopped. K770 presets and five manual bands map to per-session Android effects where available. Hardware sound, skins and DRM remain gaps. LatestPicture is hidden/unreachable from the main tree; implementation does not prove a visible route.")
    rule("FMRadio", REDIRECT, "media", "Physical-key app picker, saved target, launch and 20 local frequency notes.",
         "The selected Android app owns radio playback and tuning. Availability depends on installed apps. No automatic tuning, RDS, headset control or radio alarm.")
    rules["FMRadio"]["evidence"] += [E(JAVA+"RadioApps.java","boolean launch("), E(JAVA+"media/RadioPanel.java","apps.launch(chosen)"),
                                      E(JAVA+"media/RadioChannels.java","boolean put(")]
    rule("Menu_ViewNotes Application_Calculator_Id Menu_StopWatch Menu_Timer MenuItem_SetTemporaryAlarm Menu_CalendarMain Menu_ViewAllToDos", NATIVE, "organizer",
         "Real bounded local note/task/appointment CRUD, month/week/day calendar with recurring appointments and one-shot reminders, seven-key and scientific calculators, persistent stopwatch/splits, timed standby countdown, recurring alarms/snooze/dismiss.",
         "Local versioned store, no Calendar Provider/sync. Alarm exact access, notifications/full-screen restrictions apply; reboot wall-time fallback is an adaptation. No FM radio alarm or complete firmware parity. Android channel settings and hardware govern actual delivery.")
    rule("Menu_CodeWallet", NATIVE, "codememo", "Native passcode/checkword setup/unlock, code CRUD, passcode change, authenticated encrypted atomic persistence and lifecycle locking.",
         "Registered before Organizer. AndroidKeyStore wrapping plus PBKDF2/AES-GCM is a new native format, not recovered firmware cryptography. Four-digit entropy and live-memory limitations remain; complete original parity is unproved.")
    rule("FileManager", NATIVE, "files", "All-files mounted storage browser with SAF fallback, current-folder filtering, recursive filename and T9 search with verified folder navigation, folder sorting, Memory status category totals, four folder layouts, marked file operations, video thumbnails and internal player, foreground folder sound playback with seek and loop, PhotoDJ handoff, vCard review, slideshow, themes and Use as wallpaper, text/image preview, create file/folder, rename, confirmed deletion, verified file copy/cut/paste, share/details.",
         "Requires Android storage approval or a selected SAF tree. Batch operations cover up to 32 regular files. No directory transfers or recursive deletion. Providers can fail partway through. Sharing and Open with require explicit handoff. Test provider access is temporary.")

    rule("Settings_Status_Id", NATIVE, "status", "Sony status summary, current device readings, detail and refresh.", "Uses ringer state for profile. OEM status and battery fields vary.")
    rule("Settings_Battery_Id", NATIVE, "settings", "Real Android build, battery, uptime and status reads.",
         "Read-only status is the named operation for these two entries, unlike diagnostic substitutes for other commands.", "adapted_function")
    rule("Settings_RightNow_Id", NATIVE, "activity", "Activity menu or Pop-up for unread texts and missed calls. Optional selected Android app counts and recent launcher components.", "SMS and call counts use existing read access. App alerts require opt-in and Android notification access. Recent entries stay in process memory.")
    rule("DemoMode_Id", NATIVE, "demo", "Original bundled K770 Demo tour MP4 with explicit playback.", "Android codec and physical audio behavior require device checks.")
    rule("SetShortcuts_Id", NATIVE, "shortcuts", "Four standby directions, original menu tree and Android launcher component selection.", "Android defaults and More options are adaptations. Physical Qin dispatch remains unverified.")
    rule("Settings_Background_Id Display_SetTheme_Id", NATIVE, "display", "Sony wallpaper folders, animated picture grid, factory and imported THM preview, animated skin images, theme information, persistence and Android system wallpaper application.", "Flash animation support is bounded to recovered movies. Live wallpaper requires Android confirmation.")
    rule("Settings_Greeting_Id Settings_ScreenSaver_Id Settings_ClockSize_Id Display_SetLineTags_Id", NATIVE, "idle", "Startup and idle artwork, text, clock sizes and local line labels.", "Foreground launcher only. Does not change Android boot, lock or SIM identity.")
    rules["Settings_Sounds_SetMessageAlert_Id"]=dict(rules["Msg_Sett_MessageAlert"],
        evidence=alert["evidence"]+[E(JAVA+"messages/SonyMessagesApp.java",'"Settings_Sounds_SetMessageAlert_Id"')],
        implemented_behavior="Shared K770 message alert chooser, notification channel access and explicit phone-wide tone picker.")
    rule("Settings_Sounds_SetRingSignal_Id Settings_KeySound_Id", NATIVE, "sounds", "Firmware sound choices, preview, launcher key feedback and confirmed Android tone changes.", "Key clip mapping adapted. System permission, audio mode and channel policies apply.")
    rule("Settings_Sounds_RingVolume_Id Sound_SetSilentMode_Id Settings_Vibrator_Id Settings_Brightness_Id", NATIVE, "settings",
         "Real Android volume/ringer/tone/vibration/key-effect/brightness controls with readback.",
         "Modify-system-settings/DND access or explicitly connected Shizuku may be required; validated stored values can use direct Binder compatibility after service startup failure. OEM/DND/channel policy may override effects. Android key sounds do not install firmware keypad audio.")
    rule("SelectProfile_Id", NATIVE, "profiles", "Seven original named profiles with local volume/silent/vibration edits, non-Normal rename, confirmed reset and explicit Apply with Android readback and rollback attempts.",
         "Initial values are labeled captured Android baseline; full firmware defaults are unknown. Reset clears local edits only. Increasing ring/key sound/call rules/accessory automation remain absent; Android writes are not atomic and require appropriate access.")
    rule("MenuItem_Clock_SetTime MenuItem_Clock_SetDate MenuItem_Clock_SetTimeZone MenuItem_Clock_Nitz MenuItem_Bt_Activation MenuItem_Bt_PhoneName UINW_PS_PREF_SERVICE", NATIVE, "settings",
         "Real Android clock/date/zone/automatic-time, confirmed airplane/Bluetooth/mobile-data controls or Bluetooth rename.",
         "Clock/global/secure/radio changes can require Shizuku, approved access and device capability. Stored-value compatibility mode excludes manual clock/radio/APN operations. Runtime evidence is separate from this source census. The original preferred GSM bearer choices differ from the implemented toggles.")
    rule("UISecurity_Certificates_Id", NATIVE, "security", "Read-only details of 8 original trusted and 4 Java factory certificate entries.",
         "Historical metadata only. Client certificates offer explicit Android security settings. No change to device trust.")
    rules["UISecurity_Certificates_Id"]["evidence"].append(E(BASE + "assets/sony/factory-ca.json"))
    rule("Settings_AutoKeylock_Id", NATIVE, "keypad", "Automatic standby keypad guard, manual lock and two-key unlock.",
         "Foreground launcher only. Does not replace Android Keyguard. Timeout estimated.")
    rule("TipsTricks_Id", NATIVE, "tips", "Nine native firmware tips with progress strips and scrolling.",
         "Historical instructions describe Sony controls. Some Android actions and continued text differ.")
    rule("SetupWizard_Id", NATIVE, "settings", "Five setup stages, language, clock drafts and animated tutorials.", "Contacts import uses Android and clock writes require explicit confirmation and access.")
    rule("ReadyToRun", REDIRECT, "settings", "Guided Android carrier and access point links.", "No original Sony settings server or automatic provisioning.", "not_implemented")
    rule("FlightMode_Id", NATIVE, "settings", "Persistent startup choice, cold launcher mode chooser and radio controls.", "Android confirmation before radio changes. No boot receiver.")
    rule("Settings_InputLanguage_Id", NATIVE, "settings", "Mark writing modes independently of the phone language, then switch in the SMS and Organizer editors.", "No system keyboard changes. Prediction uses a local replacement index.")
    rule("Settings_SetLanguage_Id", NATIVE, "settings", "Six original LNG packs applied to Sony menus, help, softkeys and Tips.", "Partial app coverage. English-only actions remain and SIM uses an inferred country mapping.")
    rule("UIPhonelock_Id", UNAVAILABLE, "settings",
         "Android secure lock delay.",
         "Android credentials remain managed by Android.", "not_implemented")
    rule("MenuItem_Clock_SetDST Settings_Sounds_IncreasingRingSignal_Id MenuItem_Bt_Multilink UINW_PS_SMS_PREF_BEARER JavaSettings Streaming_MediaPlayer", UNAVAILABLE, "settings",
         "Read-only Android diagnostics or unsupported explanation.",
         "No named DST override, increasing ring, Bluetooth power policy, SMS bearer or Java/streaming profile operation.", "not_implemented", "unfinished_native_port_or_platform_limit")
    rule("Menu_FlashLight", NATIVE, "light", "One-minute, continuous and off controls for a rear Android torch.", "A compatible free flash is required. Leaving the page releases the light.")
    rule("Settings_AnswerMode_Id VoiceControl_CallerIdPlayBack_Id", NATIVE, "answer", "Normal or Any key and opt-in spoken contact names in the launcher dialer.", "No automatic pickup. Requires dialer role, contact access, an offline voice and unlocked audible conditions for announcements.")
    rule("MenuItem_Bt_HID", NATIVE, "remote", "Desktop, Media player and Presenter legends, offline practice, fixed shortcuts and relative pointer through Android Bluetooth HID Device.",
         "Requires a paired computer, foreground approval and Android 9+ with HID Device support. Actual link and desktop behavior unverified.")
    rule("MenuItem_Bt_MyDevices MenuItem_Bt_Connected MenuItem_Bt_Handsfree", NATIVE, "bluetooth", "Paired devices, connected audio profiles, handsfree lists and device details.", "Nearby devices permission applies. Headset and A2DP only. Pairing is delegated to Android.")
    rule("MenuItem_Bt_Visibility", REDIRECT, "bluetooth", "Visibility summary and explicit Android Bluetooth settings handoff.", "No discovery or discoverability request. Visibility unknown on Android 12 and newer.")
    rule("InternetAccount WAP_ProfileSettings", REDIRECT, "settings", "APN record count where permitted and explicit Android access point settings.", "No direct edits or Sony WAP account engine.")
    rule("UINW_SS_DIVERT_ALL_LINE1 UINW_SS_DIVERT_ALL_LINE2 UINW_SS_DIVERT_WHEN_BUSY UINW_SS_DIVERT_WHEN_NOT_REACHABLE UINW_SS_DIVERT_WHEN_NO_REPLY UINW_SS_DIVERT_CONDITIONAL UINW_SS_DIVERT_CHECK_STATUS_ALL UINW_SS_DIVERT_CANCEL_ALL UINW_SS_BARRING_ALL_OUTGOING UINW_SS_BARRING_OUTGOING_INTERNATIONAL UINW_SS_BARRING_OUTGOING_INT_WHEN_ROAMING UINW_SS_BARRING_INCOMING UINW_SS_BARRING_INCOMING_WHEN_ROAMING UINW_SS_BARRING_CANCEL_ALL UINW_SS_BARRING_CHANGE_PWD UINW_SS_CALL_WAITING UINW_SS_CALLER_ID MenuItem_USB_Internet_Toggle_ONOFF_ID MenuItem_USB_Internet_Account_ID USB_Mass_Storage MenuItem_Bt_Internet Settings_Synchronisation Settings_DeviceManagement Fota_Discovery_Id UILocks_Cardlock_Id SimApplicationToolkit TechMode UINW_NET_SYSTEM_MODE_SWITCH UINW_NET_NEW_SEARCH UINW_NET_SELECT_NET UINW_NET_SEARCH_MODE UINW_NET_PREFERRED_LIST UINW_PS_CLOSE_CONNECTION", REDIRECT, "connections",
         "Sony entry titles, contextual help, status where relevant and explicit Android system destinations.",
         "Availability depends on carrier, phone and system handlers. Network and USB reports are read only. No direct forwarding, barring, PIN, provisioning, tethering or sync changes.", "not_implemented", "platform_managed")

    line_hits = iter([(m.group(1), menu_text[:m.start()].count("\n") + 1)
                      for m in re.finditer(r'<element\b[^>]*\bid="([^"]+)"', menu_text)])
    declarations = []
    old_decls = registry["menu_resource_declarations"]
    def walk(node, path, ancestors, reachable=True, depth=0):
        if depth > 64:
            raise ValueError("XML depth bound exceeded")
        siblings = Counter()
        for child in node:
            siblings[child.tag] += 1
            child_path = f"{path}/{child.tag}[{siblings[child.tag]}]"
            next_ancestors = ancestors
            included = reachable
            if child.tag == "element":
                id_ = child.attrib["id"]
                source_id, line = next(line_hits)
                if source_id != id_:
                    raise ValueError("XML lexical/source-order mismatch")
                index = len(declarations)
                old = old_decls[index]
                if old["resource_element_id"] != id_:
                    raise ValueError("Original inventory declaration order mismatch")
                branches = child.findall("menu")
                labels = [{"attributes": dict(n.attrib), "literal_text": "".join(n.itertext()).strip()} for n in child.findall("label")]
                links = [{"attributes": dict(n.attrib), "body": (n.text or "").strip()} for n in child.findall("link")]
                named = any(n.get("type") == "name" for n in child.findall("label"))
                selected = (named or bool(branches)) and id_ not in {"OperatorWebPage", "DesktopCallListLink_Hook_Id", "Messaging_Settings", "UICLH_MenuItem_CallInfo_CallCost"}
                included = bool(reachable and selected and (id_ == "MainMenu" or (ancestors and ancestors[0] == "MainMenu")))
                if id_ == "MainMenu":
                    included = True
                entry = {"ordinal": index + 1, "original_id": id_, "original_occurrence_path": child_path,
                    "original_ancestry_ids": ancestors + [id_], "registry_declaration_id": old["id"],
                    "source": {"path": MENU, "line": line}, "attributes": dict(child.attrib),
                    "labels": labels, "links": links, "inline_menu_ids": [m.get("id") for m in branches],
                    "kind": "inline_container" if branches else "internal_leaf",
                    "android_profile_included": selected, "main_tree_reachable_by_profile": included,
                    "device_function_verified": False, "device_verification": "not_established_for_current_native_module",
                    "fidelity_verified": False}
                if branches:
                    entry.update(classification=MENU_ONLY, module="navigation", implemented_behavior="Original inline menu/list/tab branch only; child functionality classified independently.",
                                 original_function_parity="menu_structure_only", gap_kind="children_require_individual_implementation",
                                 evidence=[E(JAVA + "NativeNavigation.java", 'List<OriginalMenu.Menu> branches = entry.menus();')])
                elif id_ in rules:
                    entry.update(rules[id_])
                elif not named:
                    entry.update(classification=UNKNOWN, module=None, implemented_behavior="Unpopulated/unnamed original hook; no native handler identified.",
                        original_function_parity="unverified", gap_kind="conditional_original_registration",
                        remaining_or_runtime_limits="Runtime hook population/model visibility unresolved. Do not invent an English name or treat absence as proof of unsupported hardware.", evidence=[FALLBACK])
                else:
                    entry.update(classification=MENU_ONLY, module=None, implemented_behavior="Original named declaration; no exact-ID native SonyApp handler identified; host shows generic unimplemented notice if activated.",
                        original_function_parity="not_implemented", gap_kind="unfinished_native_port", evidence=[FALLBACK])
                entry["native_function_backend_implemented"] = None if entry["classification"] == UNKNOWN else entry["classification"] == NATIVE
                entry["implementation_evidence_level"] = "reviewed_handler_and_backend_source" if entry["classification"] == NATIVE else "named_function_not_established"
                entry["alternate_backend_implemented"] = id_ == "UIPhonelock_Id"
                declarations.append(entry)
                next_ancestors = ancestors + [id_]
            walk(child, child_path, next_ancestors, included, depth + 1)
    walk(root, "/mml[1]", [])
    if len(declarations) != 309 or len(old_decls) != 309:
        raise ValueError("Expected exactly 309 original declarations; review scope changes")
    if len({d["original_occurrence_path"] for d in declarations}) != 309:
        raise ValueError("Duplicate occurrence path")

    # Internal options have no published element IDs. Audit explicit commands, not
    # friendly-name->symbol substitutions or inheritance from a functional parent.
    internal_rules = {}
    def internal_rule(menu_id, labels, category, module, source, needle, behavior):
        observed = next(m for m in registry["observed_menu_options"] if m["id"] == menu_id)
        existing = {o["label"] for o in observed["options"]}
        for label in labels:
            if label not in existing:
                raise ValueError(f"Observed label changed: {menu_id}: {label}")
            internal_rules[(menu_id, label)] = {"classification": category, "module": module,
                "implemented_behavior": behavior, "reason": "Explicit command/effect source audit; original option placement and complete parity are separate.",
                "evidence": [E(JAVA + source, needle)] + [E(JAVA + b) for b in MODULES[module][1]], "original_function_parity": "adapted_function"}

    org = "organizer/SonyOrganizerApp.java"
    files = "files/SonyFilesApp.java"
    photo = "imaging/NativePhotoActivity.java"
    internal_rule("observed.certificates", ["Trusted certificates","Java certificates"], NATIVE, "security", "security/SonyCertificatesApp.java", 'private static String detail', "Original public certificate metadata list and detail viewer.")
    internal_rule("observed.certificates", ["Client certificates"], UNAVAILABLE, "security", "security/SonyCertificatesApp.java", 'Settings.ACTION_SECURITY_SETTINGS', "Explicit Android security settings link. No native client-certificate management.")
    internal_rule("observed.notes-more", ["Show in standby","Edit","Send","Delete"], NATIVE, "organizer", org, 'option(labels,"pin",', "Pin or hide, edit, open a recipient-free SMS draft or confirm deletion.")
    internal_rule("observed.tasks-more", ["Mark as done","Edit","Send","Copy","Delete","Reminders"], NATIVE, "organizer", org, 'option(labels,"reminders","Reminders")', "Task state, edits, SMS draft, separate copy, confirmed delete and one-shot reminder.")
    internal_rule("observed.tasks-new", ["Task","Phone call"], NATIVE, "organizer", org, 'new int[]{58853,58856}', "Store text or number and subject. Explicit dialer handoff for a saved phone task.")
    internal_rule("observed.calendar-more", ["Reschedule","Edit","Send","Copy","Delete"], NATIVE, "organizer", org, 'option(labels,"reschedule","Reschedule")', "Change the series start, edit, prepare SMS text, copy, or confirm deletion of the series.")
    internal_rule("observed.calendar-general", ["Subject","Start time","Duration"], NATIVE, "organizer", org, 'a.minute=draftMinute;', "General tab persists subject, local minute, duration and date.")
    internal_rule("observed.contacts-fields", ["Name", "New number"], NATIVE, "phone", "phone/SonyPhoneApp.java", 'case EDIT_NUMBER:', "Native contact name/number editor and PhoneData provider writes; approved contacts access required.")
    internal_rule("observed.file-manage", ["Copy", "Move", "Rename"], NATIVE, "files", files, 'if(action.equals("Copy")||action.equals("Move"))', "Native rename and Copy/Cut/Paste file effects; Move uses verified cut. Directories cannot be copied/moved.")
    internal_rule("observed.file-folder-manage", ["Rename"], NATIVE, "files", files, 'if(action.equals("Rename"))', "Native SAF folder rename with session/provider checks.")
    internal_rule("observed.file-own-more", ["New folder", "Delete"], NATIVE, "files", files, 'if(action.equals("New file")||action.equals("New folder")', "Native folder creation and confirmed regular-file/empty-folder delete; SAF write grant required.")
    for menu_id in ["observed.file-root-more", "observed.file-own-more"]:
        internal_rule(menu_id, ["Send"], REDIRECT, "files", files, '"Send opens Android\'s share chooser.', "Explicit native explanation then Android share chooser with URI grant; external recipient handles transfer.")
    internal_rule("observed.file-root-more", ["Sort by"], NATIVE, "files", files, "session.view.sort=menuSelected", "Sort future folder contents by file name, date, type or size.")
    internal_rule("observed.file-root-more", ["Memory status"], NATIVE, "files", files, "memory.open(session.places", "Available capacity and bounded category counts on mounted volumes.")
    internal_rule("observed.file-root-more", ["Information"], NATIVE, "files", files, "show(place.title", "Selected category name, volume and local path. File counts belong to Memory status.")
    internal_rule("observed.file-own-more", ["Edit in PhotoDJ"], NATIVE, "files", files, "startActivity(photoIntent(item))", "After revalidation, open the selected image through a content URI in the native save-as-copy editor.")
    internal_rule("observed.photo-menu", ["Save picture", "Open picture"], NATIVE, "imaging", photo, 'case 9:saveCopy();break;case 10:', "Native save-as-copy to MediaStore, and Open via explicit image-picker enrollment plus native editor; save/reopen needs device qualification.")
    alarm = "organizer/AlarmPanel.java"
    internal_rule("observed.alarm-firsttab", ["Time","Recurrent","Alarm signal"], NATIVE, "organizer", alarm, "draft.weekdays=marked", "Time, weekday mask and twelve packaged signals plus Android default. Radio unavailable.")
    internal_rule("observed.alarm-secondtab", ["Alarm text","Alarm picture","Silent mode"], NATIVE, "organizer", alarm, "draft.soundInSilent=choice==0", "Saved label, stock or imported photo and silent-mode sound preference. Personal alarm pictures are hidden while locked.")
    internal_rule("observed.message-alert", ["Click"]+["Message alert"+str(i) for i in range(1,7)], NATIVE, "messages", "messages/MessageTonePanel.java", "settings.choice(row)", "Select and save the Sony alert for Android incoming SMS/MMS notifications. Android channel policy applies.")
    internal_rule("observed.sms-exit", ["Save message", "Dont save", "Continue writing"], NATIVE, "messages", "messages/SonyMessagesApp.java", 'Page.EXIT_CHOOSER', "Original three-choice exit flow: explicit save, discard current unfinished journal or return to body; restore never replays selection. Provider draft storage and exact rendering still need independent device qualification.")
    internal_rule("observed.text-more", ["Copy & paste"], NATIVE, "messages", "messages/SonyMessagesApp.java", 'Page.BODY_COPY', "Private Copy all, Mark and copy, Paste and cancel. No Android clipboard.")
    internal_rule("observed.text-more", ["Info"], NATIVE, "messages", "messages/SonyMessagesApp.java", 'Writing tips', "Local keypad tips for supported input modes.")
    internal_rule("observed.text-more", ["Add symbol"], NATIVE, "messages", "messages/SonyMessagesApp.java", 'Page.SYMBOLS', "Source-backed first49cell symbol page,37 literal UTF16 entries insert at caret;12 private pictograms have original art but remain guarded pending transport conversion evidence. Later pages and control-glyph display are unqualified.")
    internal_rule("observed.profile-list", ["Normal", "Meeting", "In car", "Outdoors", "Handsfree", "Home", "Office"], NATIVE, "profiles", "profiles/SonyProfilesApp.java", 'review(profile.id)', "Native original seven-name profile selection/review; explicit Apply changes supported Android fields only. Saved defaults are the captured Android baseline, not proven firmware defaults.")
    internal_rule("observed.profile-more", ["View and edit", "Rename", "Reset profiles"], NATIVE, "profiles", "profiles/SonyProfilesApp.java", 'private void more()', "Local profile edit/non-Normal rename/confirmed reset. Reset restores captured Android baseline only and never applies it automatically; original complete settings/defaults are unproved.")
    for menu in ("observed.music-more-dirty", "observed.music-more-saved"):
        labels = ["Play", "Open melody", "New melody", "Delete block"]
        labels.append("Save melody" if menu.endswith("dirty") else "Set tempo")
        for label in labels:
            internal_rule(menu, [label], NATIVE, "musicdj", "musicdj/SonyMusicDjApp.java", f'case "{label}":',
                          "Composition command routed to local editor, storage or playback. Audio and file roundtrip unverified.")
    for menu in ("observed.video-text", "observed.video-picture"):
        labels = ["Duration", "Delete", "Move", "Copy"]
        if menu.endswith("text"):
            labels.extend(["Edit text", "Colours"])
        for label in labels:
            internal_rule(menu, [label], NATIVE, "videodj", "videodj/SonyVideoDjApp.java", f'case "{label}":',
                          "Local timeline edit. Move requires multiple clips. Preview and silent export remain unverified.")
    internal_rule("observed.wallpaper", ["Picture","From theme","None"], NATIVE, "display", "display/SonyDisplayApp.java", "case WALLPAPER:", "Sony preview and explicit wallpaper application.")
    internal_rule("observed.wallpaper", ["Application"], REDIRECT, "display", "display/SonyDisplayApp.java", "ACTION_CHANGE_LIVE_WALLPAPER", "Android confirms the selected live wallpaper.")
    internal_rule("observed.themes", ["Aperture","Clarity","Grid line","VanillaGlow"], NATIVE, "display", "display/ThemeStore.java", "THEMES=Arrays.asList", "Factory theme library. Flash renderers are bounded adaptations.")
    internal_rule("observed.startup-screen", ["Picture","Default","None"], NATIVE, "idle", "idle/SonyIdleApp.java", "IdlePictures.DEFAULT", "Foreground launcher startup choice.")
    internal_rule("observed.writing-languages", ["English","Turkish","Russian","Arabic","Ukrainian","Standard abc","123..."], NATIVE,"settings","writing/WritingSettings.java","putInt(\"enabled\"", "Seven persistent editor choices. Applies to SMS and Organizer free text.")
    internal_rule("observed.text-writing", ["Writing language","Dictionary(T9)","My words","Next word pred.","Suggestions"], NATIVE,"messages","writing/WritingSession.java","case OPTIONS:", "SMS and Organizer writing options with an adapted local dictionary and next-word index.")
    internal_rule("observed.text-dictionary", ["On","Off"], NATIVE,"messages","writing/WritingSession.java","putBoolean(FLAGS[flag]", "Switch local prediction for five language modes.")
    internal_rule("observed.phone-languages", ["According to SIM","English","T\xfcrk\xe7e","\u0420\u0443\u0441\u0441\u043a\u0438\u0439","\u0627\u0644\u0639\u0631\u0628\u064a\u0629","\u0423\u043a\u0440\u0430\u0457\u043d\u0441\u044c\u043a\u0430"], NATIVE, "settings","PhoneLanguage.java","SonyLanguagePack.load","Original packs for Sony menus and tips, SIM country fallback.")
    internal_rule("observed.setup-wizard", ["Basic setup"], NATIVE,"settings","settings/BasicSetup.java","art.tutorial","Animated original tutorial, time/date choices, language and Android Contacts handoff.")
    internal_rule("observed.setup-wizard", ["Tips and tricks"], NATIVE,"tips","tips/SonyTipsApp.java","book.key","Native tips with original progress indicators.")
    internal_rule("observed.setup-wizard", ["Settings download"], REDIRECT,"settings","settings/BasicSetup.java","ACTION_APN_SETTINGS","Manual Android carrier settings handoff only.")
    internal_rule("observed.flight-pref", ["Dont show","Show at start-up"], NATIVE,"settings","settings/FlightMenu.java",'putBoolean("show"', "Persistent launcher startup choice.")
    absent_menu_ids = {"observed.rss-profile", "observed.message-alert",
                       "observed.phone-languages", "observed.writing-languages",
                       "observed.date-format", "observed.wallpaper", "observed.themes", "observed.startup-screen", "observed.flight-pref",
                       "observed.update-service", "observed.voice-control", "observed.setup-wizard",
                       "observed.usb", "observed.service-root", "observed.service-info", "observed.service-tests"}
    internal = []
    for menu_index, observed in enumerate(registry["observed_menu_options"]):
        for option_index, option in enumerate(observed["options"]):
            item = {"inventory_occurrence_path": f"{REGISTRY}#/observed_menu_options/{menu_index}/options/{option_index}",
                "observed_menu_id": observed["id"], "observed_branch": observed["menu_branch"],
                "original_id": None, "original_id_qualification": "No firmware menu.ml ID published for this dynamic option; exact observed label retained.",
                "observed_label": option["label"], "observed_disabled": option.get("observed_disabled", False),
                "historical_firmware_status": option["status"], "classification": UNKNOWN,
                "reason": "Historical option/capture is not proof of this exact command in the current Android port. Per-action code/route/effect audit required.",
                "historical_evidence": observed["evidence"], "device_function_verified": False}
            menu_id = observed["id"]
            if menu_id in absent_menu_ids:
                item.update(classification=MENU_ONLY, reason="Observed original firmware command; no corresponding native app/command implementation identified in reviewed current source. Android app catalog/diagnostics do not implement it.", evidence=[FALLBACK])
            if (menu_id, option["label"]) in internal_rules:
                item.update(internal_rules[(menu_id, option["label"])])
            internal.append(item)
    operations = []
    operation_rules = {}
    def operation_rule(ids, module, source, needle, behavior):
        for id_ in ids.split():
            if id_ not in {op["id"] for op in registry["operations"]}:
                raise ValueError(f"Unknown operation ID: {id_}")
            operation_rules[id_] = {"classification": NATIVE, "module": module,
                "implemented_behavior": behavior, "original_function_parity": "adapted_function",
                "reason": "Matching concrete Android operation/effect has source/backend implementation; historical specific input, placement, timing and test outcome are NOT claimed replayed.",
                "evidence": [E(JAVA + source, needle)] + [E(JAVA + b) for b in MODULES[module][1]]}
    operation_rule("op.messaging.templates","messages","messages/TemplatePanel.java","repo.putTemplate(",
                   "Named text templates with Preview, Edit, confirmation before deletion and Use in three composers. Includes two original MMS templates, timed preview and editable private copies.")
    operation_rule("op.messaging.drafts-folder-options","messages","messages/SonyMessagesApp.java","repo.deleteDraft(target)",
                   "Read details, mark several, delete confirmed saved drafts, switch to byte sizes and copy to Templates. Only the loaded text draft snapshot is eligible.")
    operation_rule("op.files.memory-status","files","files/MemoryStatus.java","getAvailableBytes()","Mounted capacity and bounded read-only category scan, with absent card and partial states.")
    operation_rule("op.files.type-tabs","files","files/SonyFilesApp.java","storageRows[storageTab]=selected","Three storage tabs with per-tab selection and four persistent folder layouts. Android file types and sources differ from the original categories.")
    operation_rule("op.files.sort","files","files/FolderView.java","Comparator<Info> order","Sort file listings on mounted storage and SAF.")
    operation_rule("op.files.view-navigation","files","files/SonyFilesApp.java","private void slideKey","Portrait and landscape slide show with Pause, Resume, Hide icons and Back to portrait.")
    operation_rule("op.settings.writing-turkish","settings","writing/WritingSettings.java","mask^=","Mark or unmark Turkish and save the allowed set.")
    operation_rule("op.text.language-use op.text.case-mode","messages","writing/WritingSession.java","editor.alphabet","Held # changes writing mode. Star cycles case.")
    operation_rule("op.text.nextword op.text.suggestions","messages","writing/WritingSession.java","index.following","Optional local suggestions using shipped LNG words and adjacent pairs.")
    operation_rule("op.text.mywords op.text.spell","messages","writing/WritingSession.java","saveWords()","Explicit private spelling list, edit and delete in the writing menu.")
    operation_rule("op.settings.flight-preference-local", "settings","settings/FlightMenu.java",'putBoolean("show"', "Local cold-start preference.")
    operation_rule("op.settings.phone-status-read","status","status/SonyStatusApp.java","AndroidStatus.read","Android battery, storage, device and ringer summary.")
    operation_rule("op.settings.phone-language-tr op.settings.phone-language-ru op.settings.phone-language-ar op.settings.phone-language-uk","settings","PhoneLanguage.java","SonyLanguagePack.load","Original LNG menus and translated tips. Partial UI only.")
    operation_rule("op.settings.keylock", "keypad", "keypad/SonyKeypadApp.java", 'putBoolean("automatic"', "Launcher standby lock, persistent On/Off and star then Unlock.")
    operation_rule("op.settings.tips-nine-pages op.settings.tips-scroll", "tips", "tips/SonyTipsApp.java", 'book.key(key, repeat)', "All nine Sony tip pages and scrolling.")
    operation_rule("op.settings.cert-detail", "security", "security/SonyCertificatesApp.java", 'private static String detail', "Read-only trusted and Java firmware metadata with fingerprints.")
    operation_rule("op.contacts.name-crud", "phone", "phone/SonyPhoneApp.java", 'case EDIT_NUMBER:', "Native name/number create/edit/confirmed-delete with real provider writes; approved contacts access required.")
    operation_rule("op.alarms.time-on-off op.alarms.other-slots op.alarms.enable-existing","organizer",alarm,"commit(!saved.enabled,false)", "Five independent original slots. Save enables and Turn off preserves configuration. Extra slots via star.")
    operation_rule("op.alarms.text-cancel op.alarms.text-save","organizer",org,"alarmPanel.label(value)", "Back cancels the shared editor. Save commits the staged label.")
    operation_rule("op.alarms.recurrence","organizer",alarm,"draft.weekdays=marked", "Monday-first checked days with Done and separate alarm save.")
    operation_rule("op.alarms.picture","organizer",alarm,"draft.picture=stock(choice)", "Select or replace a photo, and confirm removing the association. Incoming personal images are private local copies.")
    operation_rule("op.alarms.signal-selection","organizer",alarm,"draft.signal=files[choice]", "Select stores the signal. Play is a distinct audio preview. Delivery uses Android channels.")
    operation_rule("op.alarms.silent-option","organizer","organizer/AlarmTone.java","if (soundInSilent", "Honor the per-alarm silent preference and Android ringer policy. System channel settings still apply.")
    operation_rule("op.notes.standby","organizer",org,"notes.standby(c,pinned.text)", "A saved note ID controls the unlocked standby overlay.")
    operation_rule("op.tasks.copy op.tasks.phone-call-task","organizer",org,"a.phone=fields.phone", "Independent local copies and optional phone number. No automatic call.")
    operation_rule("op.tasks.reminders op.tasks.reminder-entry op.tasks.reminder-edit op.calendar.reminders","organizer",org,'case "reminderTime":', "Set, change or remove an absolute one-shot alert. Android scheduling and notification access apply.")
    operation_rule("op.calendar.copy op.calendar.start-duration op.calendar.second-tab","organizer",org,"a.recurrence=fields.recurrence", "Local copy, saved interval and Details tab with location, description, all day and series rules. Editing applies to the whole series.")
    operation_rule("op.calendar.view-options","organizer",org,"calendar.draw(c,date,state,fields.week,fields.sunday)", "Month, week, date entry, today and weekday start. Partial Advanced menu.")
    operation_rule("op.notes.text-crud op.notes.multiple op.notes.delete-cancel", "organizer", org, 'case "note":', "Independent persisted notes with text editor and native deletion confirmation/cancel.")
    operation_rule("op.tasks.text-crud op.tasks.done", "organizer", org, 'a.done=draftDone;', "Local task CRUD and done toggle through native form, with saved day/text/status.")
    operation_rule("op.calendar.subject-crud op.calendar.reschedule op.calendar.month-boundaries op.calendar.delete-cancel", "organizer", org, 'a.minute=draftMinute;', "Native local appointments subject/day/minute CRUD, delete cancellation and date/month navigation.")
    operation_rule("op.calculator.addition op.calculator.subtract op.calculator.multiply op.calculator.divide op.calculator.decimal op.calculator.error", "organizer", "organizer/PocketCalculator.java", "void select(int index)", "Nine-digit keypad calculator with pending operator, decimals, percent and error recovery. Additional expression editor retained.")
    operation_rule("op.calculator.menu-discovery","organizer",org,"pocket.memory(selected)", "Save, Retrieve, Clear memory and sign change. Repeated Equals keeps the result.")
    operation_rule("op.timer.start-cancel op.timer.input-validation op.timer.reconfigure","organizer",org,"private void timerKey", "Six-digit input, invalid tens rejection, immediate zero, preset replacement, cancellation, standby countdown and Android scheduling.")
    operation_rule("op.timer.expiry","organizer","organizer/AlarmActivity.java","timerAlert(canvas,ui,error)", "Matching timer occurrence, dedicated sound channel, OK and Restart to preset editor. Live notification timing and audible playback unverified.")
    a.read("android-launcher/app/src/main/java/dev/k770/launcher/CalculatorEngine.java")
    operation_rule("op.stopwatch.sample op.stopwatch.resume op.stopwatch.multilap op.stopwatch.background op.stopwatch.options", "organizer", org, 'OrganizerData.watchMillis', "Stored stopwatch elapsed/boot state, lap tabs, split browsing, start/stop/resume/reset, continue prompt and background elapsed calculation. Real timing/device lifecycle still unverified.")
    by_registry_id = {d["registry_declaration_id"]: d["original_occurrence_path"] for d in declarations}
    for index, op in enumerate(registry["operations"]):
        item = {"operation_id": op["id"], "source_pointer": f"{REGISTRY}#/operations/{index}",
            "original_branch": op["menu_branch"], "historical_firmware_status": op["status"],
            "historical_dependency": op["dependency"], "historical_qualification": op.get("qualification", ""),
            "original_resource_ids": op.get("resource_ids", []),
            "linked_declaration_paths": [by_registry_id[id_] for id_ in op.get("resource_ids", []) if id_ in by_registry_id],
            "classification": UNKNOWN, "device_function_verified": False,
            "reason": "Exact historical (sometimes compound) firmware operation has not been requalified against current Android source/backend and device. No family-wide inheritance.",
            "candidate_action": op.get("operation_to_test") or op.get("established_operation"),
            "historical_evidence": op["evidence"]}
        if op["id"] in operation_rules:
            item.update(operation_rules[op["id"]])
        operations.append(item)
    if len(internal) != 293 or len(operations) != 406:
        raise ValueError("Historical inventory bounds changed; review rather than silently expanding")

    app_queue = [
        ("P0", "phone-real-telecom", "Calls Phonebook", "Qualify existing native Dial/InCallService and contacts backend; finish missing native controls by exact operation.",
         "Disposable contacts CRUD/recreation, approved role-denied/role-granted flows; authorized isolated incoming/outgoing call with answer/reject/end/hold/mute/speaker/DTMF/account selection. Source tests alone do not close this."),
        ("P0", "messages-sms", "Msg_WriteNew Msg_Inbox Msg_Drafts Msg_Outbox Msg_SentItems Msg_SavedItems Msg_Templates Msg_VoiceMail", "Qualify SMS provider/role/send/receive/status and draft recovery; verify the four chooser routes.",
         "Authorized isolated subscription; sent/delivery/failure callbacks and received-row/read/delete behavior, Unicode/long messages, activity/process loss, role denial. Keep explicit Send distinct from Open/Select/permission callbacks."),
        ("P0", "settings-functional-gaps", "Settings_AutoKeylock_Id UIPhonelock_Id Settings_SetLanguage_Id SelectProfile_Id", "Qualify Sony keypad timing and extend translated app coverage; qualify and extend seven-name profiles beyond the supported volume/silent/vibration fields. Retain secure Android credential ownership.",
         "Original IDs/text assets bind actual persisted/effective native behavior; no timeout/locale/ringer diagnostic substitute. Qualify existing settings readback/public access and optional Shizuku separately on supported devices."),
        ("P0", "messages-settings", "Msg_Sett_MessageAlert Msg_Sett_SMS Msg_Sett_MMS Msg_Sett_VoiceMail Msg_Sett_SMS_ServiceCentre", "Qualify app-local SMS settings and extend missing tone/MMS/carrier settings; distinguish SMSC/carrier capability from the implemented app-local overrides.",
         "Exact original occurrence routes incl. unified/legacy variants; writes/readback and runtime denials are explicit. Do not mark status-only controls implemented."),
        ("P1", "mms", "Msg_WriteNew Msg_Inbox Msg_Drafts Msg_Sett_MMS Msg_Sett_MMS_Profile", "Qualify live voice recording, contact lookup, slide composition, attachment selection, private folders, PDU decoding, manual and approved automatic downloads and send.",
         "Exercise URI grants, role denial, callbacks and draft recovery. Verify content and delivery on authorized isolated service; keep carrier availability separate."),
        ("P1", "email", "Msg_Email_WriteNew Msg_Email_Inbox Msg_Email_Drafts Msg_Email_Outbox Msg_Email_SentItems Msg_Email_SavedItems Msg_Email_AutoConfig Msg_Email_Settings Msg_Email_Debug", "Qualify account storage, folders, drafts, TLS retrieval and confirmed submission. Audit AutoConfig and Debug separately.",
         "Verify draft recovery, Keystore persistence and test account outcomes. Distinguish SMTP acceptance from recipient delivery."),
        ("P1", "rss", "RSS_Reader", "Qualify native feed profiles/parser/cache/reader/refresh on device; extend unsupported enclosure/authentication/background workflows.",
         "Local feed fixtures and controlled endpoint; malformed/redirect/TLS/charset handling; no generic browser navigation counted as RSS."),
        ("P1", "contacts-and-call-settings", "Phonebook SpeedDial UINW_SS_CALL_WAITING UINW_SS_CALLER_ID AllowedCallers_Id", "Qualify provider writes, group membership, speed dial and call settings under carrier and OEM restrictions.",
         "Use existing original functioninventory branches and independent provider fixtures; no speculative blanket 'Android impossible' classification."),
        ("P1", "codememo", "Menu_CodeWallet", "Qualify native keystore/filesystem/lifecycle implementation and original workflow fidelity; module is registered before Organizer.",
         "Original route, own-record create/edit/delete, persistence/recreation and credential/checkword semantics need evidence; no original security equivalence claim."),
        ("P1", "media-and-files", "MediaPlayer MediaPlayer_Video SoundRecorder FileManager PictureEditor Camera", "Qualify real playback, focus, session equalizer, widening, recording, SAF, camera capture, export and stopped queue restoration. Verify the Camera2 still and video streams on physical phones and extend image editing.",
         "Read/save/reopen bytes, permission/lifecycle/failure paths and own media fixtures. Prior launcher-prototype SAF smoke pass cannot qualify new SonyFilesApp."),
        ("P2", "musicdj", "MidiComposer", "Qualify original pattern loading, timeline edits, tempo, local save/open, MIDI interchange and audible playback.",
         "Compare exported events and timing to controlled examples and verify file roundtrip and real output separately."),
        ("P2", "videodj", "VideoDJ", "Qualify timeline edits, project recovery, preview and silent MP4 export. Audit missing soundtrack behavior.",
         "Compare controlled picture, text and video fixtures with decoded output frames and timing."),
        ("P2", "java-apps-and-games", "Applications Games", "Qualify the prepared DEX loader and MIDP adapters with Photo Mate, FaceWarp, Solitaire 4 Pack, FotoQuest Fishing.",
         "Original JAR identities/resources are cataloged. Photo Mate has only three installed guide modules; six absent module payloads require separate content availability. Verify Android startup, rendering, input, RMS persistence and progression per suite."),
        ("P2", "trackid", "MusicRecognition", "Measure local music identification on real microphones with known and absent tracks.",
         "Verify true and false matches in different rooms, interruptions and permission loss. Local matching cannot identify music outside the chosen library."),
        ("P2", "fm", "FMRadio", "Investigate actual target tuner/vendor API; implement native station/tuning/audio controls only if supported.",
         "Verify the chosen Android radio app on a real handset. Launcher channel notes do not control the tuner."),
        ("P2", "remaining-settings-and-organizer", "Menu_ViewNotes Menu_ViewAllToDos Menu_CalendarMain MenuItem_SetTemporaryAlarm Settings_Background_Id Display_SetTheme_Id", "Audit every internal option below; check planner layouts and alert delivery, alarms, wallpaper/theme/shortcut behavior.",
         "Preserve exact observed option identities; source-backed functional tests for each effect and original layout comparisons remain required."),
        ("P3", "conditional-services-hooks", "SimApplicationToolkit MenuItem_Bt_HID Settings_Synchronisation Settings_DeviceManagement OperatorWebPage InfoBrowserDemo", "Separate missing native local pages/store from SIM/accessory/service/platform execution limits; recover dynamic hook registration only as source evidence permits.",
         "No invented labels for unnamed hooks; read-only evidence does not authorize hardware/firmware-goal revival or protected reset/security changes."),
    ]
    queue = []
    for priority, id_, ids, task, acceptance in app_queue:
        exact = ids.split()
        queue.append({"priority": priority, "id": id_, "status": "candidate_remaining_work",
            "original_ids": exact, "original_occurrence_paths": [d["original_occurrence_path"] for d in declarations if d["original_id"] in exact],
            "task": task, "acceptance_evidence_needed": acceptance, "authorization": "planning only; this source audit performs none of the runtime actions"})

    duplicate_ids = {k: v for k, v in Counter(d["original_id"] for d in declarations).items() if v > 1}
    counts = lambda rows: {k: sum(r["classification"] == k for r in rows) for k in CATEGORIES}
    # Pin all Code memo source; the reviewed rule above describes only its implemented subset.
    codememo_files = [p.relative_to(a.root).as_posix() for p in sorted(a.path(JAVA).rglob("*Code*Memo*.java"))]
    for p in codememo_files:
        a.read(p)
    static_apps = json.loads(a.read("research/offline-feature-inventory/static-app-resources.json"))
    dynamic_app_families = []
    suites = {"FotoQuestFishing.jar": ("Games", "fotoquest"), "Solitaire4Pack.jar": ("Games", "solitaire"),
              "FaceWarp.jar": ("Applications", "facewarp"), "PhotoMate.jar": ("Applications", "photomate")}
    for jar in static_apps["jars"]:
        parent, suite = suites.pop(Path(jar["phone_path"]).name)
        source = "jme-native-tests/inspect_originals.py"
        declaration = next(line for line in a.read(source).splitlines() if line.strip().startswith(f"'{suite}':"))
        if jar["jar_sha256"] not in declaration:
            raise ValueError(f"Suite digest differs from inventory: {suite}")
        dynamic_app_families.append({"original_jar_phone_path": jar["phone_path"], "original_jar_sha256": jar["jar_sha256"],
            "original_element_id": None, "original_parent_id": parent, "suite_asset_id": suite,
            "classification": UNKNOWN, "device_function_verified": False,
            "implementation": "Fixed native selector and prepared-suite loader exist. Individual original suite behavior remains unverified.",
            "content_limits": ("Photo Mate has three local modules and six missing payloads. Installer defaults are inferred. " if suite == "photomate" else "") +
                              "No camera, messaging or HTTP access. Rendering, input, media, storage and progression need Android qualification.",
            "evidence": [E("research/offline-feature-inventory/static-app-resources.json", jar["jar_sha256"]),
                         E(source, declaration.strip()), E("jme-native-tests/prepare_originals.py", "in JARS.items()"),
                         E("android-launcher/native-shell/build.gradle", "jme-study/prepared-assets"),
                         E(JAVA + "jme/SonyJmeApp.java", f'"{suite}"'), E(JAVA + "AppMenuPins.java", "toggle("), E(JAVA + "jme/JmeActivity.java", "new DexClassLoader"),
                         E(BASE + "AndroidManifest.xml", ".jme.JmeActivity")]})
    if suites:
        raise ValueError("Missing original suite inventory rows")
    report = {
        "schema_version": 1,
        "scope": "FULL native firmware app-shell work queue; bounded source census, not full app fidelity acceptance and not the original firmware hardware goal",
        "rules_version": 2,
        "bounds": {"max_files": MAX_FILES, "max_file_bytes": MAX_FILE, "max_total_bytes": MAX_TOTAL,
                   "menu_declarations_expected": 309, "historical_operations_expected": 406, "observed_internal_option_rows_expected": 293,
                   "no_network_build_device_git_or_firmware_execution": True},
        "source_menu": {"path": MENU, "original_phone_path": "/tpa/preset/system/menu/menu.ml",
                        "note": "Actual menu source is named menu.ml; no separate actualmenu.ml file was used. Exact original 79106-byte menu-00.xml/provenance hash equality required.",
                        **a.pins[MENU]},
        "classification_definitions": {
            NATIVE: "A concrete native functional subset has real backend code. Runtime permission/service gates and remaining original parity are explicit; not device verified or full original app implemented.",
            MENU_ONLY: "Original inline menu/container or named leaf only; generic unimplemented message does not count as a functional backend.",
            UNAVAILABLE: "Explicit unsupported/deferred handler OR reviewed alternate surface that does not implement the named original function. Alternate backend writes/diagnostics do not close original function.",
            REDIRECT: "An external Android application handles the named operation, such as a share target.",
            UNKNOWN: "Dynamic registration, individual suite behavior or exact command/backend correspondence remains unverified. Historical firmware evidence does not establish Android coverage."},
        "counts": {"menu_declarations": len(declarations), "unique_original_ids": len({d["original_id"] for d in declarations}),
            "internal_leaves": sum(d["kind"] == "internal_leaf" for d in declarations),
            "inline_containers": sum(d["kind"] == "inline_container" for d in declarations),
            "menu_classifications": counts(declarations),
            "leaf_classifications": counts([d for d in declarations if d["kind"] == "internal_leaf"]),
            "observed_internal_option_rows": len(internal), "observed_internal_classifications": counts(internal),
            "historical_operation_records": len(operations), "historical_operation_classifications": counts(operations),
            "current_native_device_function_passes_established_by_this_audit": 0},
        "registered_module_order": order, "modules": module_reports,
        "dynamic_java_app_families": dynamic_app_families,
        "manifest_components": [{"tag": n.tag, "name": n.get("{http://schemas.android.com/apk/res/android}name"), "exported": n.get("{http://schemas.android.com/apk/res/android}exported")} for n in ET.fromstring(manifest).iter() if n.tag in {"activity", "service", "receiver", "provider"}],
        "duplicate_original_ids": duplicate_ids,
        "verification": {"this_run": "Source structure/hash/anchor/census checks only; no Java compilation, unit-test execution or device control.",
            "historical_firmware": "406 operations/293 options are preserved from the frozen source registry. Later firmware research may supersede statuses; none transfers to the Android port.",
            "prior_android": "native-validation.md records earlier navigation/resource/adapter checks and separate native shell/service observations. This source census does not independently replay or promote those runtime results.",
            "new_shell_runner": "SonyShellDeviceTest source/contract tests denied-role native surfaces and intercepts other activities; even a passed run would not establish real Call/Send/Record/Play/settings writes.",
            "codememo_candidate_files": codememo_files,
            "codememo_qualification": "Native code, registration precedence and successful host tests reviewed. Classification describes a functional subset; device evidence and complete original parity are separate. Later source changes require regeneration and review."},
        "critical_route_findings": [
            {"original_id": "MusicRecognition", "native_alias": "TrackID", "finding": "Exact original ID reaches offline fingerprint matching against a user-selected music library.", "evidence": [E(JAVA + "media/SonyMediaApp.java", 'case "MusicRecognition":')]},
            {"original_id": "PictureEditor", "finding": "Imaging registered before media; real native photo editor wins over media's older picture viewer. media-native.md alone understates current route.", "evidence": [E(JAVA + "NativeLauncherActivity.java", "new dev.k770.nativeui.imaging.SonyImagingApp(sonyUi)"), E(JAVA + "imaging/SonyImagingApp.java", '"PictureEditor".equals(id)')]},
            {"original_id": "RSS_Reader", "finding": "Dedicated native RSS module precedes the legacy imaging fallback.", "evidence": [E(JAVA + "rss/SonyRssApp.java", '"RSS_Reader".equals(originalEntryId)')]},
            {"original_id": "Menu_CodeWallet", "finding": "Code memo precedes Organizer's obsolete deferred handler.", "evidence": [E(JAVA + "codememo/SonyCodeMemoApp.java", '"Menu_CodeWallet".equals(originalEntryId)')]}],
        "declarations": declarations, "observed_internal_options": internal, "historical_operations": operations,
        "prioritized_candidate_work": queue,
        "completeness_limits": [
            "309 declarations are all exact original resource occurrences, not 309 independently implemented apps. Duplicate IDs remain distinct by original occurrence path.",
            "293 observed internal options and 406 historical operation records overlap; do not sum them into a function denominator or a completion percentage.",
            "Internal rows use explicit per-command effect mappings or reviewed missing commands; remaining rows stay unverified. Functional parent rows never upgrade descendants.",
            "Original symbols/textid values are copied unchanged. Human task descriptions are annotations, never substitute original resource names.",
            "Compiled firmware/JAR-generated and newly discovered menus, exhaustive inputs, languages and conditional descendants remain open beyond this finite census.",
            "This audit does not certify implementation fidelity, service retirement, security strength or device behavior; no historical hardware work is resumed."],
        "input_pins": []}
    a.read(OUT + "/build_coverage.py")
    report["input_pins"] = [a.pins[p] for p in sorted(a.pins)]
    return report


def readme(report):
    c = report["counts"]
    lines = ["# Native app coverage and remaining work", "",
        "Source-only audit of the full native firmware app-shell requirement. No builds, devices, network, Git or original-firmware execution. This does not revive the independent firmware/hardware goal.", "",
        "`coverage.json` retains all **309 original declarations** by exact XML occurrence path, including duplicate IDs, labels/textids, attributes, links and source lines. The bundled actual file is `menu.ml`, byte-identical to the inventory's original `menu-00.xml` (79,106 bytes; SHA256 in JSON). It is not a reconstructed English menu.", "",
        f"There are **{c['inline_containers']} inline containers / {c['internal_leaves']} internal leaves**, and **{c['unique_original_ids']} unique IDs**. Classification counts apply to occurrences:", "",
        "| Classification | All declarations | Internal leaves |", "| --- | ---: | ---: |"]
    for cat in CATEGORIES:
        lines.append(f"| `{cat}` | {c['menu_classifications'][cat]} | {c['leaf_classifications'][cat]} |")
    lines += ["", "**Native functional means the stated subset has actual backend code; it does not mean complete Sony functionality or device verification. Zero current-module real-function device passes are established by this audit.** Each row states implementation limits, original parity and evidence. Menu/status screens alone never establish an implementation.", "",
        f"The report also preserves **406 historical firmware operation records** and **293 observed internal option occurrences (68 menus)**. Explicit command/effect audit identifies **{c['observed_internal_classifications'][NATIVE]} internal options** and **{c['historical_operation_classifications'][NATIVE]} operation records** with a matching native functional subset; **{c['observed_internal_classifications'][UNKNOWN]} options / {c['historical_operation_classifications'][UNKNOWN]} operations remain unverified**. Other rows record menu-only commands or external Android handoffs. These sets overlap and are not an additive completion denominator. Original firmware successes are reference evidence, not Android passes; later firmware outcomes may supersede their frozen statuses.", "",
        "Original internal option IDs were not published; exact observed labels and stable inventory pointers are retained instead of invented IDs. Matching Android effects do not certify original command placement, exact historical inputs or full behavior. The four original bundled JAR identities and parent routes are separately listed in `dynamic_java_app_families`, even though no inline app model exists in menu.ml.", "",
        f"The host registers **{len(report['modules'])} modules** through direct constructor calls. Registration order is " + ", ".join(m["module"] for m in report["modules"]) + ". Separate runtime evidence is in native-validation.md; this census does not independently replay it. The shell surface runner blocks real calls, sends, recording, playback, writes and imaging activities; a surface test cannot close those workflows.", "",
        "Important scope findings:", "",
        "- `PictureEditor` reaches imaging before media, so the native PhotoDJ editing subset exists despite older media documentation describing only a viewer.",
        "- TrackID uses a local fingerprint index of selected songs. Online catalog access and real acoustic accuracy remain unverified.",
        "- `RSS_Reader` has a dedicated native subscription/parser/cache/reader/refresh implementation. Full original parity, enclosures, authentication and background scheduling remain open. PlayNow has no verified service endpoint.",
        "- FM has an unsupported page and no tuner backend/public Android API. Hardware/vendor feasibility remains open.",
        "- Phonebook has a five-tab editor, local groups, keypad search and selective vCard transfer. File manager opens .vcf files in the new contact flow. Validate multiple-number edits, aggregation and permissions on a disposable Android provider.",
        "- Write new routes picture and voice messages to MMS and email to Email. MMS uses picked media, confirmed camera photos, AMR voice recordings, contact lookup, private drafts, a separate non-draft list, bounded PDUs and carrier downloads. Manual is the default. Automatic retrieval requires a confirmed server and SIM. Layout and size are local preferences. The profile page offers Android APN settings. No carrier transaction is verified.",
        "- Email has local accounts, encrypted storage, folders, text composition and TLS transport code for IMAP, POP3 and SMTP. AutoConfig gives manual guidance and Debug shows counts. OAuth, full attachment support and verified delivery remain open.",
        "- MusicDJ has a four-lane pattern editor, local save/open, MIDI conversion and playback code. VideoDJ has a visual timeline, preview and silent MP4 export. Pattern packaging, audible output, codec compatibility and exported media remain unverified.",
        "- Games lists FotoQuestFishing and Solitaire 4 Pack. Applications lists FaceWarp and Photo Mate. Both keep their built-in Java ME suites, use a dedicated loader for prepared DEX assets and accept Android app shortcuts. Applications also has an Android apps extension with keypad search, favourites, folders and current-user app shortcuts. Reading shortcuts requires Android Home access. The four inventory digests match preparation declarations. The inventory alone does not establish Java ME runtime compatibility. Photo Mate has three local modules, inferred installer defaults and six missing payloads.",
        "- Diagnostics for Bluetooth/carrier/APN/Java/streaming operations do not implement those operations. Screen timeout, lock delay and Android app locale remain separate from Sony screensaver, keypad and LNG menu controls. Profiles now preserve seven original names with local edit/rename/reset and explicit Android Apply; initial/reset values are the labeled captured Android baseline.",
        "- Messaging supports local text, phone number and physical keypad search within loaded SMS folders and conversations. Use number in the reader opens a reviewed editor handoff. No background index or automatic call, send or contact write.",
        "- SMS settings now include app-local delivery-report policy, service-centre/voicemail overrides and an incoming-alert gate. The message alert chooser includes Click, six numbered alerts and Drops message. Android notification settings apply. These choices do not provision the SIM/carrier. Music includes the recovered library, Now playing, local playlists, shuffle, loop, five-band equalizer and stereo widening settings. Cold restore stays silent. Live audio effects depend on the Android device and output route.",
        "- Code memo is registered before Organizer and implements native encrypted storage, setup/unlock/checkword, CRUD, passcode change and lifecycle locking. Its cryptography is a new format; original security equivalence is not claimed.", "",
        "Prioritized next steps (full acceptance criteria and exact ID/path lists are in `prioritized_candidate_work`):", "",
        "1. Qualify native phone/contacts/Telecom, SMS/provider/delivery/drafts, and real settings readback with isolated authorized fixtures; implement original message settings and missing native language/profile/screensaver behavior.",
        "2. Qualify MMS and email storage and transport, then extend contact and call settings; qualify and extend RSS/Code memo. Qualify media, SAF, Camera2 streams, microphone opt-in, MMS photo return and PhotoDJ save/reopen.",
        "3. Verify MusicDJ playback, VideoDJ output and each Java ME suite on Android; measure TrackID microphone accuracy and investigate target FM capability; audit conditional service/accessory hooks individually.", "",
        "Reproduce from the full emulator research workspace root (Python 3.12 standard library). The Android-only public source snapshot retains this report but does not include the separate research registry inputs:", "", "```powershell",
        "python android-launcher/fidelity/app-scope/build_coverage.py --project-root .",
        "python android-launcher/fidelity/app-scope/build_coverage.py --project-root . --check", "```", "",
        f"The first command writes only `coverage.json` and this README beside the script. `--check` writes nothing and compares deterministic regenerated bytes. Source hashes, exact routing anchors, original menu equality, counts and unique occurrence paths are validated; drift fails rather than silently expanding the census. Bounds: {MAX_FILES} input files, 8 MiB each, 32 MiB total, XML depth 64 / 5,000 nodes, output 8 MiB. No recursive project-wide search is performed. Classification judgments are explicit rules in the script and require review when implementation changes; structural checks are not functional tests.", "",
        "All source pins and historical evidence references are project-relative and kept in the JSON. No root files or project-memory files are edited. The root integrator can capture these findings in project memory after integration.", ""]
    return "\n".join(lines)


def main():
    parser = argparse.ArgumentParser(description=__doc__)
    parser.add_argument("--project-root", type=Path, required=True)
    parser.add_argument("--check", action="store_true")
    args = parser.parse_args()
    a = Audit(args.project_root)
    output = a.path(OUT)
    if output.resolve() != Path(__file__).resolve().parent:
        raise ValueError("Script must execute in its declared project output directory")
    report = build(a)
    products = {"coverage.json": json.dumps(report, ensure_ascii=False, indent=2) + "\n", "README.md": readme(report)}
    for name, value in products.items():
        data = value.encode("utf-8")
        if len(data) > MAX_FILE:
            raise ValueError("Output bound exceeded")
        path = output / name
        if path.resolve().parent != output.resolve():
            raise ValueError(f"Output target escapes assigned directory: {name}")
        if args.check:
            if not path.is_file() or path.read_bytes() != data:
                raise ValueError(f"Stale report: {name}; regenerate and review source drift")
        else:
            path.write_bytes(data)
    print(json.dumps({"result": "PASS", "mode": "check" if args.check else "generate", "counts": report["counts"], "input_files": len(a.pins)}, ensure_ascii=True))


if __name__ == "__main__":
    try:
        main()
    except (ValueError, KeyError, OSError, ET.ParseError) as error:
        print(f"FAIL: {error}", file=sys.stderr)
        sys.exit(1)
