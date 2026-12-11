package dev.k770.nativeui;

import java.io.ByteArrayInputStream;
import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import javax.xml.parsers.DocumentBuilderFactory;
import org.w3c.dom.Document;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;

/** Host-only tests; no JUnit, Android runtime, emulator, or network required. */
public final class OriginalMenuTest {
    private static int assertions;

    public static void main(String[] args) throws Exception {
        if (args.length != 1) throw new IllegalArgumentException("Expected real menu-00.xml path");
        byte[] source = Files.readAllBytes(Paths.get(args[0]));
        equal(79106, source.length, "original recovered source length");
        equal("9f2e48dba3ae8f08dcf7337bdf2b00444c9a32975c079a32bbe79f3cc8e2f35c", hash(source), "original SHA-256");
        OriginalMenu model = OriginalMenu.parse(source);
        compareDocument(source, model);
        realDeclarations(model);
        roundTrips(source, model);
        resources(model);
        unknownXml();
        malformedAndSecurity();
        limits();
        System.out.println("PASS OriginalMenuTest: " + assertions + " assertions; original XML and security/resource controls");
    }

    private static void realDeclarations(OriginalMenu model) throws Exception {
        equal("mml", model.root().name, "root");
        equal("1.0", model.root().attribute("ver"), "version");
        equal(42, model.menus().size(), "all menus");
        equal(309, model.entries().size(), "all elements");
        equal(false, model.isRuntimeComplete(), "static XML is not a runtime");
        equal("Victoria_Generic_Id", model.menus().get(0).id(), "outer menu identity");
        List<String> rootEntries = new ArrayList<String>();
        for (OriginalMenu.Entry entry : model.uniqueMenu("Victoria_Generic_Id").entries()) rootEntries.add(entry.id());
        equal(Arrays.asList("MainMenu", "Settings_EditProfiles_Id", "Hidden_Elements_Id"), rootEntries, "root ordering");
        OriginalMenu.Menu desktop = model.uniqueMenu("MainMenu");
        equal("DesktopTopMenuGFX2", desktop.layout(), "original layout name");
        equal("MapToKeypad", desktop.accelerators().get(0).text(), "original accelerator");
        equal("4", desktop.highlights().get(0).text(), "original highlight; no index conversion");
        equal(Arrays.asList(OriginalMenu.Requirement.RUNTIME_VISIBILITY, OriginalMenu.Requirement.LAYOUT_GEOMETRY,
                OriginalMenu.Requirement.ACCELERATOR_MAPPING, OriginalMenu.Requirement.HIGHLIGHT_INTERPRETATION),
                desktop.runtimeRequirements(), "unrecovered menu behavior explicit");
        List<String> ids = new ArrayList<String>();
        for (OriginalMenu.Entry entry : desktop.entries()) ids.add(entry.id());
        equal(Arrays.asList("PlayNow", "OperatorWebPage", "InternetServices", "Entertainment", "Camera", "Messaging",
                "MediaPlayer", "FileManager", "Phonebook", "MenuItem_SetTemporaryAlarm", "DesktopCallListLink_Hook_Id",
                "Calls", "Organizer", "Settings"), ids, "ALL 14 source declarations in original order");
        equal("next", desktop.entries().get(0).replacement(), "first replacement declaration");
        equal("next", desktop.entries().get(10).replacement(), "second replacement declaration");
        equal("icons", desktop.entries().get(0).lock(), "original lock attribute");
        equal(null, desktop.entries().get(1).replacement(), "replacement absence preserved");
        OriginalMenu.Entry playNow = desktop.entries().get(0);
        equal("DIL_PRE_PLAY_LINK_TXT", playNow.labels().get(0).textId(), "original text ID");
        equal(Arrays.asList("unselected", "selected", "shortcut"), Arrays.asList(playNow.icons().get(0).position(),
                playNow.icons().get(1).position(), playNow.icons().get(2).position()), "icon state order");
        equal("PREPLAY_DESKTOP_SELECTED_ICN", playNow.icons().get(1).identifier(), "selected icon ID");
        equal("internal", playNow.icons().get(1).source(), "icon source");
        check(playNow.runtimeRequirements().contains(OriginalMenu.Requirement.REPLACEMENT_SELECTION), "replacement unresolved");
        check(playNow.runtimeRequirements().contains(OriginalMenu.Requirement.LOCK_POLICY), "lock unresolved");
        check(playNow.runtimeRequirements().contains(OriginalMenu.Requirement.INTERNAL_ACTION), "action unresolved");
        equal(2, model.menusById("Menu_DataComSettings").size(), "duplicate menu identity is not overwritten");
        check(!model.menusById("Menu_DataComSettings").get(0).xml.path.equals(
                model.menusById("Menu_DataComSettings").get(1).xml.path), "duplicate menus have distinct occurrence paths");
        fails(IllegalArgumentException.class, () -> model.uniqueMenu("Menu_DataComSettings"), "ambiguous lookup refuses first match");
        fails(IllegalArgumentException.class, () -> model.uniqueMenu("missing"), "missing lookup refuses guessed menu");
        equal(0, model.elementsById("missing").size(), "missing element");
        int icons = 0, links = 0, labels = 0, textIds = 0, literal = 0, replacements = 0, locks = 0;
        Set<String> paths = new HashSet<String>();
        Map<String, Integer> positions = new LinkedHashMap<String, Integer>();
        for (OriginalMenu.Menu menu : model.menus()) {
            labels += menu.labels().size();
            for (OriginalMenu.Label label : menu.labels()) if (label.textId() != null) textIds++;
        }
        for (OriginalMenu.Entry entry : model.entries()) {
            equal(OriginalMenu.Visibility.UNRESOLVED, entry.visibility(), "no implicit visible declaration: " + entry.id());
            check(entry.runtimeRequirements().contains(OriginalMenu.Requirement.RUNTIME_VISIBILITY), "visibility condition explicit");
            check(paths.add(entry.xml.path), "unique occurrence path: " + entry.xml.path);
            if (entry.replacement() != null) replacements++;
            if (entry.lock() != null) locks++;
            labels += entry.labels().size();
            for (OriginalMenu.Label label : entry.labels()) {
                if (label.textId() != null) textIds++;
                else { equal("Debug Menu", label.requireText(null), "only recovered inline literal"); literal++; }
            }
            for (OriginalMenu.Icon icon : entry.icons()) {
                icons++;
                equal("internal", icon.source(), "every original icon source");
                String position = icon.position();
                positions.put(position, positions.containsKey(position) ? positions.get(position) + 1 : 1);
            }
            for (OriginalMenu.Link link : entry.links()) {
                links++;
                equal("internal", link.type(), "every original link type");
                equal("", link.declaredTarget(), "empty internal link does not invent target");
                equal(OriginalMenu.LinkResolution.UNRESOLVED_INTERNAL_HOOK, link.resolution(), "unresolved internal hook");
            }
        }
        equal(105, icons, "all original icon states");
        equal(268, links, "all internal hooks");
        equal(368, labels, "all labels including menu titles/help/unavailable");
        equal(366, textIds, "all original text IDs");
        equal(2, literal, "both inline literals");
        equal(2, replacements, "all replacement attributes");
        equal(14, locks, "all lock attributes");
        equal(Integer.valueOf(21), positions.get("unselected"), "unselected icon count");
        equal(Integer.valueOf(21), positions.get("selected"), "selected icon count");
        equal(Integer.valueOf(20), positions.get("shortcut"), "shortcut icon count");
        equal(Integer.valueOf(43), positions.get("left"), "left icon count");
        equal(2, model.elementsById("Settings_Vibrator_Id").size(), "repeated element IDs preserved");
        check(model.elementsById("Hidden_Elements_Id").get(0).menus().get(0).entries().get(0).id().equals("LatestPicture"),
                "hidden-elements container retained without deciding visibility from its name");
        fails(UnsupportedOperationException.class, () -> model.entries().clear(), "immutable entry list");
        fails(UnsupportedOperationException.class, () -> model.root().attributes.clear(), "immutable attributes");
        fails(UnsupportedOperationException.class, () -> model.root().children.clear(), "immutable child list");
    }

