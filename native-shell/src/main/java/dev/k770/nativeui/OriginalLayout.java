package dev.k770.nativeui;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.StringReader;
import java.nio.ByteBuffer;
import java.nio.charset.CharacterCodingException;
import java.nio.charset.CodingErrorAction;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import javax.xml.parsers.SAXParserFactory;
import org.w3c.dom.Document;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.xml.sax.Attributes;
import org.xml.sax.EntityResolver;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.SAXParseException;
import org.xml.sax.XMLReader;
import org.xml.sax.helpers.DefaultHandler;

/**
 * Immutable declaration reader for the recovered Sony layout XML. This is not
 * the firmware layout engine: no sentinel, coordinate, attribute-table index,
 * font metric, inheritance, or selector value acquires an invented meaning.
 * Java 8 / Android; no Android imports or external dependencies. Streams remain
 * caller-owned. UTF-8 only; original bytes retain lexical spelling/order.
 */
public final class OriginalLayout {
    public static final int MAX_SOURCE_BYTES = 2 * 1024 * 1024;
    public static final int MAX_DEPTH = 64;
    public static final int MAX_NODES = 30000;
    public static final int MAX_ATTRIBUTES = 128;

    public static final class ParseException extends IOException {
        private static final long serialVersionUID = 1L;
        public ParseException(String message) { super(message); }
        public ParseException(String message, Throwable cause) { super(message, cause); }
    }

    /** Complete DOM infoset, including unknown elements/attributes and comments.
     * XML normalizes attribute whitespace/entities; originalBytes() is lexical.
     * Attribute iteration order is DOM order, not a promised XML source order. */
    public static final class XmlNode {
        public final short nodeType;
        public final String name;
        public final String namespaceUri;
        public final String value;
        public final Map<String, String> attributes;
        public final List<XmlNode> children;

        private XmlNode(Node node, int depth, int[] count) throws ParseException {
            if (depth > MAX_DEPTH || ++count[0] > MAX_NODES)
                throw new ParseException("XML tree limit exceeded");
            nodeType = node.getNodeType();
            name = node.getNodeName();
            namespaceUri = node.getNamespaceURI();
            value = node.getNodeValue();
            Map<String, String> attrs = new LinkedHashMap<String, String>();
            NamedNodeMap sourceAttrs = node.getAttributes();
            if (sourceAttrs != null) {
                if (sourceAttrs.getLength() > MAX_ATTRIBUTES)
                    throw new ParseException("XML attribute limit exceeded");
                for (int i = 0; i < sourceAttrs.getLength(); i++) {
                    Node attr = sourceAttrs.item(i);
                    attrs.put(attr.getNodeName(), attr.getNodeValue());
                }
            }
            attributes = frozenMap(attrs);
            List<XmlNode> nodes = new ArrayList<XmlNode>();
            for (Node child = node.getFirstChild(); child != null; child = child.getNextSibling())
                nodes.add(new XmlNode(child, depth + 1, count));
            children = frozen(nodes);
        }

        public String attribute(String key) { return attributes.get(key); }
        public boolean isElement(String tag) {
            return nodeType == Node.ELEMENT_NODE && namespaceUri == null && tag.equals(name);
        }
        public List<XmlNode> elements(String tag) {
            List<XmlNode> result = new ArrayList<XmlNode>();
            for (XmlNode child : children) if (child.isElement(tag)) result.add(child);
            return frozen(result);
        }
    }

    /** Entries are never collapsed into a map: duplicate keys/indices survive.
     * A missing index remains null; position is the declaration order only. */
    public static final class Entry {
        public final XmlNode xml;
        public final int position;
        public final String name;
        public final String index;
        public final String value;
        private Entry(XmlNode xml, int position) {
            this.xml = xml;
            this.position = position;
            name = xml.attribute("name");
            index = xml.attribute("index");
            value = xml.attribute("value");
        }
        public FontDescriptor fontDescriptor() { return FontDescriptor.parse(value); }
    }

