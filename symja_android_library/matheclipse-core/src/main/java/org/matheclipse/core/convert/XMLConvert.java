package org.matheclipse.core.convert;

import java.io.IOException;
import java.io.StringReader;
import javax.xml.XMLConstants;
import javax.xml.parsers.DocumentBuilder;
import javax.xml.parsers.DocumentBuilderFactory;
import javax.xml.parsers.ParserConfigurationException;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;
import org.w3c.dom.Attr;
import org.w3c.dom.Document;
import org.w3c.dom.DocumentType;
import org.w3c.dom.NamedNodeMap;
import org.w3c.dom.Node;
import org.w3c.dom.NodeList;
import org.xml.sax.InputSource;
import org.xml.sax.SAXException;

/**
 * XML text as symbolic XML: a document becomes
 * <code>XMLObject("Document")(prolog, root, epilog)</code>, an element
 * <code>XMLElement(name, {attribute -&gt; value, ...}, {child, ...})</code> and its text a string.
 * A name in a namespace is <code>{namespaceURI, localName}</code>.
 *
 * <p>
 * Inside the root element, the text of CDATA sections and entities is part of the text around it,
 * and comments and processing instructions are dropped. White space in a text is collapsed to single
 * spaces and trimmed, so text which is only white space between elements disappears. Before and
 * after the root element, comments and processing instructions are
 * <code>XMLObject("Comment")(text)</code> and
 * <code>XMLObject("ProcessingInstruction")(target, data)</code>, and a document type declaration is
 * <code>XMLObject("Doctype")(name, "InternalSubset" -&gt; text)</code>.
 *
 * <p>
 * The parser reads no external entity and no external DTD: the text alone is the document. Entities
 * declared in the document itself are expanded.
 */
public final class XMLConvert {

  private XMLConvert() {}

  /**
   * Parse XML text.
   *
   * @return <code>$Failed</code>, after a message, if the text is not well formed XML
   * @throws IOException if the text cannot be read
   */
  public static IExpr importXML(String text) throws IOException {
    Document document;
    try {
      DocumentBuilder builder = newBuilder();
      document = builder.parse(new InputSource(new StringReader(text)));
    } catch (SAXException ex) {
      // The XML text cannot be parsed: `1`
      Errors.printMessage(S.Import, "nfprserr", F.list(F.stringx(String.valueOf(ex.getMessage()))),
          EvalEngine.get());
      return S.$Failed;
    } catch (ParserConfigurationException ex) {
      throw new IOException(ex.getMessage(), ex);
    }
    IASTAppendable prolog = F.ListAlloc();
    if (text.trim().startsWith("<?xml")) {
      IASTAppendable declaration = F.ListAlloc(3);
      declaration.append(F.Rule(F.stringx("Version"), F.stringx(document.getXmlVersion())));
      if (document.getXmlEncoding() != null) {
        declaration.append(F.Rule(F.stringx("Encoding"), F.stringx(document.getXmlEncoding())));
      }
      if (document.getXmlStandalone()) {
        declaration.append(F.Rule(F.stringx("Standalone"), F.stringx("yes")));
      }
      IASTAppendable call = F.ast(object("Declaration"), declaration.argSize());
      call.appendArgs(declaration);
      prolog.append(call);
    }
    IASTAppendable epilog = F.ListAlloc();
    IExpr root = F.NIL;
    NodeList children = document.getChildNodes();
    for (int i = 0; i < children.getLength(); i++) {
      Node node = children.item(i);
      if (node.getNodeType() == Node.ELEMENT_NODE) {
        root = element(node);
      } else {
        IExpr other = node(node);
        if (other.isPresent()) {
          (root.isPresent() ? epilog : prolog).append(other);
        }
      }
    }
    return F.ternaryAST3(object("Document"), prolog, root.isPresent() ? root : F.CEmptyList,
        epilog);
  }

