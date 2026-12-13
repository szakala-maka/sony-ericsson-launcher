package dev.k770.nativeui;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.InputStream;
import java.io.OutputStream;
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
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import org.w3c.dom.Document;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.xml.sax.ErrorHandler;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;
import org.xml.sax.SAXParseException;

/**
 * Lossless source plus an immutable model of the recovered Sony Ericsson menu.ml.
 * This is a declaration model, NOT a reconstruction of the firmware menu engine.
 * No resource names are converted to display strings or replacement graphics.
 * No declaration is assumed visible, enabled, or executable.
 *
 * Java 8 / Android, with no Android or external library dependency. Input is
 * strictly UTF-8 (the recovered file's encoding), bounded, and DTD-free. The
 * caller retains ownership of input/output streams.
 */
public final class OriginalMenu {
    public static final int MAX_SOURCE_BYTES = 2 * 1024 * 1024;
    public static final int MAX_DEPTH = 128;
    public static final int MAX_NODES = 50000;

    public enum Kind { ELEMENT, TEXT, CDATA, COMMENT, PROCESSING_INSTRUCTION }
    public enum Visibility { UNRESOLVED }
    public enum LinkResolution { UNRESOLVED_INTERNAL_HOOK, UNRESOLVED_OTHER_LINK }
    public enum Requirement {
        RUNTIME_VISIBILITY, REPLACEMENT_SELECTION, LOCK_POLICY,
        INTERNAL_ACTION, OTHER_LINK_BEHAVIOR, LAYOUT_GEOMETRY,
        ACCELERATOR_MAPPING, HIGHLIGHT_INTERPRETATION, RESOURCE_LOOKUP
    }

    public static final class ParseException extends IOException {
        private static final long serialVersionUID = 1L;
        public ParseException(String message) { super(message); }
        public ParseException(String message, Throwable cause) { super(message, cause); }
    }

    public static final class MissingResourceException extends IOException {
        private static final long serialVersionUID = 1L;
        public MissingResourceException(String message) { super(message); }
    }

    /**
     * The provider must look up the actual recovered tables/assets. A miss must
     * return null or throw; implementations must never synthesize friendly names
     * or substitute Android/drawn icons. Provenance identifies the original
     * file/table/offset; bytes are the actual recovered encoded resource.
     */
    public interface OriginalResources {
        ResourceData findText(String textId) throws IOException;
        ResourceData findIcon(String source, String identifier, String position) throws IOException;
    }

    public static final class ResourceData {
        private final byte[] originalBytes;
        public final String provenance;
        /** Null for non-text resources; decoding belongs to the format decoder. */
        public final String decodedText;

        public ResourceData(byte[] originalBytes, String provenance, String decodedText) {
            if (originalBytes == null || originalBytes.length == 0)
                throw new IllegalArgumentException("Actual recovered resource bytes required");
            if (provenance == null || provenance.trim().isEmpty())
                throw new IllegalArgumentException("Original resource provenance required");
            this.originalBytes = originalBytes.clone();
            this.provenance = provenance;
            this.decodedText = decodedText;
        }

        public byte[] originalBytes() { return originalBytes.clone(); }
    }

    /**
     * Complete XML infoset node. Attributes (including unknown ones), whitespace,
     * comments, CDATA, processing instructions, and unknown descendants survive.
     * path is an occurrence address, not a firmware identity; IDs can repeat.
     * Attribute order / lexical entity spelling live in originalBytes(), not DOM.
     */
    public static final class XmlNode {
        public final Kind kind;
        public final String name;
        public final String namespaceUri;
        public final String value;
        public final String path;
        public final Map<String, String> attributes;
        public final List<XmlNode> children;

        private XmlNode(Kind kind, String name, String namespaceUri, String value, String path,
                        Map<String, String> attributes, List<XmlNode> children) {
            this.kind = kind;
            this.name = name;
            this.namespaceUri = namespaceUri;
            this.value = value;
            this.path = path;
            this.attributes = attributes.isEmpty() ? Collections.emptyMap() : Collections.unmodifiableMap(new LinkedHashMap<String, String>(attributes));
            this.children = immutable(children);
        }

        /** Null means absent, distinct from an explicitly empty attribute. */
        public String attribute(String name) { return attributes.get(name); }

        /** Direct children in source order; never a descendant/flattened query. */
        public List<XmlNode> children(String tag) {
            List<XmlNode> result = new ArrayList<XmlNode>();
            for (XmlNode child : children)
                if (isOriginalElement(child, tag)) result.add(child);
            return immutable(result);
        }