    private static void roundTrips(byte[] source, OriginalMenu model) throws Exception {
        check(Arrays.equals(source, model.originalBytes()), "byte exact original");
        ByteArrayOutputStream out = new ByteArrayOutputStream();
        model.writeOriginal(out);
        check(Arrays.equals(source, out.toByteArray()), "byte exact stream export");
        byte[] changed = model.originalBytes();
        changed[0] = 0;
        check(Arrays.equals(source, model.originalBytes()), "defensive source output copy");
        byte[] mutable = source.clone();
        OriginalMenu isolated = OriginalMenu.parse(mutable);
        mutable[0] = 0;
        check(Arrays.equals(source, isolated.originalBytes()), "defensive source input copy");
        compareNodes(reference(source).getDocumentElement(), OriginalMenu.parse(utf8(model.root().xml())).root());
        final boolean[] closed = {false};
        InputStream input = new ByteArrayInputStream(source) {
            @Override public void close() throws IOException { closed[0] = true; super.close(); }
        };
        equal(309, OriginalMenu.parse(input).entries().size(), "InputStream API");
        equal(false, closed[0], "caller owns stream");
        // A legal stream may return zero temporarily; parser must still progress.
        final boolean[] zero = {true};
        InputStream zeroStream = new ByteArrayInputStream(source) {
            @Override public synchronized int read(byte[] b, int off, int len) {
                if (zero[0]) { zero[0] = false; return 0; }
                return super.read(b, off, len);
            }
        };
        equal(309, OriginalMenu.parse(zeroStream).entries().size(), "zero-length stream read handled");
    }

