package org.matheclipse.semantic;

import java.math.BigDecimal;
import java.time.DateTimeException;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.Locale;
import java.util.regex.Pattern;
import org.apfloat.Apfloat;
import org.eclipse.rdf4j.model.BNode;
import org.eclipse.rdf4j.model.IRI;
import org.eclipse.rdf4j.model.Literal;
import org.eclipse.rdf4j.model.Value;
import org.eclipse.rdf4j.model.ValueFactory;
import org.eclipse.rdf4j.model.datatypes.XMLDatatypeUtil;
import org.eclipse.rdf4j.model.impl.SimpleValueFactory;
import org.eclipse.rdf4j.model.vocabulary.XSD;
import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.expression.ApfloatNum;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.expression.data.DateGranularity;
import org.matheclipse.core.expression.data.DateObjectExpr;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.IReal;

/**
 * The nodes of an RDF graph as expressions: <code>URL("iri")</code>,
 * <code>RDFBlankNode("id")</code>, strings, numbers, <code>True</code> and <code>False</code>,
 * dates, <code>RDFString("text", "language")</code>, and
 * <code>RDFLiteral("text", "datatype")</code> for every other literal.
 */
final class RdfTerms {

  static final ValueFactory VALUES = SimpleValueFactory.getInstance();

  /**
   * The least precision of a decimal number, the digits which XML Schema asks for. A number with a
   * precision of its own is an <code>xsd:decimal</code>, a machine number an
   * <code>xsd:double</code>.
   */
  private static final int DECIMAL_DIGITS = 18;

  /** The most digits which are written before or after the decimal point. */
  private static final int MAX_PLACES = 100_000;

  /** The characters which can't be written between <code>&lt;</code> and <code>&gt;</code>. */
  private static final Pattern NOT_IN_IRI = Pattern.compile("[\\x00-\\x20<>\"{}|\\\\^`]");

  private RdfTerms() {}

  /** Is <code>expr</code> a <code>URL("address")</code>? */
  static boolean isURL(IExpr expr) {
    return expr.isAST(S.URL, 2) && expr.first().isString();
  }

  /** Is <code>expr</code> a call <code>head("text")</code>? */
  static boolean isNamed(IExpr expr, IExpr head) {
    return expr.isAST(head, 2) && expr.first().isString();
  }

  static IRI iri(String text, IExpr source) {
    if (text.indexOf(':') < 0 || NOT_IN_IRI.matcher(text).find()) {
      throw SemanticException.node(source);
    }
    return VALUES.createIRI(text);
  }

  /** The node <code>expr</code> stands for. */
  static Value toValue(IExpr expr) {
    if (isURL(expr)) {
      return iri(expr.first().toString(), expr);
    }
    if (isNamed(expr, GraphStore.RDFBlankNode)) {
      return VALUES.createBNode(expr.first().toString());
    }
    if (expr.isString()) {
      return VALUES.createLiteral(expr.toString());
    }
    if (expr.isAST(GraphStore.RDFLiteral, 3) && expr.first().isString()) {
      IExpr datatype = expr.second();
      String name = isURL(datatype) ? datatype.first().toString() : datatype.toString();
      return VALUES.createLiteral(expr.first().toString(), iri(name, expr));
    }
    if (expr.isAST(GraphStore.RDFString, 3) && expr.first().isString()
        && expr.second().isString() && expr.second().toString().matches("[A-Za-z]+(-\\w+)*")) {
      return VALUES.createLiteral(expr.first().toString(), expr.second().toString());
    }
    if (expr.isInteger()) {
      return VALUES.createLiteral(((IInteger) expr).toBigNumerator());
    }
    if (expr instanceof ApfloatNum) {
      BigDecimal decimal = decimal((ApfloatNum) expr);
      // xsd:decimal has no exponent
      if (Math.abs((long) decimal.precision() - decimal.scale()) > MAX_PLACES) {
        throw SemanticException.node(expr);
      }
      // the zeros up to the precision are no digits of the text, but 1.0 isn't the integer 1
      decimal = decimal.stripTrailingZeros();
      return VALUES.createLiteral(
          (decimal.scale() < 1 ? decimal.setScale(1) : decimal).toPlainString(), XSD.DECIMAL);
    }
    if (expr.isInexactNumber() && expr.isReal()) {
      return VALUES.createLiteral(((IReal) expr).doubleValue());
    }
    if (expr.isTrue() || expr.isFalse()) {
      return VALUES.createLiteral(expr.isTrue());
    }
    if (expr instanceof DateObjectExpr) {
      Literal date = date((DateObjectExpr) expr);
      if (date != null) {
        return date;
      }
    }
    throw SemanticException.node(expr);
  }

  /** The digits of a number, as many as its precision. */
  static BigDecimal decimal(ApfloatNum number) {
    Apfloat value = number.apfloatValue();
    // with an exponent: a number may be too large to write all of its digits
    BigDecimal decimal = new BigDecimal(value.toString());
    long missing = value.precision() - decimal.precision();
    return decimal.signum() != 0 && missing > 0 && missing < 100_000
        ? decimal.setScale(decimal.scale() + (int) missing)
        : decimal;
  }

