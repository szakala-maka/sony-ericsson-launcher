package dev.k770.nativeui;

import java.io.ByteArrayInputStream;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.security.MessageDigest;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;

/** Host-only test harness; trusted originals are hash-checked before oracle parsing. */
public final class OriginalLayoutTest {
    private static int checks;
    private static int objects;
    private static int settings;
    private static int attributeGroups;
    private static int setts;
    private static int attrs;
    private static DocumentBuilderFactory ordinaryFactory;

    public static void main(String[] args) throws Exception {
        Path directory = Paths.get(args[0]);
        source(directory, "layout.xml", "30615b737368b0d606e793f1f2148c017601ef77555a5734c1616d9a5fb6f9fc");
        source(directory, "CallInput.xml", "64f29b5cd99b875cd1ee584fa85c20ae063ab2e7adbf2f2161d7f90bf467b8eb");
        source(directory, "CallStatusInfo.xml", "c665465e4b872f3eff4e63465e43a609c77514e9042894b79ae5cb2992d8d600");
        source(directory, "cale_ui_layout.xml", "0e173e0b0fcf464a4aae32b0e436afb9b13dfd30dc0ae4e559723877c42f3d65");
        eq(objects, 49); eq(settings, 62); eq(attributeGroups, 43); eq(setts, 315); eq(attrs, 631);
        recoveredExpectations(directory);
        declarations();
        overlays();
        hostileAndBounds();
        unsupportedFactory();
        System.out.println("PASS " + checks + " checks; exact-source 4 files, 49 objects, 62 settings groups,"
                + " 43 attribute groups, 315 sett and 631 attr entries. Host Java only; no Android runtime/raster proof.");
    }

    private static void source(Path directory, String file, String hash) throws Exception {
        byte[] source = Files.readAllBytes(directory.resolve(file));
        StringBuilder actualHash = new StringBuilder();
        for (byte value : MessageDigest.getInstance("SHA-256").digest(source))
            actualHash.append(String.format("%02x", value & 255));
        eq(actualHash.toString(), hash);
        OriginalLayout model = OriginalLayout.parse(source);
        check(Arrays.equals(source, model.originalBytes()));
        DocumentBuilderFactory oracle = DocumentBuilderFactory.newInstance();
        oracle.setNamespaceAware(true);
        compareTree(oracle.newDocumentBuilder().parse(new ByteArrayInputStream(source)), model.document);
        Node original = oracle.newDocumentBuilder().parse(new ByteArrayInputStream(source)).getDocumentElement();
        List<Node> originalObjects = elements(original, "object");
        eq(model.objects.size(), originalObjects.size());
        for (int i = 0; i < originalObjects.size(); i++) {
            OriginalLayout.LayoutObject object = model.objects.get(i);
            Node originalObject = originalObjects.get(i);
            eq(object.position, i);
            eq(object.name, attribute(originalObject, "name"));
            objects++;
            int groupPosition = 0;
            int childPosition = 0;
            for (Node originalGroup = originalObject.getFirstChild(); originalGroup != null;
                    originalGroup = originalGroup.getNextSibling()) {
                if (originalGroup.getNodeType() != Node.ELEMENT_NODE) continue;
                OriginalLayout.Group group = object.groups.get(groupPosition++);
                eq(group.kind, originalGroup.getNodeName());
                eq(group.position, childPosition++);
                Map<String, String> selectors = attributes(originalGroup);
                if (group.kind.equals("attributes")) {
                    attributeGroups++;
                    eq(group.declaredCount, selectors.remove("count"));
                } else { settings++; eq(group.declaredCount, null); }
                eq(group.selectors, selectors);
                List<Node> entries = elements(originalGroup, group.kind.equals("settings") ? "sett" : "attr");
                eq(group.entries.size(), entries.size());
                for (int j = 0; j < entries.size(); j++) {
                    OriginalLayout.Entry entry = group.entries.get(j);
                    eq(entry.position, j);
                    eq(entry.name, attribute(entries.get(j), "name"));
                    eq(entry.index, attribute(entries.get(j), "index"));
                    eq(entry.value, attribute(entries.get(j), "value"));
                    eq(entry.xml.attributes, attributes(entries.get(j)));
                    if (group.kind.equals("settings")) setts++; else attrs++;
                }
            }
            eq(groupPosition, object.groups.size());
        }
        TrackingStream stream = new TrackingStream(source, true);
        check(Arrays.equals(OriginalLayout.parse(stream).originalBytes(), source));
        check(!stream.closed);
    }