    public enum Match { MATCH, NO_MATCH, UNRESOLVED }

    public static final class Group {
        public final XmlNode xml;
        /** Object-child position, retaining settings/attributes interleaving. */
        public final int position;
        public final String kind;
        /** All group attributes except attributes.count are selector dimensions.
         * Their values have no inferred language, orientation, or display meaning. */
        public final Map<String, String> selectors;
        public final String declaredCount;
        public final List<Entry> entries;

        private Group(XmlNode xml, int position) {
            this.xml = xml;
            this.position = position;
            kind = xml.name;
            Map<String, String> dimensions = new LinkedHashMap<String, String>(xml.attributes);
            declaredCount = "attributes".equals(kind) ? dimensions.remove("count") : null;
            selectors = frozenMap(dimensions);
            List<Entry> values = new ArrayList<Entry>();
            String tag = "settings".equals(kind) ? "sett" : "attr";
            for (XmlNode child : xml.children)
                if (child.isElement(tag)) values.add(new Entry(child, values.size()));
            entries = frozen(values);
        }

        public Match match(Map<String, String> context) {
            checkContext(context);
            boolean missing = false;
            for (Map.Entry<String, String> selector : selectors.entrySet()) {
                if (!context.containsKey(selector.getKey())) missing = true;
                else if (!selector.getValue().equals(context.get(selector.getKey()))) return Match.NO_MATCH;
            }
            return missing ? Match.UNRESOLVED : Match.MATCH;
        }
    }

    public static final class LayoutObject {
        public final XmlNode xml;
        public final int position;
        public final String name;
        public final List<Group> groups;
        private LayoutObject(XmlNode xml, int position) {
            this.xml = xml;
            this.position = position;
            name = xml.attribute("name");
            List<Group> values = new ArrayList<Group>();
            int childPosition = 0;
            for (XmlNode child : xml.children) {
                if (child.nodeType != Node.ELEMENT_NODE) continue;
                if (child.isElement("settings") || child.isElement("attributes"))
                    values.add(new Group(child, childPosition));
                childPosition++;
            }
            groups = frozen(values);
        }
        public List<Group> groups(String kind) {
            List<Group> result = new ArrayList<Group>();
            for (Group group : groups) if (kind.equals(group.kind)) result.add(group);
            return frozen(result);
        }
        /** Exact declared selector set, not a runtime match or an overlay. */
        public List<Group> declaredGroups(String kind, Map<String, String> selectors) {
            checkContext(selectors);
            List<Group> result = new ArrayList<Group>();
            for (Group group : groups)
                if (kind.equals(group.kind) && group.selectors.equals(selectors)) result.add(group);
            return frozen(result);
        }
    }

    /** Structural tokens only. Neither E/A nor the number is a proven mapping
     * to fonts.xml engines, pixels, points, baselines, or rasterized advances. */
    public static final class FontDescriptor {
        private static final Pattern FORM = Pattern.compile("(Font[EA])_([0-9]+)(R|B)");
        public final String raw;
        public final String family;
        public final String style;
        public final int declaredNumber;
        public final boolean rasterMetricsVerified = false;
        private FontDescriptor(String raw, Matcher match, int number) {
            this.raw = raw;
            family = match.group(1);
            style = match.group(3);
            declaredNumber = number;
        }
        /** Null means not a recognized descriptor; the raw entry is preserved. */
        public static FontDescriptor parse(String value) {
            if (value == null) return null;
            Matcher match = FORM.matcher(value);
            if (!match.matches()) return null;
            try { return new FontDescriptor(value, match, Integer.parseInt(match.group(2))); }
            catch (NumberFormatException ex) { return null; }
        }
    }

    public enum ResolutionStatus { RESOLVED_DECLARATION_OVERLAY, UNRESOLVED }

