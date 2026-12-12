# Native RSS reader

`dev.k770.nativeui.rss.SonyRssApp(SonyUi)` implements `SonyApp`, reports
`appId() == "rss"`, and accepts only the original `RSS_Reader` entry. Register
it before `SonyImagingApp`, which historically claimed that entry. This app
draws its own feed lists, article lists, article text, confirmation screens and
editors through the original 240x320 Sony Canvas primitives. It does not launch
an Android reader or browser as its primary action.

## Functional scope and keys

- New feed opens a www. address editor. Go to validates locally, assumes
  HTTPS for a bare hostname, and suggests the host as the editable name.
  Save is offline. The name confirmation is an Android adaptation.
- On a feed, center opens cached items. Update explicitly refreshes it.
  More offers Update now, Schedule update, Delete, Information, New feed,
  Update all and Settings. Edit subscription is an additional native command.
  Scheduling shows an unavailable notice. Update all stages every result and
  commits once. A failed fetch leaves the existing cache unchanged.
- Information displays the title, address, local refresh date and approximate
  UTF-8 size of cached article titles and bodies. Settings controls roaming
  for feed retrieval. Home network requires a non-roaming network. Any network
  allows roaming. Each redirect repeats the check and binds the connection
  to the checked network. This setting does not control browser links.
- The retained pim-followup-01 frames 73, 75, 77, 79, 85, 87, 89 and 97
  establish menu order, connection choices and address-first entry. See
  rss-native-tests/rss-icons.json for measured placements. No legacy online
  feeds or fabricated articles are installed.
- Feed list: first row is Refresh; remaining rows are native cached articles.
  An asterisk marks unread articles. Opening an article saves its read state.
  Up/Down scrolls article text; More offers Open link when available and Mark
  unread. Back returns to the article list. Menu opens subscription options.
- Text uses `SonyEditor`: physical alphabet input, numeric multi-tap, hold a
  number key for its digit, Left/Right moves and Clear deletes. In the URL
  editor, `*` or More opens a native symbol list for `/:.-_?=&%+#~*`.
- Edit saves the name and URL; changing the URL clears that subscription's old
  items. Duplicate exact normalized URLs are refused.
- Open link is an explicit secondary boundary to the app's own
  `dev.k770.nativeui.imaging.NativeBrowserActivity`, with extras
  `entry=InternetServices` and `url=<validated HTTP(S)>`. The browser must consume
  the URL extra; the parent implemented this adapter outside the RSS package.

## Data, networking and lifecycle

RSS 2.0 and Atom 1.0 are parsed locally: feed/item title, RSS guid or Atom id,
plain article content/description/summary, alternate HTTP(S) link and publication
or update date. Date strings are shown as supplied. RSS encoded HTML and Atom
XHTML are projected to text, never executed. Relative links use the final
response URL as their base. Refresh replaces the feed's bounded item window and
preserves read state for stable IDs. Items outside that window are dropped.

Limits: 10 subscriptions, 30 items per feed, 160 UTF-16 code units per title,
4000 per article, 512 per ID, 96 per date, 2048 per URL, 1 MiB per XML response,
32 XML levels, 20,000 elements, and a 4 MiB encoded cache. SAX external general
and parameter entities are disabled; a mandatory lexical handler rejects every
DTD, including internal entity declarations, and entity resolution is denied.
XML declaration encodings are respected.

Only explicit feed updates perform retrieval. No startup fetch, timers,
subscriptions, scheduling, firmware service URLs or new external dependencies
are used. Each fetch uses `HttpURLConnection`, at most four manual redirects,
HTTP(S) validation at every hop, no URL userinfo, no HTTPS-to-HTTP downgrade,
6-second connect/read timeouts, an independently checked 25-second monotonic
budget, and an actual streamed byte cap. Compressed responses are refused
(`Accept-Encoding: identity`). The deadline is cooperative: DNS resolution or a
platform network call may outlast its check; it is not a hard real-time cutoff.
There is one worker and at most one queued job, not an unbounded task queue.

The cache is an app-private, versioned, length-checked binary file
`files/sony-rss-v1.bin`, written through Android `AtomicFile`. All cache I/O and
network parsing run on the single worker. Failed writes preserve the prior
file. Oversized or damaged caches fail closed without being overwritten. Read
state and explicit subscription edits persist; no Java object deserialization
is used. A full cache reports a limit error rather than silently deleting feeds.

Pause cancels the pending task and disconnects its active HTTP connection;
generation checks discard stale main-thread callbacks. Resume loads only the
local cache. Cancellation while a save has already committed can leave either
the previous or new atomic snapshot; resume reloads the committed snapshot.
Destroy stops the executor and removes posted callbacks. Bundle state stores
navigation and bounded editor drafts, not the article cache. A canceled or
recreated refresh is never resumed automatically.

## Verification

Run without Gradle:

```powershell
powershell.exe -NoProfile -ExecutionPolicy Bypass -File android-launcher/fidelity/rss-native-tests/Test-Rss.ps1 -Api35
```

Verified on 2026-12-12: **64 host checks pass**, covering RSS/Atom, XML encoding,
content precedence, relative links, read-state round trips and merge, duplicate
IDs, malformed input, DTD/XXE, document/field/depth/node/item/cache limits,
length-checked cache corruption, HTTP(S) URL bounds, local HTTP fetches,
redirects, cancellation, deadline bounds, HTTP error/size/encoding rejection.
All seven RSS production sources compile against Android API 35 with Java 8
syntax/bytecode. Javac emits its usual source/target bootstrap-classpath
warning. Host class output is printed in a unique temporary directory; the
repository build is not modified.

For optional loopback testing, the dependency-free fixture can be started
explicitly with `python android-launcher/fidelity/rss-native-tests/serve_fixture.py
--port 8789`. It binds only to 127.0.0.1 and serves `/rss.xml`, `/atom.xml`,
`/redirect` and DTD-rejection fixture `/unsafe.xml`. Emulator access can use
`http://10.0.2.2:8789/rss.xml` or a separately configured reverse port.

On API 36, IntegratedAppsDeviceTest opened the address editor and checked its
initial prefix and cursor. It injected a temporary in-memory feed, rendered
the list, More panel, Information and Allow connection choices and verified
that Back discarded the proposed change. No live feed request or actual
roaming transition was involved.

## Honest limits

This is a finite functional native RSS subset, not a reconstruction of every
firmware RSS screen or pixel-verified firmware behavior. It has no RSS 1.0/RDF,
OPML import/export, enclosures, article images, feed discovery, authentication,
conditional HTTP, background refresh, notification service, full HTML renderer,
date sorting, feed search or cloud sync. Atom `xml:base` overrides and remote
content `src` are not followed. Numeric HTML entities embedded inside HTML
strings can remain textual. Only the cached 30-item window retains read state;
changed publisher IDs can appear unread. New workflow labels use the existing
Sony text resolver with literal fallbacks; individual RSS workflow layout/text
parity with the original firmware has not been measured. Article text is limited
to what the publisher included; Open link is optional and user initiated.
