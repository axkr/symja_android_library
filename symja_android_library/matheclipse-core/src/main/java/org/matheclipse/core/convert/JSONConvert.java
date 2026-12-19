package org.matheclipse.core.convert;

import java.util.Iterator;
import java.util.Map.Entry;
import java.util.function.Consumer;
import org.apfloat.Apfloat;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IAssociation;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IFraction;
import org.matheclipse.core.interfaces.INum;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.BigIntegerNode;
import com.fasterxml.jackson.databind.node.BooleanNode;
import com.fasterxml.jackson.databind.node.DecimalNode;
import com.fasterxml.jackson.databind.node.DoubleNode;
import com.fasterxml.jackson.databind.node.FloatNode;
import com.fasterxml.jackson.databind.node.IntNode;
import com.fasterxml.jackson.databind.node.LongNode;
import com.fasterxml.jackson.databind.node.NullNode;
import com.fasterxml.jackson.databind.node.NumericNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.node.ShortNode;
import com.fasterxml.jackson.databind.node.TextNode;
import com.fasterxml.jackson.databind.node.ValueNode;

/** Import and export an expression to and from <code>JSON</code> format. */
public class JSONConvert {

  public static final ObjectMapper JSON_OBJECT_MAPPER = new ObjectMapper();

  public JSONConvert() {}

  /** Convert each field of a JSON object to a rule <code>"key" -> value</code>. */
  private static void importJSONFields(ObjectNode objectNode, boolean rawJSON,
      Consumer<IExpr> rules) {
    for (Entry<String, JsonNode> next : objectNode.properties()) {
      IExpr temp = importJSONRecursive(next.getValue(), rawJSON);
      if (temp.isPresent()) {
        rules.accept(F.Rule(F.$str(next.getKey()), temp));
      }
    }
  }

  public static IExpr importJSONRecursive(JsonNode node, boolean rawJSON) {
    if (node instanceof ArrayNode) {
      ArrayNode arrayNode = (ArrayNode) node;
      Iterator<JsonNode> iter = arrayNode.elements();
      IASTAppendable list = F.ListAlloc(arrayNode.size());
      while (iter.hasNext()) {
        JsonNode next = iter.next();
        IExpr temp = importJSONRecursive(next, rawJSON);
        if (temp.isPresent()) {
          list.append(temp);
        }
      }
      return list;
    } else if (node instanceof ObjectNode) {
      if (rawJSON) {
        // identify JSON objects as associations of rules
        IAssociation assoc = F.assoc();
        importJSONFields((ObjectNode) node, rawJSON, assoc::appendRule);
        return assoc;
      }
      // identify JSON objects as list of rules
      IASTAppendable list = F.ListAlloc();
      importJSONFields((ObjectNode) node, rawJSON, list::append);
      return list;
    } else if (node instanceof ValueNode) {
      ValueNode valueNode = (ValueNode) node;
      IExpr value = importJSONValue(valueNode);
      if (value.isPresent()) {
        return value;
      }
      if (valueNode instanceof TextNode) {
        return F.$str(valueNode.textValue());
      }
      return F.$str(valueNode.toString());
    }
    return F.NIL;
  }

  /**
   * Convert the JSON String into a Symja expression.
   * 
   * @param jsonStr
   * @param rawJSON TODO
   * @return
   * @throws JsonMappingException
   * @throws JsonProcessingException
   */
  /**
   * Write an expression as JSON.
   *
   * <p>
   * An association becomes an object, a list an array, and <code>True</code>/<code>False</code>/
   * <code>Null</code> the JSON literals; anything else that is not a number or a string is written
   * as its input form, which is the only faithful thing to do with it.
   *
   * @param rawJSON <code>true</code> for the "RawJSON" shape, which is the same text - the
   *        difference between the two formats is how they are read back, not how they are written
   */
  public static String exportJSON(IExpr expr, boolean rawJSON) {
    StringBuilder buffer = new StringBuilder();
    writeJSON(expr, buffer);
    return buffer.toString();
  }