    public static final class SettingsResolution {
        public final ResolutionStatus status;
        /** Empty when unresolved; never a misleading partial effective map. */
        public final Map<String, String> values;
        public final List<Group> matchedGroups;
        public final List<String> unresolvedReasons;
        private SettingsResolution(Map<String, String> values, List<Group> groups, List<String> reasons) {
            status = reasons.isEmpty() ? ResolutionStatus.RESOLVED_DECLARATION_OVERLAY
                    : ResolutionStatus.UNRESOLVED;
            this.values = frozenMap(reasons.isEmpty() ? values : Collections.<String, String>emptyMap());
            matchedGroups = frozen(groups);
            unresolvedReasons = frozen(reasons);
        }
        public boolean isResolved() { return status == ResolutionStatus.RESOLVED_DECLARATION_OVERLAY; }
    }

    private final byte[] source;
    public final XmlNode document;
    public final XmlNode root;
    public final List<LayoutObject> objects;

    private OriginalLayout(byte[] source, XmlNode document, XmlNode root) {
        this.source = source;
        this.document = document;
        this.root = root;
        List<LayoutObject> values = new ArrayList<LayoutObject>();
        for (XmlNode child : root.children)
            if (child.isElement("object")) values.add(new LayoutObject(child, values.size()));
        objects = frozen(values);
    }

    public byte[] originalBytes() { return source.clone(); }
    /** Every occurrence, in source order. No first/last-wins duplicate lookup. */
    public List<LayoutObject> objects(String name) {
        if (name == null) throw new IllegalArgumentException("Object name required");
        List<LayoutObject> result = new ArrayList<LayoutObject>();
        for (LayoutObject object : objects) if (name.equals(object.name)) result.add(object);
        return frozen(result);
    }
    /** Throws for both absent and duplicate declarations. */
    public LayoutObject requireObject(String name) {
        List<LayoutObject> found = objects(name);
        if (found.size() != 1)
            throw new IllegalArgumentException("Expected one object " + name + ", found " + found.size());
        return found.get(0);
    }
    /** Defaults remain separate; no implicit global or cross-file inheritance. */
    public List<LayoutObject> defaults() { return objects("default"); }

    /**
     * Resolve only local, literal declaration overlays. A strictly larger matching
     * selector set may override a subset. Conflicting incomparable selectors,
     * repeated definitions at equal selectors, missing selector dimensions, and
     * unknown settings structures are unresolved. XML order is NOT invented as
     * a priority rule. No attribute table merging or default inheritance occurs.
     * The caller must supply selector values; absent does not mean zero.
     */
    public SettingsResolution resolveSettings(LayoutObject object, Map<String, String> context) {
        if (!objects.contains(object)) throw new IllegalArgumentException("Object belongs to another layout");
        checkContext(context);
        List<String> reasons = new ArrayList<String>();
        List<Group> matched = new ArrayList<Group>();
        if (!onlyAttributes(object.xml, "name") || !plainChildren(object.xml, "settings", "attributes"))
            reasons.add("Unknown object content or attributes");
        if (!onlyAttributes(root, "version") || !plainChildren(root, "object"))
            reasons.add("Unknown layout content or attributes");
        if (!"1.0".equals(root.attribute("version")) || !plainChildren(document, "layout"))
            reasons.add("Unestablished layout version or document-level content");
        for (Group group : object.groups("settings")) {
            Match match = group.match(context);
            if (match == Match.UNRESOLVED) reasons.add("Missing selector dimension: " + group.selectors);
            if (match != Match.MATCH) continue;
            matched.add(group);
            if (!plainChildren(group.xml, "sett")) reasons.add("Unknown settings content");
            Map<String, Boolean> names = new LinkedHashMap<String, Boolean>();
            for (Entry entry : group.entries) {
                if (entry.name == null || entry.value == null || !onlyAttributes(entry.xml, "name", "value")
                        || !plainChildren(entry.xml)) reasons.add("Malformed or unknown sett declaration");
                else if (names.put(entry.name, Boolean.TRUE) != null)
                    reasons.add("Repeated setting within group: " + entry.name);
            }
        }
        if (matched.isEmpty()) reasons.add("No matching settings declarations");
        Map<String, String> effective = new LinkedHashMap<String, String>();
        for (Group group : matched) for (Entry entry : group.entries) {
            if (entry.name == null || entry.value == null) continue;
            for (Group other : matched)
                if (other != group && other.selectors.equals(group.selectors) && hasSetting(other, entry.name))
                    reasons.add("Repeated setting at equal selectors: " + entry.name);
            boolean dominated = false;
            for (Group other : matched)
                if (other.selectors.size() > group.selectors.size()
                        && other.selectors.entrySet().containsAll(group.selectors.entrySet())
                        && hasSetting(other, entry.name)) dominated = true;
            if (dominated) continue;
            if (effective.containsKey(entry.name) && !entry.value.equals(effective.get(entry.name)))
                reasons.add("Conflicting selectors for setting: " + entry.name);
            else effective.put(entry.name, entry.value);
        }
        return new SettingsResolution(effective, matched, reasons);
    }