    private static void resources(OriginalMenu model) throws Exception {
        final OriginalMenu.Entry entry = model.uniqueMenu("MainMenu").entries().get(0);
        fails(OriginalMenu.MissingResourceException.class, () -> entry.labels().get(0).requireText(null), "no text provider: no friendly ID fallback");
        fails(OriginalMenu.MissingResourceException.class, () -> entry.icons().get(0).requireResource(null), "no icon provider: no replacement");
        OriginalMenu.OriginalResources missing = new OriginalMenu.OriginalResources() {
            public OriginalMenu.ResourceData findText(String id) { return null; }
            public OriginalMenu.ResourceData findIcon(String source, String id, String position) { return null; }
        };
        fails(OriginalMenu.MissingResourceException.class, () -> entry.labels().get(0).requireText(missing), "missing original text");
        fails(OriginalMenu.MissingResourceException.class, () -> entry.icons().get(0).requireResource(missing), "missing original icon");
        // Clearly synthetic sentinels verify lookup plumbing only, never fidelity.
        OriginalMenu.OriginalResources sentinel = new OriginalMenu.OriginalResources() {
            public OriginalMenu.ResourceData findText(String id) {
                equal("DIL_PRE_PLAY_LINK_TXT", id, "provider receives exact text ID");
                return new OriginalMenu.ResourceData(new byte[] {1}, "TEST-ONLY sentinel; not original asset", "sentinel");
            }
            public OriginalMenu.ResourceData findIcon(String source, String id, String position) {
                equal("internal", source, "provider source");
                equal("PREPLAY_DESKTOP_SELECTED_ICN", id, "provider exact selected state identifier");
                equal("selected", position, "provider original state");
                return new OriginalMenu.ResourceData(new byte[] {2}, "TEST-ONLY sentinel; not original asset", null);
            }
        };
        equal("sentinel", entry.labels().get(0).requireText(sentinel), "actual provider result unmodified");
        OriginalMenu.ResourceData icon = entry.icons().get(1).requireResource(sentinel);
        equal(2, (int) icon.originalBytes()[0], "provider resource bytes");
        byte[] bytes = icon.originalBytes(); bytes[0] = 0;
        equal(2, (int) icon.originalBytes()[0], "resource bytes immutable");
        byte[] input = {4};
        OriginalMenu.ResourceData copied = new OriginalMenu.ResourceData(input, "TEST-ONLY", null);
        input[0] = 0;
        equal(4, (int) copied.originalBytes()[0], "resource input copied");
        fails(IllegalArgumentException.class, () -> new OriginalMenu.ResourceData(new byte[0], "x", null), "empty bytes cannot pretend original resource");
        fails(IllegalArgumentException.class, () -> new OriginalMenu.ResourceData(new byte[] {1}, "", null), "provenance required");
    }

