package org.matheclipse.semantic;

import java.io.IOException;
import java.io.StringReader;
import java.math.BigInteger;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import javax.xml.stream.XMLInputFactory;
import javax.xml.stream.XMLStreamConstants;
import javax.xml.stream.XMLStreamException;
import javax.xml.stream.XMLStreamReader;
import org.matheclipse.core.basic.Config;
import org.matheclipse.semantic.OpenMathObject.Application;
import org.matheclipse.semantic.OpenMathObject.Binding;
import org.matheclipse.semantic.OpenMathObject.Int;
import org.matheclipse.semantic.OpenMathObject.Real;
import org.matheclipse.semantic.OpenMathObject.Str;
import org.matheclipse.semantic.OpenMathObject.Symbol;
import org.matheclipse.semantic.OpenMathObject.Variable;

/** The XML encoding of OpenMath objects. */
final class OpenMathXml {

  private static final String NAMESPACE = "http://www.openmath.org/OpenMath";

  /**
   * The deepest nesting of a text. The evaluation of a deeper expression is stopped anyway, and
   * reading it could overflow a small thread stack.
   */
  static int maxDepth() {
    return Config.DEFAULT_RECURSION_LIMIT;
  }

  /** The property of the parser with the limit of its own for the depth of the elements. */
  private static final String ELEMENT_DEPTH = "jdk.xml.maxElementDepth";

  // --------------------------------------------------------------------------------- reading

  private final XMLStreamReader in;

  /** The objects with an <code>id</code>, which <code>OMR</code> refers to. */
  private final Map<String, OpenMathObject> shared = new HashMap<>();

  private int depth = 0;

  private OpenMathXml(XMLStreamReader in) {
    this.in = in;
  }

  static OpenMathObject read(String text) throws IOException {
    XMLInputFactory factory = XMLInputFactory.newDefaultFactory();
    // no document type, and with it no entities
    factory.setProperty(XMLInputFactory.SUPPORT_DTD, false);
    factory.setProperty(XMLInputFactory.IS_SUPPORTING_EXTERNAL_ENTITIES, false);
    factory.setProperty(XMLInputFactory.IS_COALESCING, true);
    if (factory.isPropertySupported(ELEMENT_DEPTH)) {
      // some versions of Java stop at 100 elements
      factory.setProperty(ELEMENT_DEPTH, 2 * maxDepth());
    }
    try {
      XMLStreamReader in = factory.createXMLStreamReader(new StringReader(text));
      in.nextTag();
      return new OpenMathXml(in).document();
    } catch (XMLStreamException | IllegalArgumentException ex) {
      throw new IOException(ex.getMessage(), ex);
    }
  }

  private OpenMathObject document() throws XMLStreamException, IOException {
    if (!in.getLocalName().equals("OMOBJ")) {
      return object(OpenMathObject.CD_BASE);
    }
    String cdBase = cdBase(OpenMathObject.CD_BASE);
    List<OpenMathObject> objects = children(cdBase);
    if (objects.size() != 1) {
      throw new IOException("OMOBJ needs one object");
    }
    return objects.get(0);
  }

  private String cdBase(String inherited) {
    String cdBase = in.getAttributeValue(null, "cdbase");
    return cdBase == null ? inherited
        : cdBase.endsWith("/") ? cdBase.substring(0, cdBase.length() - 1) : cdBase;
  }

  /** The objects up to the end of the current element. */
  private List<OpenMathObject> children(String cdBase) throws XMLStreamException, IOException {
    List<OpenMathObject> children = new ArrayList<>();
    while (in.nextTag() == XMLStreamConstants.START_ELEMENT) {
      children.add(object(cdBase));
    }
    return children;
  }

  /** The object of the current start element, which is read up to its end. */
  private OpenMathObject object(String inheritedCdBase) throws XMLStreamException, IOException {
    if (++depth > maxDepth()) {
      throw new IOException("the object is nested too deeply");
    }
    String id = in.getAttributeValue(null, "id");
    OpenMathObject object = content(in.getLocalName(), cdBase(inheritedCdBase));
    depth--;
    if (id != null) {
      shared.put(id, object);
    }
    return object;
  }

  private OpenMathObject content(String element, String cdBase)
      throws XMLStreamException, IOException {
    switch (element) {
      case "OMI":
        return new Int(integer(in.getElementText().replaceAll("\\s", "")));
      case "OMF": {
        String dec = in.getAttributeValue(null, "dec");
        String hex = in.getAttributeValue(null, "hex");
        skipToEnd();
        return new Real(dec != null ? decimal(dec)
            : Double.longBitsToDouble(Long.parseUnsignedLong(required(hex, "dec"), 16)));
      }
      case "OMSTR":
        return new Str(in.getElementText());
      case "OMV": {
        String name = required(in.getAttributeValue(null, "name"), "name");
        skipToEnd();
        return new Variable(name);
      }
      case "OMS": {
        String cd = required(in.getAttributeValue(null, "cd"), "cd");
        String name = required(in.getAttributeValue(null, "name"), "name");
        skipToEnd();
        return new Symbol(cdBase, cd, name);
      }
      case "OMR": {
        String href = required(in.getAttributeValue(null, "href"), "href");
        skipToEnd();
        OpenMathObject target = href.startsWith("#") ? shared.get(href.substring(1)) : null;
        if (target == null) {
          throw new IOException("no object before the reference " + href);
        }
        return target;
      }
      case "OMA": {
        List<OpenMathObject> parts = children(cdBase);
        if (parts.isEmpty()) {
          throw new IOException("OMA without a function");
        }
        return new Application(parts.get(0), List.copyOf(parts.subList(1, parts.size())));
      }
      case "OME": {
        // an error is read like the application of its symbol
        List<OpenMathObject> parts = children(cdBase);
        if (parts.isEmpty() || !(parts.get(0) instanceof Symbol)) {
          throw new IOException("OME without a symbol");
        }
        return new Application(parts.get(0), List.copyOf(parts.subList(1, parts.size())));
      }
      case "OMBIND":
        return binding(cdBase);
      case "OMATTR": {
        in.nextTag();
        in.require(XMLStreamConstants.START_ELEMENT, null, "OMATP");
        skipToEnd();
        List<OpenMathObject> parts = children(cdBase);
        if (parts.size() != 1) {
          throw new IOException("OMATTR needs one object");
        }
        return parts.get(0);
      }
      default:
        throw new IOException("unsupported element " + element);
    }
  }