    public static OriginalLayout parse(InputStream input) throws IOException {
        if (input == null) throw new IllegalArgumentException("Input required");
        ByteArrayOutputStream output = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int length;
        while ((length = input.read(buffer)) != -1) {
            if (length == 0) {
                int single = input.read();
                if (single == -1) break;
                if (output.size() == MAX_SOURCE_BYTES) throw new ParseException("Source byte limit exceeded");
                output.write(single);
            } else {
                if (output.size() > MAX_SOURCE_BYTES - length) throw new ParseException("Source byte limit exceeded");
                output.write(buffer, 0, length);
            }
        }
        return parse(output.toByteArray());
    }

    public static OriginalLayout parse(byte[] source) throws IOException {
        if (source == null) throw new IllegalArgumentException("Source required");
        if (source.length > MAX_SOURCE_BYTES) throw new ParseException("Source byte limit exceeded");
        byte[] original = source.clone();
        String text;
        try {
            text = StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(original)).toString();
        } catch (CharacterCodingException ex) { throw new ParseException("Valid UTF-8 required", ex); }
        if (text.startsWith("\ufeff")) text = text.substring(1);
        // Mandatory, independent of optional Android JAXP feature support.
        // Character input prevents declarations from reinterpreting scanned bytes.
        // Conservative rejection applies even to these tokens in comments/CDATA.
        if (text.indexOf('\0') >= 0 || text.contains("<!DOCTYPE") || text.contains("<!ENTITY"))
            throw new ParseException("NUL, DTD and entity declarations forbidden");
        try {
            preflight(text);
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setValidating(false);
            factory.setExpandEntityReferences(false);
            try { factory.setXIncludeAware(false); } catch (UnsupportedOperationException ignored) { /* default off */ }
            feature(factory, "http://apache.org/xml/features/disallow-doctype-decl", true);
            feature(factory, "http://xml.org/sax/features/external-general-entities", false);
            feature(factory, "http://xml.org/sax/features/external-parameter-entities", false);
            feature(factory, "http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
            feature(factory, "http://javax.xml.XMLConstants/feature/secure-processing", true);
            attribute(factory, "http://javax.xml.XMLConstants/property/accessExternalDTD", "");
            attribute(factory, "http://javax.xml.XMLConstants/property/accessExternalSchema", "");
            DocumentBuilder builder = factory.newDocumentBuilder();
            builder.setEntityResolver(rejectExternalResolver());
            builder.setErrorHandler(new StrictHandler());
            Document parsed = builder.parse(new InputSource(new StringReader(text)));
            Node element = parsed.getDocumentElement();
            if (parsed.getDoctype() != null || element == null || !"layout".equals(element.getNodeName())
                    || element.getNamespaceURI() != null) throw new ParseException("Expected unnamespaced layout root");
            XmlNode document = new XmlNode(parsed, 0, new int[] {0});
            XmlNode root = document.elements("layout").get(0);
            return new OriginalLayout(original, document, root);
        } catch (ParserConfigurationException ex) { throw new ParseException("XML parser configuration failed", ex); }
        catch (SAXException ex) { throw new ParseException("Invalid or oversized layout XML", ex); }
    }