        /** Concatenated descendant text, with XML whitespace preserved. */
        public String text() {
            if (kind == Kind.TEXT || kind == Kind.CDATA) return value;
            if (kind != Kind.ELEMENT) return "";
            StringBuilder result = new StringBuilder();
            for (XmlNode child : children) result.append(child.text());
            return result.toString();
        }

        /** Semantic XML serialization; originalBytes() is the byte-exact form. */
        public String xml() {
            StringBuilder result = new StringBuilder();
            appendXml(this, result);
            return result.toString();
        }
    }

    public static final class Menu {
        public final XmlNode xml;
        private Menu(XmlNode xml) { this.xml = xml; }
        public String id() { return xml.attribute("id"); }
        public String layout() { return xml.attribute("layout"); }
        /** Source declarations only, with no visibility/replacement filtering. */
        public List<Entry> entries() { return entryChildren(xml); }
        public List<Label> labels() { return labelChildren(xml); }
        public List<XmlNode> accelerators() { return xml.children("accelerator"); }
        public List<XmlNode> highlights() { return xml.children("highlight"); }
        public List<Requirement> runtimeRequirements() {
            List<Requirement> result = new ArrayList<Requirement>();
            result.add(Requirement.RUNTIME_VISIBILITY);
            if (layout() != null) result.add(Requirement.LAYOUT_GEOMETRY);
            if (!accelerators().isEmpty()) result.add(Requirement.ACCELERATOR_MAPPING);
            if (!highlights().isEmpty()) result.add(Requirement.HIGHLIGHT_INTERPRETATION);
            return immutable(result);
        }
    }

    public static final class Entry {
        public final XmlNode xml;
        private Entry(XmlNode xml) { this.xml = xml; }
        public String id() { return xml.attribute("id"); }
        public String replacement() { return xml.attribute("replace"); }
        public String lock() { return xml.attribute("lock"); }
        public List<Menu> menus() { return menuChildren(xml); }
        public List<Label> labels() { return labelChildren(xml); }
        public List<Icon> icons() {
            List<Icon> result = new ArrayList<Icon>();
            for (XmlNode child : xml.children("icon")) result.add(new Icon(child));
            return immutable(result);
        }
        public List<Link> links() {
            List<Link> result = new ArrayList<Link>();
            for (XmlNode child : xml.children("link")) result.add(new Link(child));
            return immutable(result);
        }
        /** XML alone establishes neither visibility nor its firmware predicate. */
        public Visibility visibility() { return Visibility.UNRESOLVED; }
        public List<Requirement> runtimeRequirements() {
            List<Requirement> result = new ArrayList<Requirement>();
            result.add(Requirement.RUNTIME_VISIBILITY);
            if (replacement() != null) result.add(Requirement.REPLACEMENT_SELECTION);
            if (lock() != null) result.add(Requirement.LOCK_POLICY);
            if (!labels().isEmpty() || !icons().isEmpty()) result.add(Requirement.RESOURCE_LOOKUP);
            for (Link link : links()) {
                Requirement requirement = "internal".equals(link.type())
                        ? Requirement.INTERNAL_ACTION : Requirement.OTHER_LINK_BEHAVIOR;
                if (!result.contains(requirement)) result.add(requirement);
            }
            return immutable(result);
        }
    }

    public static final class Label {
        public final XmlNode xml;
        private Label(XmlNode xml) { this.xml = xml; }
        public String type() { return xml.attribute("type"); }
        public String textId() { return xml.attribute("textid"); }
        public List<XmlNode> inlineTexts() { return xml.children("text"); }

        /**
         * Resolve only an actual text resource or an unambiguous original inline
         * <text>. Unknown/mixed forms fail instead of guessing precedence.
         */
        public String requireText(OriginalResources resources) throws IOException {
            List<XmlNode> inline = inlineTexts();
            if (textId() == null && inline.size() == 1) {
                for (XmlNode child : xml.children) {
                    if (child.kind == Kind.ELEMENT && child != inline.get(0))
                        throw new MissingResourceException("Unrecovered label form at " + xml.path);
                    if ((child.kind == Kind.TEXT || child.kind == Kind.CDATA) && !child.value.trim().isEmpty())
                        throw new MissingResourceException("Unrecovered mixed label form at " + xml.path);
                }
                if (!inline.get(0).children.isEmpty()) {
                    for (XmlNode child : inline.get(0).children)
                        if (child.kind == Kind.ELEMENT)
                            throw new MissingResourceException("Unrecovered inline text form at " + xml.path);
                }
                return inline.get(0).text();
            }
            if (textId() == null || !inline.isEmpty())
                throw new MissingResourceException("Unrecovered label form at " + xml.path);
            for (XmlNode child : xml.children)
                if (child.kind == Kind.ELEMENT || ((child.kind == Kind.TEXT || child.kind == Kind.CDATA)
                        && !child.value.trim().isEmpty()))
                    throw new MissingResourceException("Unrecovered label form at " + xml.path);
            if (resources == null) throw new MissingResourceException("Original text provider required: " + textId());
            ResourceData data = resources.findText(textId());
            if (data == null || data.decodedText == null)
                throw new MissingResourceException("Original text unavailable: " + textId());
            return data.decodedText;
        }
    }