  private OpenMathObject binding(String cdBase) throws XMLStreamException, IOException {
    in.nextTag();
    OpenMathObject binder = object(cdBase);
    in.nextTag();
    in.require(XMLStreamConstants.START_ELEMENT, null, "OMBVAR");
    List<String> variables = new ArrayList<>();
    for (OpenMathObject variable : children(cdBase)) {
      if (!(variable instanceof Variable)) {
        throw new IOException("OMBVAR needs variables");
      }
      variables.add(((Variable) variable).name());
    }
    List<OpenMathObject> body = children(cdBase);
    if (body.size() != 1) {
      throw new IOException("OMBIND needs one body");
    }
    return new Binding(binder, variables, body.get(0));
  }

  private static BigInteger integer(String digits) throws IOException {
    boolean negative = digits.startsWith("-");
    String number = negative ? digits.substring(1) : digits;
    if (!number.matches("[0-9]+|x[0-9A-Fa-f]+")) {
      throw new IOException("no integer: " + digits);
    }
    BigInteger value = number.startsWith("x") ? new BigInteger(number.substring(1), 16)
        : new BigInteger(number);
    return negative ? value.negate() : value;
  }

  private static double decimal(String dec) {
    switch (dec) {
      case "INF":
        return Double.POSITIVE_INFINITY;
      case "-INF":
        return Double.NEGATIVE_INFINITY;
      default:
        return Double.parseDouble(dec);
    }
  }

  private static String required(String value, String attribute) throws IOException {
    if (value == null) {
      throw new IOException("missing attribute " + attribute);
    }
    return value;
  }

  private void skipToEnd() throws XMLStreamException {
    for (int open = 1; open > 0;) {
      int event = in.next();
      open += event == XMLStreamConstants.START_ELEMENT ? 1
          : event == XMLStreamConstants.END_ELEMENT ? -1 : 0;
    }
  }

  // --------------------------------------------------------------------------------- writing

  static String write(OpenMathObject object) {
    StringBuilder out = new StringBuilder("<OMOBJ xmlns=\"" + NAMESPACE + "\" version=\"2.0\">\n");
    write(object, "  ", out);
    return out.append("</OMOBJ>\n").toString();
  }

  private static void write(OpenMathObject object, String indent, StringBuilder out) {
    out.append(indent);
    switch (object) {
      case Int i -> out.append("<OMI>").append(i.value()).append("</OMI>\n");
      case Real r -> out.append("<OMF dec=\"").append(real(r.value())).append("\"/>\n");
      case Str s -> out.append("<OMSTR>").append(escape(s.value())).append("</OMSTR>\n");
      case Variable v -> out.append("<OMV name=\"").append(escape(v.name())).append("\"/>\n");
      case Symbol s -> {
        out.append("<OMS");
        if (!s.cdBase().equals(OpenMathObject.CD_BASE)) {
          out.append(" cdbase=\"").append(escape(s.cdBase())).append('"');
        }
        out.append(" cd=\"").append(escape(s.cd())).append("\" name=\"").append(escape(s.name()))
            .append("\"/>\n");
      }
      case Application a -> {
        out.append("<OMA>\n");
        write(a.head(), indent + "  ", out);
        a.args().forEach(x -> write(x, indent + "  ", out));
        out.append(indent).append("</OMA>\n");
      }
      case Binding b -> {
        out.append("<OMBIND>\n");
        write(b.binder(), indent + "  ", out);
        out.append(indent).append("  <OMBVAR>");
        b.variables().forEach(
            name -> out.append("<OMV name=\"").append(escape(name)).append("\"/>"));
        out.append("</OMBVAR>\n");
        write(b.body(), indent + "  ", out);
        out.append(indent).append("</OMBIND>\n");
      }
    }
  }

  private static String real(double value) {
    return Double.isInfinite(value) ? (value > 0 ? "INF" : "-INF") : Double.toString(value);
  }

  /** Can the text be written in XML? */
  static boolean isText(String text) {
    return text.codePoints().allMatch(OpenMathXml::isCharacter);
  }

  private static boolean isCharacter(int c) {
    return c >= 0x20 ? (c < 0xD800 || c > 0xDFFF) && c != 0xFFFE && c != 0xFFFF
        : c == '\t' || c == '\n' || c == '\r';
  }

  private static String escape(String text) {
    StringBuilder out = new StringBuilder(text.length());
    text.codePoints().forEach(c -> {
      switch (c) {
        case '&' -> out.append("&amp;");
        case '<' -> out.append("&lt;");
        case '>' -> out.append("&gt;");
        case '"' -> out.append("&quot;");
        // a parser changes these when they are written as they are
        case '\t', '\n', '\r' -> out.append("&#").append(c).append(';');
        default -> {
          if (!isCharacter(c)) {
            throw new SemanticException("omform", text);
          }
          out.appendCodePoint(c);
        }
      }
    });
    return out.toString();
  }
}