    /** SAX bounds checked before allocating a DOM, avoiding deep-tree recursion. */
    private static void preflight(String text) throws ParserConfigurationException, SAXException, IOException {
        SAXParserFactory factory = SAXParserFactory.newInstance();
        factory.setNamespaceAware(true);
        factory.setValidating(false);
        XMLReader reader = factory.newSAXParser().getXMLReader();
        reader.setEntityResolver(rejectExternalResolver());
        StrictHandler handler = new StrictHandler() {
            private int depth;
            private int elements;
            @Override public void startElement(String uri, String local, String qName, Attributes attrs)
                    throws SAXException {
                if (++depth > MAX_DEPTH || ++elements > MAX_NODES || attrs.getLength() > MAX_ATTRIBUTES)
                    throw new SAXException("XML preflight limit exceeded");
            }
            @Override public void endElement(String uri, String local, String qName) { depth--; }
        };
        reader.setContentHandler(handler);
        reader.setErrorHandler(handler);
        reader.parse(new InputSource(new StringReader(text)));
    }

    private static class StrictHandler extends DefaultHandler {
        @Override public void warning(SAXParseException ex) throws SAXException { throw ex; }
        @Override public void error(SAXParseException ex) throws SAXException { throw ex; }
        @Override public void fatalError(SAXParseException ex) throws SAXException { throw ex; }
    }
    private static EntityResolver rejectExternalResolver() {
        return new EntityResolver() {
            @Override public InputSource resolveEntity(String publicId, String systemId) throws SAXException {
                throw new SAXException("External XML forbidden");
            }
        };
    }
    private static void feature(DocumentBuilderFactory factory, String name, boolean value) {
        try { factory.setFeature(name, value); } catch (ParserConfigurationException ignored) { /* mandatory guards above */ }
    }
    private static void attribute(DocumentBuilderFactory factory, String name, String value) {
        try { factory.setAttribute(name, value); } catch (IllegalArgumentException ignored) { /* mandatory guards above */ }
    }
    private static boolean hasSetting(Group group, String name) {
        for (Entry entry : group.entries) if (name.equals(entry.name)) return true;
        return false;
    }
    private static boolean onlyAttributes(XmlNode node, String... names) {
        for (String key : node.attributes.keySet()) {
            boolean found = false;
            for (String name : names) if (key.equals(name)) found = true;
            if (!found) return false;
        }
        return true;
    }
    private static boolean plainChildren(XmlNode node, String... tags) {
        for (XmlNode child : node.children) {
            if (child.nodeType == Node.COMMENT_NODE) continue;
            if ((child.nodeType == Node.TEXT_NODE || child.nodeType == Node.CDATA_SECTION_NODE)
                    && child.value.trim().isEmpty()) continue;
            boolean found = false;
            for (String tag : tags) if (child.isElement(tag)) found = true;
            if (!found) return false;
        }
        return true;
    }
    private static void checkContext(Map<String, String> context) {
        if (context == null) throw new IllegalArgumentException("Selector map required");
        for (Map.Entry<String, String> entry : context.entrySet())
            if (entry.getKey() == null || entry.getValue() == null)
                throw new IllegalArgumentException("Selector keys/values must be nonnull");
    }
    private static <T> List<T> frozen(List<T> values) {
        return Collections.unmodifiableList(new ArrayList<T>(values));
    }
    private static <K, V> Map<K, V> frozenMap(Map<K, V> values) {
        return Collections.unmodifiableMap(new LinkedHashMap<K, V>(values));
    }
}
