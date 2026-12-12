# Push service indications

The Allow and sender screens follow pim-followup-01 frames 159 through 181.
The companion study compares five radio placements, the globe and three SMS
case indicators against original opaque pixels. The study needs the research
captures. The Java checks run independently with Java 8 or later.

From the Android project directory, create a temporary output directory and run

```powershell
$out = New-Item -ItemType Directory -Path (Join-Path $env:TEMP ([guid]::NewGuid()))
$p = "native-shell/src/main/java/dev/k770/nativeui/push"
javac -d $out.FullName "$p/PushPolicy.java" "$p/ServiceIndication.java" fidelity/push-native-tests/PushPolicyTest.java
java -cp $out.FullName dev.k770.nativeui.push.PushPolicyTest
```

Reception starts disabled. The Allow screen has a right softkey for the
local inbox. A protected Android WAP Push broadcast and default SMS role
are required. Platform delivery and sender extras vary. Exact matching of
service centre numbers or IPv4 addresses cannot authenticate senders.

The parser accepts a bounded subset of UTF-8 SI 1.0 WBXML with no string
table. Links remain inert text. There is no fetch or execution. Always ask
retains only the latest pending item and checks its ID on approval. The
inbox holds up to 20 accepted items. Tests use synthetic data. Live carrier
delivery and full firmware visual equivalence remain unverified.