  private static void writeJSON(IExpr expr, StringBuilder buffer) {
    if (expr.isAssociation()) {
      IAssociation association = (IAssociation) expr;
      IAST rules = association.normal(false);
      buffer.append('{');
      for (int i = 1; i < rules.size(); i++) {
        if (i > 1) {
          buffer.append(',');
        }
        IExpr rule = rules.get(i);
        writeString(rule.first().toString(), buffer);
        buffer.append(':');
        writeJSON(rule.second(), buffer);
      }
      buffer.append('}');
      return;
    }
    if (expr.isList()) {
      IAST list = (IAST) expr;
      if (list.argSize() > 0 && list.forAll(x -> x.isRuleAST())) {
        // a list of rules is an object too, the way Import reads one back
        buffer.append('{');
        for (int i = 1; i < list.size(); i++) {
          if (i > 1) {
            buffer.append(',');
          }
          writeString(list.get(i).first().toString(), buffer);
          buffer.append(':');
          writeJSON(list.get(i).second(), buffer);
        }
        buffer.append('}');
        return;
      }
      buffer.append('[');
      for (int i = 1; i < list.size(); i++) {
        if (i > 1) {
          buffer.append(',');
        }
        writeJSON(list.get(i), buffer);
      }
      buffer.append(']');
      return;
    }
    if (expr.isString()) {
      writeString(expr.toString(), buffer);
      return;
    }
    if (expr.isTrue()) {
      buffer.append("true");
      return;
    }
    if (expr.isFalse()) {
      buffer.append("false");
      return;
    }
    if (expr == S.Null || expr.isAST(S.Missing)) {
      buffer.append("null");
      return;
    }
    if ((expr.isMachineNumber() && expr.isReal()) || expr.isFraction()) {
      // the shortest decimal which reads back as the same double, not the 6 digits of the
      // output form; a fraction, which JSON has no notation for, as a machine real
      double value = expr.evalf();
      if (expr.isFraction() && (!Double.isFinite(value) || value == 0.0)) {
        // beyond the range of a double: 17 digits with a decimal exponent
        IFraction fraction = (IFraction) expr;
        Apfloat quotient = new Apfloat(fraction.toBigNumerator(), 17)
            .divide(new Apfloat(fraction.toBigDenominator(), 17));
        buffer.append(quotient.toString(false));
        return;
      }
      buffer.append(Double.toString(value).replace('E', 'e'));
      return;
    }
    if (expr instanceof INum) {
      // an arbitrary precision real with all the digits of its precision: 2.5`30 is written with
      // 30 digits, the trailing zeros included
      Apfloat value = ((INum) expr).apfloatValue();
      String digits = value.toString(true);
      long significant = digits.replaceFirst("^-?[0.]*", "").replace(".", "").length();
      if (value.signum() != 0 && value.precision() != Apfloat.INFINITE
          && significant < value.precision() && significant > 0) {
        StringBuilder padded = new StringBuilder(digits);
        if (digits.indexOf('.') < 0) {
          padded.append('.');
        }
        for (long i = significant; i < value.precision(); i++) {
          padded.append('0');
        }
        digits = padded.toString();
      }
      buffer.append(digits);
      return;
    }
    if (expr.isNumber() && expr.isReal()) {
      buffer.append(expr.toString());
      return;
    }
    writeString(expr.toString(), buffer);
  }

  private static void writeString(String value, StringBuilder buffer) {
    buffer.append('"');
    for (int i = 0; i < value.length(); i++) {
      char ch = value.charAt(i);
      switch (ch) {
        case '"':
          buffer.append("\\\"");
          break;
        case '\\':
          buffer.append("\\\\");
          break;
        case '\n':
          buffer.append("\\n");
          break;
        case '\r':
          buffer.append("\\r");
          break;
        case '\t':
          buffer.append("\\t");
          break;
        case '\b':
          buffer.append("\\b");
          break;
        case '\f':
          buffer.append("\\f");
          break;
        default:
          if (ch < 0x20 || ch == 0x7F) {
            buffer.append(String.format("\\u%04x", (int) ch));
          } else {
            buffer.append(ch);
          }
      }
    }
    buffer.append('"');
  }

  public static IExpr importJSON(String jsonStr, boolean rawJSON)
      throws JsonMappingException, JsonProcessingException {
    JsonNode node = JSON_OBJECT_MAPPER.readTree(jsonStr);
    return importJSONRecursive(node, rawJSON);
  }

  /**
   * Convert a JSON number, <code>true</code>, <code>false</code> or <code>null</code>.
   *
   * @param valueNode the JSON value
   * @return <code>F.NIL</code> for a text or any other value
   */
  static IExpr importJSONValue(ValueNode valueNode) {
    if (valueNode instanceof NumericNode) {
      if (valueNode instanceof DoubleNode || valueNode instanceof FloatNode) {
        return F.num(valueNode.doubleValue());
      } else if (valueNode instanceof IntNode || valueNode instanceof ShortNode) {
        return F.ZZ(valueNode.intValue());
      } else if (valueNode instanceof LongNode) {
        return F.ZZ(valueNode.longValue());
      } else if (valueNode instanceof BigIntegerNode) {
        return F.ZZ(valueNode.bigIntegerValue());
      } else if (valueNode instanceof DecimalNode) {
        return F.num(new Apfloat(valueNode.decimalValue()));
      }
    }
    if (valueNode instanceof BooleanNode) {
      return valueNode.booleanValue() ? S.True : S.False;
    } else if (valueNode instanceof NullNode) {
      return S.Null;
    }
    return F.NIL;
  }
}