    private static void unknownXml() throws Exception {
        String fixture = "<?xml version='1.0'?><?future before?><mml ver='1.0' vendor='x' xmlns:z='urn:unknown'>"
                + "<!--retain me--><menu id='repeat' layout='FutureLayout' custom='&#9;&#10;&#13;&quot;&amp;'>"
                + "<element id='A' replace='' lock='unknown' predicate='future'><label type='name'><text>Å &amp; 字</text></label>"
                + "<icon pos='new-state' source='new-format'>id&amp;x</icon><link type='future' target='opaque'>keep</link>"
                + "<future a='1'><![CDATA[a<b]]><?new inside?><z:item b='2'/></future>"
                + "<menu xmlns='urn:unknown' id='not-original'/></element></menu><menu id='repeat'/></mml><!--after-->";
        OriginalMenu model = OriginalMenu.parse(utf8(fixture));
        compareDocument(utf8(fixture), model);
        equal(2, model.menus().size(), "foreign namespaced menu is retained but not an original menu");
        OriginalMenu.Entry entry = model.entries().get(0);
        equal("", entry.replacement(), "empty vs absent attribute");
        equal("future", entry.xml.attribute("predicate"), "unknown attribute retained");
        equal("Å & 字", entry.labels().get(0).requireText(null), "original inline text without invented label");
        equal("new-state", entry.icons().get(0).position(), "unknown icon state retained");
        equal("new-format", entry.icons().get(0).source(), "unknown icon source retained");
        equal("id&x", entry.icons().get(0).identifier(), "decoded XML text retained");
        equal(OriginalMenu.LinkResolution.UNRESOLVED_OTHER_LINK, entry.links().get(0).resolution(), "unknown link unresolved");
        equal("opaque", entry.links().get(0).xml.attribute("target"), "unknown link attribute");
        equal("keep", entry.links().get(0).declaredTarget(), "link body retained exactly");
        equal("a<b", entry.xml.children("future").get(0).text(), "unknown child CDATA retained");
        compareNodes(reference(utf8(fixture)).getDocumentElement(), OriginalMenu.parse(utf8(model.root().xml())).root());
        check(Arrays.equals(utf8(fixture), model.originalBytes()), "unknown document byte roundtrip");
        String[] unknownLabels = {
                "<label type='name' textid='X'><text>literal</text></label>",
                "<label type='name'><future/></label>",
                "<label type='name'>prefix<text>literal</text></label>",
                "<label type='name'><text><future/></text></label>",
                "<label type='name' textid='X'><future/></label>"
        };
        for (String label : unknownLabels) {
            OriginalMenu.Entry mixed = OriginalMenu.parse(utf8("<mml><menu><element>" + label + "</element></menu></mml>")).entries().get(0);
            fails(OriginalMenu.MissingResourceException.class, () -> mixed.labels().get(0).requireText(null), "unknown/mixed label cannot silently resolve");
        }
        OriginalMenu bom = OriginalMenu.parse(utf8("\ufeff<mml/>"));
        equal("mml", bom.root().name, "UTF-8 BOM accepted");
        equal((byte) 0xef, bom.originalBytes()[0], "BOM original bytes retained");
    }