    private static void recoveredExpectations(Path directory) throws Exception {
        OriginalLayout layout = OriginalLayout.parse(Files.readAllBytes(directory.resolve("layout.xml")));
        OriginalLayout.SettingsResolution soft = layout.resolveSettings(layout.requireObject("SoftKeys"),
                context("layout", "0", "orientation", "0"));
        check(soft.isResolved()); eq(soft.values.get("YPos"), "290"); eq(soft.values.get("Height"), "30");
        eq(soft.values.get("FontType"), "FontE_25R"); check(!soft.values.containsKey("Width"));
        eq(layout.requireObject("SoftKeys").groups.get(0).entries.get(0).fontDescriptor().declaredNumber, 25);
        OriginalLayout.SettingsResolution landscape = layout.resolveSettings(layout.requireObject("SoftKeys"),
                context("layout", "1", "orientation", "1"));
        check(landscape.isResolved()); eq(landscape.values.get("FontType"), "FontE_24R");
        eq(landscape.values.get("XPos"), "203"); eq(landscape.values.get("YPos"), "0");
        eq(landscape.values.get("Width"), "117"); eq(landscape.values.get("Height"), "240");
        check(!layout.resolveSettings(layout.requireObject("SoftKeys"), context()).isResolved());
        eq(layout.resolveSettings(layout.requireObject("StatusRow"), context("orientation", "0"))
                .values.get("Height"), "28");
        eq(layout.resolveSettings(layout.requireObject("StatusRow"), context("orientation", "1"))
                .values.get("Height"), "0");
        eq(layout.defaults().size(), 1);
        OriginalLayout.SettingsResolution defaults = layout.resolveSettings(layout.defaults().get(0), context());
        check(defaults.isResolved()); eq(defaults.values.get("Width"), "240");
        eq(defaults.values.get("Height"), "262"); eq(defaults.values.get("YPos"), "28");
        eq(defaults.values.get("FontType"), "32767");
        eq(layout.resolveSettings(layout.requireObject("ListObject"), context("layout", "0"))
                .values.get("YPos"), "32766");
        eq(layout.requireObject("ListObject").declaredGroups("settings", context("layout", "1")).size(), 1);
        eq(layout.requireObject("Feedback").groups("attributes").get(0).entries.get(0).index, null);
        OriginalLayout calls = OriginalLayout.parse(Files.readAllBytes(directory.resolve("CallStatusInfo.xml")));
        check(!calls.resolveSettings(calls.requireObject("CallStatusInfo"), context()).isResolved());
        check(calls.resolveSettings(calls.requireObject("CallStatusInfo"), context("display", "0")).isResolved());
        check(!calls.resolveSettings(calls.requireObject("CallStatusInfo"), context("display", "1")).isResolved());
        eq(calls.defaults().size(), 0);
        OriginalLayout.FontDescriptor font = OriginalLayout.FontDescriptor.parse("FontE_25R");
        eq(font.family, "FontE"); eq(font.style, "R"); eq(font.declaredNumber, 25);
        check(!font.rasterMetricsVerified);
        font = OriginalLayout.FontDescriptor.parse("FontA_22B");
        eq(font.family, "FontA"); eq(font.style, "B"); eq(font.declaredNumber, 22);
        check(!font.rasterMetricsVerified);
        eq(OriginalLayout.FontDescriptor.parse("32767"), null);
        eq(OriginalLayout.FontDescriptor.parse("FontX_22B"), null);
        eq(OriginalLayout.FontDescriptor.parse("FontE_999999999999R"), null);
        eq(OriginalLayout.FontDescriptor.parse(" FontE_22R"), null);
    }