    public static final class Icon {
        public final XmlNode xml;
        private Icon(XmlNode xml) { this.xml = xml; }
        public String position() { return xml.attribute("pos"); }
        public String source() { return xml.attribute("source"); }
        /** Exact reference text; do not normalize or derive names from it. */
        public String identifier() { return xml.text(); }
        public ResourceData requireResource(OriginalResources resources) throws IOException {
            if (resources == null)
                throw new MissingResourceException("Original icon provider required: " + identifier());
            if (source() == null || position() == null || identifier().isEmpty())
                throw new MissingResourceException("Unrecovered icon form at " + xml.path);
            for (XmlNode child : xml.children)
                if (child.kind == Kind.ELEMENT)
                    throw new MissingResourceException("Unrecovered icon form at " + xml.path);
            ResourceData data = resources.findIcon(source(), identifier(), position());
            if (data == null) throw new MissingResourceException("Original icon unavailable: " + identifier());
            return data;
        }
    }

    public static final class Link {
        public final XmlNode xml;
        private Link(XmlNode xml) { this.xml = xml; }
        public String type() { return xml.attribute("type"); }
        public String declaredTarget() { return xml.text(); }
        public LinkResolution resolution() {
            return "internal".equals(type()) ? LinkResolution.UNRESOLVED_INTERNAL_HOOK
                    : LinkResolution.UNRESOLVED_OTHER_LINK;
        }
    }

    private final byte[] original;
    private final XmlNode root;
    private final List<XmlNode> documentNodes;
    private final List<Menu> menus;
    private final List<Entry> entries;

    private OriginalMenu(byte[] original, XmlNode root, List<XmlNode> documentNodes) {
        this.original = original;
        this.root = root;
        this.documentNodes = immutable(documentNodes);
        List<Menu> allMenus = new ArrayList<Menu>();
        List<Entry> allEntries = new ArrayList<Entry>();
        index(root, allMenus, allEntries);
        menus = immutable(allMenus);
        entries = immutable(allEntries);
    }

    public XmlNode root() { return root; }
    public List<XmlNode> documentNodes() { return documentNodes; }
    /** All declarations in preorder; this is an index, not a navigation menu. */
    public List<Menu> menus() { return menus; }
    public List<Entry> entries() { return entries; }
    public byte[] originalBytes() { return original.clone(); }
    public void writeOriginal(OutputStream stream) throws IOException { stream.write(original); }
    /** Always false until original menu engine behavior is independently recovered. */
    public boolean isRuntimeComplete() { return false; }

    public List<Menu> menusById(String id) {
        List<Menu> result = new ArrayList<Menu>();
        for (Menu menu : menus) if (equal(id, menu.id())) result.add(menu);
        return immutable(result);
    }

    public List<Entry> elementsById(String id) {
        List<Entry> result = new ArrayList<Entry>();
        for (Entry entry : entries) if (equal(id, entry.id())) result.add(entry);
        return immutable(result);
    }

    /** Deliberately refuses duplicate IDs; resolve duplicates by occurrence path. */
    public Menu uniqueMenu(String id) {
        List<Menu> matches = menusById(id);
        if (matches.size() != 1)
            throw new IllegalArgumentException("Expected one menu for " + id + "; found " + matches.size());
        return matches.get(0);
    }

    public static OriginalMenu parse(InputStream stream) throws IOException {
        if (stream == null) throw new IllegalArgumentException("Input stream required");
        ByteArrayOutputStream bytes = new ByteArrayOutputStream();
        byte[] buffer = new byte[8192];
        int count;
        while ((count = stream.read(buffer)) != -1) {
            if (count == 0) {
                int single = stream.read();
                if (single == -1) break;
                if (bytes.size() == MAX_SOURCE_BYTES) throw new ParseException("Menu exceeds source byte limit");
                bytes.write(single);
                continue;
            }
            if (bytes.size() > MAX_SOURCE_BYTES - count) throw new ParseException("Menu exceeds source byte limit");
            bytes.write(buffer, 0, count);
        }
        return parse(bytes.toByteArray());
    }