    private static void malformedAndSecurity() throws Exception {
        String[] rejected = {
                "", "<mml>", "<other/>", "<mml/><mml/>", "<mml x='1' x='2'/>",
                "<mml xmlns='urn:foreign'/>", "<mml>&unknown;</mml>",
                "<!DOCTYPE mml><mml/>",
                "<!DOCTYPE mml SYSTEM 'http://127.0.0.1:9/MUST-NOT-CONNECT'><mml/>",
                "<!DOCTYPE mml SYSTEM 'file:///MUST-NOT-READ'><mml/>",
                "<!DOCTYPE mml [<!ENTITY x SYSTEM 'file:///MUST-NOT-READ'>]><mml>&x;</mml>",
                "<!DOCTYPE mml [<!ENTITY % p SYSTEM 'http://127.0.0.1:9/MUST-NOT-CONNECT'>%p;]><mml/>",
                "<!DOCTYPE mml [<!ENTITY a 'ha'><!ENTITY b '&a;&a;&a;'>]><mml>&b;</mml>",
                "<mml><!--<!DOCTYPE inert>--></mml>", "<mml><![CDATA[<!ENTITY inert>]]></mml>",
                "<mml>\u0000</mml>"
        };
        for (String xml : rejected)
            fails(OriginalMenu.ParseException.class, () -> OriginalMenu.parse(utf8(xml)), "malformed/DTD rejected: " + xml);
        String[] declarations = {
                "<!DOCTYPE mml SYSTEM 'http://127.0.0.1:9/MUST-NOT-CONNECT'><mml/>",
                "\ufeff<?xml version='1.0' encoding='UTF-16'?><!DOCTYPE mml SYSTEM 'file:///MUST-NOT-READ'><mml/>",
                "<!DOCTYPE mml [<!ENTITY x SYSTEM 'file:///MUST-NOT-READ'>]><mml>&x;</mml>"
        };
        for (String declaration : declarations) {
            try {
                OriginalMenu.parse(utf8(declaration));
                throw new AssertionError("DTD reached parser");
            } catch (OriginalMenu.ParseException ex) {
                equal("NUL, DTD and entity declarations are forbidden", ex.getMessage(), "DTD rejected before factory/parser/resolver");
                equal(null, ex.getCause(), "rejection is pre-parse; no network/file resolution attempted");
            }
        }
        fails(OriginalMenu.ParseException.class, () -> OriginalMenu.parse(new byte[] {(byte) 0xc3, (byte) 0x28}), "invalid UTF-8 rejected");
        fails(OriginalMenu.ParseException.class, () -> OriginalMenu.parse("<mml/>".getBytes(StandardCharsets.UTF_16LE)), "UTF-16 cannot bypass token guard");
        // XInclude is retained as opaque XML and must not fetch the href.
        OriginalMenu include = OriginalMenu.parse(utf8("<mml xmlns:xi='http://www.w3.org/2001/XInclude'>"
                + "<xi:include href='file:///MUST-NOT-READ' parse='text'/></mml>"));
        equal("xi:include", include.root().children.get(0).name, "XInclude never expanded");
        // schemaLocation and stylesheet PI must not cause network/file access.
        OriginalMenu schema = OriginalMenu.parse(utf8("<?xml-stylesheet href='file:///MUST-NOT-READ'?>"
                + "<mml xmlns:xsi='http://www.w3.org/2001/XMLSchema-instance' xsi:noNamespaceSchemaLocation='http://127.0.0.1:9/MUST-NOT-CONNECT'/>"));
        equal(2, schema.documentNodes().size(), "schema and stylesheet remain inert");
    }

    private static void limits() throws Exception {
        byte[] huge = new byte[OriginalMenu.MAX_SOURCE_BYTES + 1];
        fails(OriginalMenu.ParseException.class, () -> OriginalMenu.parse(huge), "byte array cap");
        fails(OriginalMenu.ParseException.class, () -> OriginalMenu.parse(new ByteArrayInputStream(huge)), "stream cap");
        StringBuilder deep = new StringBuilder("<mml>");
        for (int i = 0; i <= OriginalMenu.MAX_DEPTH; i++) deep.append("<unknown>");
        for (int i = 0; i <= OriginalMenu.MAX_DEPTH; i++) deep.append("</unknown>");
        deep.append("</mml>");
        fails(OriginalMenu.ParseException.class, () -> OriginalMenu.parse(utf8(deep.toString())), "depth cap");
        StringBuilder nodes = new StringBuilder("<mml>");
        for (int i = 0; i < OriginalMenu.MAX_NODES; i++) nodes.append("<u/>");
        nodes.append("</mml>");
        fails(OriginalMenu.ParseException.class, () -> OriginalMenu.parse(utf8(nodes.toString())), "node cap");
    }