    private static void declarations() throws Exception {
        OriginalLayout model = xml("<object name='x'><attributes count='99' orientation='1'>"
                + "<attr index='0' value='32767'/><attr index='0' value='32766'/><attr value='raw'/></attributes>"
                + "<settings><sett name='A' value='1'/></settings></object><object name='x'/>");
        eq(model.objects("x").size(), 2);
        try { model.requireObject("x"); fail(); } catch (IllegalArgumentException expected) { checks++; }
        try { model.requireObject("missing"); fail(); } catch (IllegalArgumentException expected) { checks++; }
        OriginalLayout.Group group = model.objects.get(0).groups.get(0);
        eq(group.declaredCount, "99"); eq(group.entries.size(), 3); eq(group.entries.get(1).index, "0");
        eq(group.entries.get(2).index, null); eq(group.position, 0);
        eq(group.match(context()), OriginalLayout.Match.UNRESOLVED);
        eq(group.match(context("orientation", "0")), OriginalLayout.Match.NO_MATCH);
        eq(group.match(context("orientation", "1")), OriginalLayout.Match.MATCH);
        OriginalLayout unknown = xml("<object name='x' future='yes'><future><payload key='a'>text</payload></future>"
                + "<settings><sett name='A' value='1' future='2'/><extension/></settings></object>");
        eq(unknown.requireObject("x").xml.attribute("future"), "yes");
        eq(unknown.requireObject("x").xml.elements("future").get(0).elements("payload").get(0)
                .children.get(0).value, "text");
        check(!unknown.resolveSettings(unknown.requireObject("x"), context()).isResolved());
        OriginalLayout escaped = xml("<!--comment--><?test yes?><object name='x'><settings>"
                + "<sett name='A' value='&amp;&lt;&#10;'/></settings></object>");
        eq(escaped.requireObject("x").groups.get(0).entries.get(0).value, "&<\n");
        byte[] bytes = escaped.originalBytes(); bytes[0] = 0;
        check(escaped.originalBytes()[0] != 0);
        try { model.objects.clear(); fail(); } catch (UnsupportedOperationException expected) { checks++; }
        try { group.selectors.clear(); fail(); } catch (UnsupportedOperationException expected) { checks++; }
        try { group.entries.clear(); fail(); } catch (UnsupportedOperationException expected) { checks++; }
        try { unknown.root.attributes.clear(); fail(); } catch (UnsupportedOperationException expected) { checks++; }
    }

    private static void overlays() throws Exception {
        String base = "<object name='x'><settings><sett name='A' value='base'/><sett name='S' value='32767'/></settings>";
        OriginalLayout layout = xml(base + "<settings layout='1'><sett name='A' value='layout'/></settings>"
                + "<settings orientation='1'><sett name='A' value='orientation'/></settings></object>");
        OriginalLayout.SettingsResolution result = layout.resolveSettings(layout.requireObject("x"),
                context("layout", "1", "orientation", "1"));
        check(!result.isResolved()); check(result.values.isEmpty()); check(!result.unresolvedReasons.isEmpty());
        result = layout.resolveSettings(layout.requireObject("x"), context("layout", "1", "orientation", "0"));
        check(result.isResolved()); eq(result.values.get("A"), "layout"); eq(result.values.get("S"), "32767");
        // A definite mismatch makes another missing dimension irrelevant.
        OriginalLayout mismatch = xml(base + "<settings layout='1' orientation='1'>"
                + "<sett name='A' value='other'/></settings></object>");
        check(mismatch.resolveSettings(mismatch.requireObject("x"), context("layout", "0")).isResolved());
        OriginalLayout duplicate = xml(base + "<settings><sett name='A' value='base'/></settings></object>");
        check(!duplicate.resolveSettings(duplicate.requireObject("x"), context()).isResolved());
        duplicate = xml(base + "<settings><sett name='A' value='base'/></settings>"
                + "<settings layout='1'><sett name='A' value='override'/></settings></object>");
        check(!duplicate.resolveSettings(duplicate.requireObject("x"), context("layout", "1")).isResolved());
        duplicate = xml("<object name='x'><settings><sett name='A' value='1'/><sett name='A' value='1'/>"
                + "</settings></object>");
        check(!duplicate.resolveSettings(duplicate.requireObject("x"), context()).isResolved());
        OriginalLayout malformed = xml("<object name='x'><settings><sett name='A'/></settings></object>");
        check(!malformed.resolveSettings(malformed.requireObject("x"), context()).isResolved());
        OriginalLayout missing = xml("<object name='x'><settings><sett value='1'/></settings></object>");
        check(!missing.resolveSettings(missing.requireObject("x"), context()).isResolved());
        OriginalLayout version = OriginalLayout.parse("<layout future='yes'><object name='x'><settings>"
                .concat("<sett name='A' value='1'/></settings></object></layout>").getBytes(StandardCharsets.UTF_8));
        check(!version.resolveSettings(version.requireObject("x"), context()).isResolved());
        OriginalLayout newer = OriginalLayout.parse(("<layout version='2.0'><object name='x'><settings>"
                + "<sett name='A' value='1'/></settings></object></layout>").getBytes(StandardCharsets.UTF_8));
        check(!newer.resolveSettings(newer.requireObject("x"), context()).isResolved());
        try { layout.resolveSettings(missing.requireObject("x"), context()); fail(); }
        catch (IllegalArgumentException expected) { checks++; }
    }