    public static OriginalMenu parse(byte[] source) throws IOException {
        if (source == null) throw new IllegalArgumentException("Source required");
        if (source.length > MAX_SOURCE_BYTES) throw new ParseException("Menu exceeds source byte limit");
        byte[] original = source.clone();
        String text;
        try {
            text = StandardCharsets.UTF_8.newDecoder().onMalformedInput(CodingErrorAction.REPORT)
                    .onUnmappableCharacter(CodingErrorAction.REPORT).decode(ByteBuffer.wrap(original)).toString();
        } catch (CharacterCodingException ex) {
            throw new ParseException("Menu must be valid UTF-8", ex);
        }
        if (text.startsWith("\ufeff")) text = text.substring(1);
        // Independent of JAXP feature support on Android. Parse characters, never
        // let an encoding declaration reinterpret unscanned original bytes.
        // Conservative: these tokens are refused even inside comments/CDATA.
        if (text.indexOf('\0') >= 0 || text.contains("<!DOCTYPE") || text.contains("<!ENTITY"))
            throw new ParseException("NUL, DTD and entity declarations are forbidden");
        try {
            DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
            factory.setNamespaceAware(true);
            factory.setValidating(false);
            factory.setExpandEntityReferences(false);
            // Some Android factories lack JAXP/Xerces security options. The
            // unconditional guard above + rejecting resolver remain mandatory.
            feature(factory, "http://apache.org/xml/features/disallow-doctype-decl", true);
            feature(factory, "http://xml.org/sax/features/external-general-entities", false);
            feature(factory, "http://xml.org/sax/features/external-parameter-entities", false);
            feature(factory, "http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
            feature(factory, "http://javax.xml.XMLConstants/feature/secure-processing", true);
            try { factory.setXIncludeAware(false); } catch (UnsupportedOperationException ignored) { /* default off */ }
            attribute(factory, "http://javax.xml.XMLConstants/property/accessExternalDTD", "");
            attribute(factory, "http://javax.xml.XMLConstants/property/accessExternalSchema", "");
            DocumentBuilder builder = factory.newDocumentBuilder();
            builder.setEntityResolver((publicId, systemId) -> {
                throw new SAXException("External XML resolution forbidden");
            });
            builder.setErrorHandler(new ErrorHandler() {
                @Override public void warning(SAXParseException ex) throws SAXException { throw ex; }
                @Override public void error(SAXParseException ex) throws SAXException { throw ex; }
                @Override public void fatalError(SAXParseException ex) throws SAXException { throw ex; }
            });
            Document document = builder.parse(new InputSource(new StringReader(text)));
            if (document.getDoctype() != null) throw new ParseException("DTD forbidden");
            Node documentRoot = document.getDocumentElement();
            if (documentRoot == null || !"mml".equals(documentRoot.getNodeName())
                    || documentRoot.getNamespaceURI() != null)
                throw new ParseException("Expected unnamespaced original mml root");
            int[] nodeCount = {0};
            List<XmlNode> nodes = convertChildren(document, "", 0, nodeCount);
            XmlNode root = null;
            for (XmlNode node : nodes) if (node.kind == Kind.ELEMENT) root = node;
            return new OriginalMenu(original, root, nodes);
        } catch (ParserConfigurationException ex) {
            throw new ParseException("Cannot configure secure XML parser", ex);
        } catch (SAXException ex) {
            throw new ParseException("Invalid menu XML", ex);
        }
    }

    private static void feature(DocumentBuilderFactory factory, String name, boolean value) {
        try { factory.setFeature(name, value); } catch (ParserConfigurationException ignored) { /* guarded above */ }
    }

    private static void attribute(DocumentBuilderFactory factory, String name, String value) {
        try { factory.setAttribute(name, value); } catch (IllegalArgumentException ignored) { /* guarded above */ }
    }

    private static List<XmlNode> convertChildren(Node parent, String path, int depth, int[] count) throws ParseException {
        if (depth > MAX_DEPTH) throw new ParseException("Menu exceeds XML depth limit");
        List<XmlNode> result = new ArrayList<XmlNode>();
        Map<String, Integer> occurrences = new LinkedHashMap<String, Integer>();
        for (Node node = parent.getFirstChild(); node != null; node = node.getNextSibling()) {
            if (++count[0] > MAX_NODES) throw new ParseException("Menu exceeds XML node limit");
            Kind kind;
            switch (node.getNodeType()) {
                case Node.ELEMENT_NODE: kind = Kind.ELEMENT; break;
                case Node.TEXT_NODE: kind = Kind.TEXT; break;
                case Node.CDATA_SECTION_NODE: kind = Kind.CDATA; break;
                case Node.COMMENT_NODE: kind = Kind.COMMENT; break;
                case Node.PROCESSING_INSTRUCTION_NODE: kind = Kind.PROCESSING_INSTRUCTION; break;
                default: throw new ParseException("Unsupported XML node type: " + node.getNodeType());
            }
            String name = node.getNodeName();
            String key = kind + ":" + name;
            int ordinal = occurrences.containsKey(key) ? occurrences.get(key) + 1 : 1;
            occurrences.put(key, ordinal);
            String segment = kind == Kind.ELEMENT ? name : kind == Kind.PROCESSING_INSTRUCTION
                    ? "processing-instruction(" + name + ")" : name;
            String nodePath = path + "/" + segment + "[" + ordinal + "]";
            Map<String, String> attributes = new LinkedHashMap<String, String>();
            NamedNodeMap sourceAttributes = node.getAttributes();
            if (sourceAttributes != null) for (int i = 0; i < sourceAttributes.getLength(); i++) {
                Node attribute = sourceAttributes.item(i);
                attributes.put(attribute.getNodeName(), attribute.getNodeValue());
            }
            List<XmlNode> children = kind == Kind.ELEMENT
                    ? convertChildren(node, nodePath, depth + 1, count) : Collections.<XmlNode>emptyList();
            result.add(new XmlNode(kind, name, node.getNamespaceURI(), node.getNodeValue(), nodePath, attributes, children));
        }
        return result;
    }

    private static List<Menu> menuChildren(XmlNode node) {
        List<Menu> result = new ArrayList<Menu>();
        for (XmlNode child : node.children("menu")) result.add(new Menu(child));
        return immutable(result);
    }

    private static List<Entry> entryChildren(XmlNode node) {
        List<Entry> result = new ArrayList<Entry>();
        for (XmlNode child : node.children("element")) result.add(new Entry(child));
        return immutable(result);
    }

    private static List<Label> labelChildren(XmlNode node) {
        List<Label> result = new ArrayList<Label>();
        for (XmlNode child : node.children("label")) result.add(new Label(child));
        return immutable(result);
    }

    private static void index(XmlNode node, List<Menu> menus, List<Entry> entries) {
        if (node.kind != Kind.ELEMENT) return;
        if (isOriginalElement(node, "menu")) menus.add(new Menu(node));
        if (isOriginalElement(node, "element")) entries.add(new Entry(node));
        for (XmlNode child : node.children) index(child, menus, entries);
    }

    private static <T> List<T> immutable(List<T> source) {
        return source.isEmpty() ? Collections.emptyList() : Collections.unmodifiableList(new ArrayList<T>(source));
    }

    private static boolean equal(Object a, Object b) { return a == null ? b == null : a.equals(b); }

    private static boolean isOriginalElement(XmlNode node, String name) {
        return node.kind == Kind.ELEMENT && node.namespaceUri == null && name.equals(node.name);
    }

    private static void appendXml(XmlNode node, StringBuilder out) {
        switch (node.kind) {
            case ELEMENT:
                out.append('<').append(node.name);
                for (Map.Entry<String, String> attribute : node.attributes.entrySet())
                    out.append(' ').append(attribute.getKey()).append("=\"")
                            .append(escape(attribute.getValue(), true)).append('"');
                out.append('>');
                for (XmlNode child : node.children) appendXml(child, out);
                out.append("</").append(node.name).append('>');
                break;
            case TEXT: out.append(escape(node.value, false)); break;
            case CDATA: out.append("<![CDATA[").append(node.value).append("]]>"); break;
            case COMMENT: out.append("<!--").append(node.value).append("-->"); break;
            case PROCESSING_INSTRUCTION:
                out.append("<?").append(node.name);
                if (node.value != null && !node.value.isEmpty()) out.append(' ').append(node.value);
                out.append("?>");
                break;
            default: throw new AssertionError(node.kind);
        }
    }

    private static String escape(String text, boolean attribute) {
        String escaped = text.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;")
                .replace("\r", "&#13;");
        return attribute ? escaped.replace("\"", "&quot;").replace("\n", "&#10;").replace("\t", "&#9;") : escaped;
    }
}