  /** The expression for a node. */
  static IExpr fromValue(Value value) {
    if (value instanceof IRI) {
      return url(value.stringValue());
    }
    if (value instanceof BNode) {
      return F.unaryAST1(GraphStore.RDFBlankNode, F.stringx(((BNode) value).getID()));
    }
    if (value instanceof Literal) {
      return fromLiteral((Literal) value);
    }
    // a triple as a node
    throw new SemanticException("sparqlerr", "quoted triples are not supported");
  }

  static IExpr url(String iri) {
    return F.unaryAST1(S.URL, F.stringx(iri));
  }

  private static IExpr fromLiteral(Literal literal) {
    String label = literal.getLabel();
    if (literal.getLanguage().isPresent()) {
      return F.binaryAST2(GraphStore.RDFString, F.stringx(label),
          F.stringx(literal.getLanguage().get()));
    }
    IRI datatype = literal.getDatatype();
    if (XSD.STRING.equals(datatype)) {
      return F.stringx(label);
    }
    IExpr result = F.NIL;
    try {
      if (XSD.INTEGER.equals(datatype)) {
        result = F.ZZ(literal.integerValue());
      } else if (XSD.DOUBLE.equals(datatype) || XSD.FLOAT.equals(datatype)) {
        // the text of a float has fewer digits than its value
        double d = XMLDatatypeUtil.parseDouble(literal.getLabel());
        result = Double.isFinite(d) ? F.num(d) : F.NIL;
      } else if (XSD.DECIMAL.equals(datatype)) {
        BigDecimal decimal = literal.decimalValue();
        result = F.num(new Apfloat(decimal, Math.max(DECIMAL_DIGITS, decimal.precision())));
      } else if (XSD.BOOLEAN.equals(datatype)) {
        result = F.booleSymbol(literal.booleanValue());
      } else if (XSD.DATE.equals(datatype)) {
        result = DateObjectExpr.newInstance(LocalDate.parse(withSign(label)).atStartOfDay(),
            DateGranularity.DAY);
      } else if (XSD.DATETIME.equals(datatype)) {
        result = dateTime(label);
      }
    } catch (IllegalArgumentException | DateTimeException malformed) {
      // a text which isn't of its type is no error in an RDF graph
    }
    return result.orElse(
        F.binaryAST2(GraphStore.RDFLiteral, F.stringx(label), F.stringx(datatype.stringValue())));
  }

  /** Java writes and reads a year after 9999 with a plus sign, XML Schema has none. */
  private static String withSign(String date) {
    return date.matches("[1-9]\\d{4,}-.*") ? "+" + date : date;
  }

  private static String withoutSign(String date) {
    return date.startsWith("+") ? date.substring(1) : date;
  }

  /** An instant, with its time zone if there is one. */
  private static IExpr dateTime(String text) {
    String label = withSign(text);
    if (!label.matches(".*(Z|[+-]\\d\\d:\\d\\d)")) {
      return DateObjectExpr.newInstance(LocalDateTime.parse(label));
    }
    OffsetDateTime time = OffsetDateTime.parse(label);
    return DateObjectExpr.newInstance(time.toLocalDateTime(), DateGranularity.INSTANT,
        DateObjectExpr.GREGORIAN, F.num(time.getOffset().getTotalSeconds() / 3600.0), false);
  }

  /**
   * The literal of a day or of an instant, or <code>null</code> for another period.
   */
  private static Literal date(DateObjectExpr dateObject) {
    LocalDateTime start = dateObject.start();
    switch (dateObject.getGranularity()) {
      case DAY:
        return VALUES.createLiteral(withoutSign(start.toLocalDate().toString()), XSD.DATE);
      case SECOND:
      case INSTANT:
        // no more digits than a machine number has
        return VALUES.createLiteral(
            withoutSign(
                DateTimeFormatter.ISO_LOCAL_DATE_TIME.format(start.truncatedTo(ChronoUnit.MICROS)))
                + offset(dateObject.getTimeZone()),
            XSD.DATETIME);
      default:
        return null;
    }
  }

  /** The offset such as <code>+01:00</code>, <code>""</code> for a date without a numeric one. */
  private static String offset(IExpr zone) {
    if (!zone.isReal()) {
      return "";
    }
    int minutes = (int) Math.round(zone.evalf() * 60);
    return minutes == 0 ? "Z"
        : String.format(Locale.ROOT, "%s%02d:%02d", minutes < 0 ? "-" : "+",
            Math.abs(minutes) / 60, Math.abs(minutes) % 60);
  }

  /** The strings and values of an association or a list of rules, or {@link F#NIL}. */
  static @AllowNIL IAST rules(IExpr expr) {
    if (expr.isAssociation()) {
      return ((org.matheclipse.core.interfaces.IAssociation) expr).normal(false);
    }
    return expr.isListOfRules(true) ? (IAST) expr : F.NIL;
  }
}