    private static void hostileAndBounds() throws Exception {
        refused("<layout><object></layout>"); refused("<other/>"); refused("<layout xmlns='urn:unknown'/>");
        refused("<!DOCTYPE layout SYSTEM 'https://127.0.0.1:9/no'><layout/>");
        refused("<!DOCTYPE layout [<!ENTITY x SYSTEM 'file:///C:/Windows/win.ini'>]><layout>&x;</layout>");
        refused("<!DOCTYPE layout [<!ENTITY % x SYSTEM 'http://127.0.0.1:9/no'>%x;]><layout/>");
        refused("<!DOCTYPE layout [<!ENTITY a 'repeat'><!ENTITY b '&a;&a;&a;'>]><layout>&b;</layout>");
        refused("<layout>&undeclared;</layout>"); refused("<layout a='1' a='2'/>");
        refused("<layout><!-- <!DOCTYPE fake> --></layout>");
        refusedBytes("<!DOCTYPE layout SYSTEM 'http://127.0.0.1:9/no'><layout/>".getBytes(StandardCharsets.UTF_16));
        refusedBytes(new byte[] {(byte) 0xc3, (byte) 0x28});
        refusedBytes(new byte[OriginalLayout.MAX_SOURCE_BYTES + 1]);
        TrackingStream huge = new TrackingStream(new byte[OriginalLayout.MAX_SOURCE_BYTES + 1], false);
        try { OriginalLayout.parse(huge); fail(); } catch (OriginalLayout.ParseException expected) { checks++; }
        check(!huge.closed);
        StringBuilder deep = new StringBuilder("<layout>");
        for (int i = 0; i < OriginalLayout.MAX_DEPTH; i++) deep.append("<n>");
        for (int i = 0; i < OriginalLayout.MAX_DEPTH; i++) deep.append("</n>");
        refused(deep.append("</layout>").toString());
        StringBuilder many = new StringBuilder("<layout>");
        for (int i = 0; i < OriginalLayout.MAX_NODES; i++) many.append("<n/>");
        refused(many.append("</layout>").toString());
        StringBuilder manyAttrs = new StringBuilder("<layout");
        for (int i = 0; i <= OriginalLayout.MAX_ATTRIBUTES; i++) manyAttrs.append(" a").append(i).append("='x'");
        refused(manyAttrs.append("/>").toString());
        // Namespace and XInclude nodes survive but never trigger fetches or settings resolution.
        OriginalLayout include = xml("<xi:include xmlns:xi='http://www.w3.org/2001/XInclude'"
                + " href='http://127.0.0.1:9/no'/><object name='x'><settings><sett name='A' value='1'/></settings></object>");
        check(!include.resolveSettings(include.requireObject("x"), context()).isResolved());
        OriginalLayout bom = OriginalLayout.parse("\ufeff<layout/>".getBytes(StandardCharsets.UTF_8));
        eq(bom.objects.size(), 0); eq(bom.originalBytes()[0], (byte) 0xef);
    }

    private static void unsupportedFactory() throws Exception {
        String property = "javax.xml.parsers.DocumentBuilderFactory";
        String previous = System.getProperty(property);
        ordinaryFactory = DocumentBuilderFactory.newInstance();
        try {
            System.setProperty(property, UnsupportedFeaturesFactory.class.getName());
            OriginalLayout model = xml("<object name='x'><settings><sett name='A' value='1'/></settings></object>");
            check(model.resolveSettings(model.requireObject("x"), context()).isResolved());
            refused("<!DOCTYPE layout SYSTEM 'http://127.0.0.1:9/no'><layout/>");
        } finally {
            if (previous == null) System.clearProperty(property); else System.setProperty(property, previous);
        }
    }

