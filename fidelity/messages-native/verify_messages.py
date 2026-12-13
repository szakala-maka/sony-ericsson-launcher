"""Read-only host checks; compile actual Messages + shared UI against API35. No Gradle/device actions."""
import json
import hashlib
import os
from pathlib import Path
import subprocess
import tempfile
import xml.etree.ElementTree as ET

HERE = Path(__file__).resolve().parent
PROJECT = HERE.parents[2]
SRC = PROJECT / "android-launcher/native-shell/src/main"
JAVA = SRC / "java"
OWNED = JAVA / "dev/k770/nativeui/messages"


def main():
    sdk = Path(os.environ.get("ANDROID_SDK_ROOT") or os.environ["ANDROID_HOME"])
    jdk = Path(os.environ["JAVA_HOME"]) / "bin"
    android = sdk / "platforms/android-35/android.jar"
    entries = {
        "Msg_Sett_SMS": "MENU_MSG_SMS_SETTINGS_TXT",
        "Msg_Sett_SMS_ServiceCentre": "MENU_MSG_SMS_SETTINGS_TXT",
        "Msg_Sett_Unified_DeliveryReport": "MSG_UI_DELIVERY_REPORT_TXT",
        "Msg_Sett_VoiceMail": "SMS_UI_VOICEMAIL_MENU_SET_VM_NO_TXT",
        "Msg_Sett_MessageAlert": "MENU_MESSAGE_ALERT_TXT",
    }
    menu = ET.parse(SRC / "assets/sony/fs/tpa/preset/system/menu/menu.ml")
    for entry, symbol in entries.items():
        declarations = [e for e in menu.iter("element") if e.get("id") == entry]
        assert declarations, entry
        assert any(e.find(f"label[@textid='{symbol}']") is not None for e in declarations), (entry, symbol)
    for duplicate in ("Msg_Sett_MessageAlert", "Msg_Sett_VoiceMail"):
        assert sum(e.get("id") == duplicate for e in menu.iter("element")) == 2, duplicate
    labels = {item["symbol"]: item["english"] for item in json.loads((SRC / "assets/sony/linked/menu-links.json").read_text(encoding="utf-8"))["labels"]}
    expected = {"MENU_MSG_SMS_SETTINGS_TXT": "Text message", "MSG_UI_DELIVERY_REPORT_TXT": "Delivery report", "SMS_UI_VOICEMAIL_MENU_SET_VM_NO_TXT": "Voicemail number", "MENU_MESSAGE_ALERT_TXT": "Message alert"}
    for symbol, english in expected.items():
        assert labels[symbol] == english, (symbol, labels[symbol])
    assert labels["MENU_MSG_MESSAGE_ALERT_TXT"] == labels["MENU_MESSAGE_ALERT_TXT"]
    receiver = (OWNED / "SmsStatusReceiver.java").read_text(encoding="utf-8")
    assert receiver.index("getResultCode()") < receiver.index("pending=goAsync()")
    assert "PendingIntent.FLAG_MUTABLE" in receiver and "new Intent(c,SmsStatusReceiver.class)" in receiver
    notifications = (OWNED / "MessageNotifications.java").read_text(encoding="utf-8")
    channels = (OWNED / "MessageChannels.java").read_text(encoding="utf-8")
    assert channels.count("new NotificationChannel(") == 1 and 'BASE="sony_messages"' in channels
    assert "deleteNotificationChannel" not in channels
    assert "MessageChannels.forPost" in notifications
    assert notifications.count('true,"Msg_Inbox"')==2 and notifications.count('false,"Msg_')==2
    palette = json.loads((PROJECT / "android-launcher/fidelity/editor-firmware-study/symbol-palette-verification.json").read_text(encoding="utf-8"))["source_table"]
    assert palette["address"] == "0x45cd424c" and palette["bytes"] == 98
    assert hashlib.sha256(bytes.fromhex(palette["hex"])).hexdigest() == palette["sha256"]
    print("PASS five exact source-backed settings routes, duplicate declarations/labels, result capture and bounded notification channels", flush=True)
    with tempfile.TemporaryDirectory(prefix="sony-messages-validation-") as temporary:
        output = Path(temporary)
        compile_base = [str(jdk / "javac.exe"), "-encoding", "UTF-8", "-source", "8", "-target", "8", "-classpath", str(android), "-sourcepath", str(JAVA), "-d", str(output)]
        subprocess.run([*compile_base, *[str(OWNED / (name + ".java")) for name in ("MessageRules", "MessageSettingsPolicy", "MessageDispatchPolicy", "MessageSettings")], str(HERE / "MessageRulesTest.java"), str(HERE / "MessageSettingsTest.java")], check=True)
        for test in ("MessageRulesTest", "MessageSettingsTest"):
            subprocess.run([str(jdk / "java.exe"), "-cp", os.pathsep.join((str(output), str(android))), "dev.k770.nativeui.messages." + test], check=True)
        subprocess.run([*compile_base, *map(str, sorted(OWNED.glob("*.java"))), str(HERE / "MessageTrackingTest.java")], check=True)
        subprocess.run([str(jdk / "java.exe"), "-cp", os.pathsep.join((str(output), str(android))), "dev.k770.nativeui.messages.MessageTrackingTest"], check=True)
        lifecycle = output / "lifecycle"
        lifecycle.mkdir()
        stub_root = HERE / "host-stubs"
        controller_sources = [OWNED / (name + ".java") for name in ("SonyMessagesApp", "TemplatePanel", "TemplateStore", "MessageContacts", "MessageRules", "MessageSettings", "MessageSettingsPolicy", "MessageDispatchPolicy")]
        controller_tests = ("MessageSettingsLifecycleTest", "MessageComposeLifecycleTest", "MessageContactsTest", "MessageSendReviewTest", "MessageRecipientMoreTest", "MessageCopyTest", "MessageExitTest", "MailboxTest", "PictureTemplateTest")
        lifecycle_tests = [HERE / (name + ".java") for name in ("MessageSettingsTest", *controller_tests, "MessageSymbolsTest")]
        subprocess.run([str(jdk / "javac.exe"), "-encoding", "UTF-8", "-source", "8", "-target", "8", "-classpath", str(android), "-sourcepath", os.pathsep.join((str(stub_root), str(JAVA))), "-d", str(lifecycle), *map(str, sorted(stub_root.rglob("*.java"))), *map(str, controller_sources), str(JAVA / "dev/k770/nativeui/SonyApp.java"), str(JAVA / "dev/k770/nativeui/SonyEditor.java"), str(JAVA / "dev/k770/nativeui/OriginalSymbolPalette.java"), *map(str, lifecycle_tests)], check=True)
        for test in controller_tests:
            subprocess.run([str(jdk / "java.exe"), "-cp", os.pathsep.join((str(lifecycle), str(android))), "dev.k770.nativeui.messages." + test], check=True)
        subprocess.run([str(jdk / "java.exe"), "-cp", os.pathsep.join((str(lifecycle), str(android))), "dev.k770.nativeui.messages.MessageSymbolsTest", palette["hex"], palette["sha256"]], check=True)
    print("PASS Java8/API35 javac of actual Messages and shared UI; no device actions or actual SMS sends", flush=True)


if __name__ == "__main__":
    main()