  private static DocumentBuilder newBuilder() throws ParserConfigurationException {
    DocumentBuilderFactory factory = DocumentBuilderFactory.newInstance();
    factory.setFeature(XMLConstants.FEATURE_SECURE_PROCESSING, true);
    setFeature(factory, "http://xml.org/sax/features/external-general-entities", false);
    setFeature(factory, "http://xml.org/sax/features/external-parameter-entities", false);
    setFeature(factory, "http://apache.org/xml/features/nonvalidating/load-external-dtd", false);
    factory.setXIncludeAware(false);
    factory.setExpandEntityReferences(true);
    factory.setNamespaceAware(true);
    factory.setCoalescing(false);
    DocumentBuilder builder = factory.newDocumentBuilder();
    // no message on standard error for a document which is not well formed: the exception says it
    builder.setErrorHandler(new org.xml.sax.ErrorHandler() {
      @Override
      public void warning(org.xml.sax.SAXParseException exception) {
        // ignored
      }

      @Override
      public void error(org.xml.sax.SAXParseException exception) throws SAXException {
        throw exception;
      }

      @Override
      public void fatalError(org.xml.sax.SAXParseException exception) throws SAXException {
        throw exception;
      }
    });
    return builder;
  }

  private static void setFeature(DocumentBuilderFactory factory, String feature, boolean value) {
    try {
      factory.setFeature(feature, value);
    } catch (ParserConfigurationException ex) {
      // a parser without this feature has nothing to switch off
    }
  }

  /** <code>XMLObject(type)</code>, the head of a part of a document which is not an element. */
  private static IAST object(String type) {
    return F.unaryAST1(S.XMLObject, F.stringx(type));
  }

  /** The name of an element or an attribute: <code>{namespaceURI, localName}</code> in a namespace. */
  private static IExpr name(Node node) {
    String uri = node.getNamespaceURI();
    String local = node.getLocalName();
    if (uri == null || local == null) {
      return F.stringx(node.getNodeName());
    }
    return F.List(F.stringx(uri), F.stringx(local));
  }

  private static IExpr element(Node node) {
    IASTAppendable attributes = F.ListAlloc();
    NamedNodeMap map = node.getAttributes();
    if (map != null) {
      for (int i = 0; i < map.getLength(); i++) {
        Attr attribute = (Attr) map.item(i);
        attributes.append(F.Rule(name(attribute), F.stringx(attribute.getValue())));
      }
    }
    IASTAppendable contents = F.ListAlloc();
    StringBuilder text = new StringBuilder();
    appendContents(node, contents, text);
    appendText(contents, text);
    return F.ternaryAST3(S.XMLElement, name(node), attributes, contents);
  }

  /**
   * Append the children of a node: elements as <code>XMLElement</code>, neighbouring text, CDATA
   * sections and the text of entities as one string; comments and processing instructions are
   * dropped.
   */
  private static void appendContents(Node node, IASTAppendable contents, StringBuilder text) {
    NodeList children = node.getChildNodes();
    for (int i = 0; i < children.getLength(); i++) {
      Node child = children.item(i);
      switch (child.getNodeType()) {
        case Node.TEXT_NODE:
        case Node.CDATA_SECTION_NODE:
          text.append(child.getNodeValue());
          break;
        case Node.ENTITY_REFERENCE_NODE:
          appendContents(child, contents, text);
          break;
        case Node.ELEMENT_NODE:
          appendText(contents, text);
          contents.append(element(child));
          break;
        default:
          break;
      }
    }
  }

  /** Append the collected text, white space collapsed and trimmed, and start a new one. */
  private static void appendText(IASTAppendable contents, StringBuilder text) {
    String normalized = text.toString().replaceAll("\\s+", " ").trim();
    text.setLength(0);
    if (!normalized.isEmpty()) {
      contents.append(F.stringx(normalized));
    }
  }

  /**
   * A comment, a processing instruction or a document type declaration before or after the root
   * element; {@link F#NIL} for anything else.
   */
  private static IExpr node(Node node) {
    switch (node.getNodeType()) {
      case Node.COMMENT_NODE:
        return F.unaryAST1(object("Comment"), F.stringx(node.getNodeValue()));
      case Node.PROCESSING_INSTRUCTION_NODE:
        return F.binaryAST2(object("ProcessingInstruction"), F.stringx(node.getNodeName()),
            F.stringx(node.getNodeValue()));
      case Node.DOCUMENT_TYPE_NODE: {
        String subset = ((DocumentType) node).getInternalSubset();
        if (subset == null || subset.trim().isEmpty()) {
          return F.unaryAST1(object("Doctype"), F.stringx(node.getNodeName()));
        }
        return F.binaryAST2(object("Doctype"), F.stringx(node.getNodeName()),
            F.Rule(F.stringx("InternalSubset"), F.stringx(subset.trim())));
      }
      default:
        return F.NIL;
    }
  }
}