    /** Simulates Android factories rejecting desktop-only JAXP/Xerces settings. */
    public static final class UnsupportedFeaturesFactory extends DocumentBuilderFactory {
        @Override public DocumentBuilder newDocumentBuilder() throws ParserConfigurationException {
            ordinaryFactory.setNamespaceAware(isNamespaceAware());
            ordinaryFactory.setValidating(isValidating());
            ordinaryFactory.setExpandEntityReferences(isExpandEntityReferences());
            return ordinaryFactory.newDocumentBuilder();
        }
        @Override public void setFeature(String name, boolean value) throws ParserConfigurationException {
            throw new ParserConfigurationException("Unsupported test feature");
        }
        @Override public boolean getFeature(String name) throws ParserConfigurationException {
            throw new ParserConfigurationException("Unsupported test feature");
        }
        @Override public void setAttribute(String name, Object value) { throw new IllegalArgumentException("Unsupported"); }
        @Override public Object getAttribute(String name) { throw new IllegalArgumentException("Unsupported"); }
        @Override public void setXIncludeAware(boolean value) { throw new UnsupportedOperationException("Unsupported"); }
    }

    private static final class TrackingStream extends ByteArrayInputStream {
        private boolean zero;
        private boolean closed;
        TrackingStream(byte[] source, boolean zero) { super(source); this.zero = zero; }
        @Override public synchronized int read(byte[] b, int off, int len) {
            if (zero) { zero = false; return 0; }
            return super.read(b, off, len);
        }
        @Override public void close() throws IOException { closed = true; super.close(); }
    }
    private static OriginalLayout xml(String objects) throws IOException {
        return OriginalLayout.parse(("<layout version='1.0'>" + objects + "</layout>").getBytes(StandardCharsets.UTF_8));
    }
    private static void refused(String xml) throws IOException { refusedBytes(xml.getBytes(StandardCharsets.UTF_8)); }
    private static void refusedBytes(byte[] source) throws IOException {
        try { OriginalLayout.parse(source); fail(); } catch (OriginalLayout.ParseException expected) { checks++; }
    }
    private static void compareTree(Node expected, OriginalLayout.XmlNode actual) {
        eq(actual.nodeType, expected.getNodeType()); eq(actual.name, expected.getNodeName());
        eq(actual.namespaceUri, expected.getNamespaceURI()); eq(actual.value, expected.getNodeValue());
        eq(actual.attributes, attributes(expected));
        int i = 0;
        for (Node child = expected.getFirstChild(); child != null; child = child.getNextSibling())
            compareTree(child, actual.children.get(i++));
        eq(actual.children.size(), i);
    }
    private static List<Node> elements(Node parent, String tag) {
        List<Node> result = new ArrayList<Node>();
        for (Node n = parent.getFirstChild(); n != null; n = n.getNextSibling())
            if (n.getNodeType() == Node.ELEMENT_NODE && n.getNodeName().equals(tag)) result.add(n);
        return result;
    }
    private static String attribute(Node node, String name) { return attributes(node).get(name); }
    private static Map<String, String> attributes(Node node) {
        Map<String, String> result = new LinkedHashMap<String, String>();
        NamedNodeMap attrs = node.getAttributes();
        if (attrs != null) for (int i = 0; i < attrs.getLength(); i++)
            result.put(attrs.item(i).getNodeName(), attrs.item(i).getNodeValue());
        return result;
    }
    private static Map<String, String> context(String... pairs) {
        Map<String, String> result = new LinkedHashMap<String, String>();
        for (int i = 0; i < pairs.length; i += 2) result.put(pairs[i], pairs[i + 1]);
        return result;
    }
    private static void eq(Object actual, Object expected) {
        checks++;
        if (actual == null ? expected != null : !actual.equals(expected))
            throw new AssertionError("Expected " + expected + ", got " + actual);
    }
    private static void check(boolean value) { checks++; if (!value) throw new AssertionError("Check failed"); }
    private static void fail() { throw new AssertionError("Expected rejection"); }
}