    /** Independent DOM oracle: exact node names/kinds, attributes, text, nesting and child order. */
    private static void compareDocument(byte[] source, OriginalMenu model) throws Exception {
        Document document = reference(source);
        List<Node> nodes = childNodes(document);
        equal(nodes.size(), model.documentNodes().size(), "document node count");
        for (int i = 0; i < nodes.size(); i++) compareNodes(nodes.get(i), model.documentNodes().get(i));
    }

    private static void compareNodes(Node expected, OriginalMenu.XmlNode actual) {
        equal(expected.getNodeName(), actual.name, "node name " + actual.path);
        equal(expected.getNamespaceURI(), actual.namespaceUri, "namespace " + actual.path);
        equal(expected.getNodeValue(), actual.value, "node value " + actual.path);
        Map<String, String> attributes = new LinkedHashMap<String, String>();
        NamedNodeMap sourceAttributes = expected.getAttributes();
        if (sourceAttributes != null) for (int i = 0; i < sourceAttributes.getLength(); i++)
            attributes.put(sourceAttributes.item(i).getNodeName(), sourceAttributes.item(i).getNodeValue());
        equal(attributes, actual.attributes, "every original/unknown attribute " + actual.path);
        OriginalMenu.Kind kind;
        switch (expected.getNodeType()) {
            case Node.ELEMENT_NODE: kind = OriginalMenu.Kind.ELEMENT; break;
            case Node.TEXT_NODE: kind = OriginalMenu.Kind.TEXT; break;
            case Node.COMMENT_NODE: kind = OriginalMenu.Kind.COMMENT; break;
            case Node.CDATA_SECTION_NODE: kind = OriginalMenu.Kind.CDATA; break;
            case Node.PROCESSING_INSTRUCTION_NODE: kind = OriginalMenu.Kind.PROCESSING_INSTRUCTION; break;
            default: throw new AssertionError("Unexpected oracle node " + expected.getNodeType());
        }
        equal(kind, actual.kind, "node kind " + actual.path);
        List<Node> children = childNodes(expected);
        equal(children.size(), actual.children.size(), "ordered child count " + actual.path);
        for (int i = 0; i < children.size(); i++) compareNodes(children.get(i), actual.children.get(i));
    }

    private static Document reference(byte[] source) throws Exception {
        // Only called on pinned source or locally generated non-DTD fixtures.
        DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
        factory.setNamespaceAware(true);
        factory.setFeature("http://apache.org/xml/features/disallow-doctype-decl", true);
        return factory.newDocumentBuilder().parse(new ByteArrayInputStream(source));
    }

    private static List<Node> childNodes(Node parent) {
        List<Node> result = new ArrayList<Node>();
        for (Node node = parent.getFirstChild(); node != null; node = node.getNextSibling()) result.add(node);
        return result;
    }

    private static byte[] utf8(String text) { return text.getBytes(StandardCharsets.UTF_8); }
    private static String hash(byte[] bytes) throws Exception {
        StringBuilder result = new StringBuilder();
        for (byte b : MessageDigest.getInstance("SHA-256").digest(bytes)) result.append(String.format("%02x", b & 255));
        return result.toString();
    }

    private interface Checked { void run() throws Exception; }
    private static void fails(Class<? extends Throwable> type, Checked work, String context) throws Exception {
        try { work.run(); } catch (Throwable ex) {
            if (type.isInstance(ex)) { assertions++; return; }
            throw new AssertionError(context + ": expected " + type.getName() + ", got " + ex, ex);
        }
        throw new AssertionError(context + ": expected " + type.getName());
    }
    private static void check(boolean test, String context) {
        assertions++;
        if (!test) throw new AssertionError(context);
    }
    private static void equal(Object expected, Object actual, String context) {
        assertions++;
        if (!(expected == null ? actual == null : expected.equals(actual)))
            throw new AssertionError(context + ": expected " + expected + ", got " + actual);
    }
}
