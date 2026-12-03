package org.matheclipse.core.convert;

import java.io.IOException;
import java.math.BigInteger;
import java.util.Iterator;
import java.util.Map.Entry;
import java.util.regex.Pattern;
import org.apfloat.Apfloat;
import org.matheclipse.core.expression.ApfloatNum;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.Num;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IComplex;
import org.matheclipse.core.interfaces.IComplexNum;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.IFraction;
import org.matheclipse.core.interfaces.IInteger;
import org.matheclipse.core.interfaces.INumericArray;
import org.matheclipse.core.interfaces.IStringX;
import org.matheclipse.parser.client.Scanner;
import com.fasterxml.jackson.core.JsonGenerationException;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonMappingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.BigIntegerNode;
import com.fasterxml.jackson.databind.node.BooleanNode;
import com.fasterxml.jackson.databind.node.DoubleNode;
import com.fasterxml.jackson.databind.node.LongNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import com.fasterxml.jackson.databind.node.TextNode;
import com.fasterxml.jackson.databind.node.ValueNode;

/** Import and export an expression to and from <code>ExpressionJSON</code> format. */
public class ExpressionJSONConvert {

  /**
   * A real number written as text: digits with a decimal point and an optional exponent, or
   * digits with an exponent.
   */
  private static final Pattern DECIMAL_NUMBER =
      Pattern.compile("-?(?:[0-9]+\\.[0-9]*(?:e-?[0-9]+)?|[0-9]+e-?[0-9]+)");

  /**
   * The text of an arbitrary precision real which is read back with the same precision: the
   * significant digits are padded with zeros to the precision, and the text always has a decimal
   * point, so <code>N(1/4, 30)</code> is written as <code>2.50000000000000000000000000000e-1</code>.
   */
  private static String numberText(Apfloat value) {
    String text = value.toString();
    long precision = value.precision();
    if (value.signum() == 0 || precision == Apfloat.INFINITE) {
      return text;
    }
    int exponentStart = text.indexOf('e');
    String mantissa = exponentStart < 0 ? text : text.substring(0, exponentStart);
    String exponent = exponentStart < 0 ? "" : text.substring(exponentStart);
    long significantDigits = 0;
    for (int i = 0; i < mantissa.length(); i++) {
      char ch = mantissa.charAt(i);
      if (ch >= '1' && ch <= '9' || (ch == '0' && significantDigits > 0)) {
        significantDigits++;
      }
    }
    StringBuilder buf = new StringBuilder(mantissa);
    if (mantissa.indexOf('.') < 0) {
      buf.append('.');
    }
    for (long i = significantDigits; i < precision; i++) {
      buf.append('0');
    }
    return buf.append(exponent).toString();
  }

  public static final ObjectMapper JSON_OBJECT_MAPPER = new ObjectMapper();

  public ExpressionJSONConvert() {}

  /**
   * Export an expression to <code>ExpressionJSON</code> format.
   *
   * @param expr
   * @return
   * @throws IOException
   * @throws JsonGenerationException
   * @throws JsonMappingException
   */
  public static String exportExpressionJSONString(IExpr expr)
      throws IOException, JsonGenerationException, JsonMappingException {
    return exportExpressionJSON(expr).toString();
  }

  /**
   * Export an expression to <code>ExpressionJSON</code> format.
   *
   * @param expr
   * @return
   * @throws IOException
   * @throws JsonGenerationException
   * @throws JsonMappingException
   */
  public static IStringX exportExpressionJSONIStringX(IExpr expr)
      throws IOException, JsonGenerationException, JsonMappingException {
    return F.stringx(exportExpressionJSONString(expr));
  }

  /**
   * Export an expression to <code>ExpressionJSON</code> format.
   *
   * @param expr
   * @return
   * @throws IOException
   * @throws JsonGenerationException
   * @throws JsonMappingException
   */
  public static JsonNode exportExpressionJSON(IExpr expr) {
    // every exact number is a number or a structure of numbers:
    // a front end reads ["List",1,2] as two numbers, and read ["List","1","2"] as two symbols
    if (expr.isTrue()) {
      return BooleanNode.TRUE;
    }
    if (expr.isFalse()) {
      return BooleanNode.FALSE;
    }
    if (expr instanceof IInteger) {
      BigInteger value = ((IInteger) expr).toBigNumerator();
      return value.bitLength() < 64 ? LongNode.valueOf(value.longValue())
          : BigIntegerNode.valueOf(value);
    }
    if (expr instanceof IFraction) {
      IFraction fraction = (IFraction) expr;
      return structure("Rational", exportExpressionJSON(fraction.numerator()),
          exportExpressionJSON(fraction.denominator()));
    }
    if (expr.isComplexNumeric()) {
      IComplexNum complexNum = (IComplexNum) expr;
      return structure("Complex", DoubleNode.valueOf(complexNum.reDoubleValue()),
          DoubleNode.valueOf(complexNum.imDoubleValue()));
    }
    if (expr instanceof IComplex) {
      IComplex complex = (IComplex) expr;
      return structure("Complex", exportExpressionJSON(complex.re()),
          exportExpressionJSON(complex.im()));
    }
    if (expr instanceof Num) {
      return DoubleNode.valueOf(((Num) expr).doubleValue());
    }
    if (expr instanceof ApfloatNum) {
      Apfloat apfloatValue = ((ApfloatNum) expr).apfloatValue();
      if (apfloatValue.precision() > 20L) {
        return TextNode.valueOf(numberText(apfloatValue));
      }
      return DoubleNode.valueOf(apfloatValue.doubleValue());
    }
    if (expr.isString()) {
      return TextNode.valueOf("'" + expr.toString() + "'");
    }
    if (expr instanceof INumericArray) {
      // The display summary is not a symbol. Preserve the data, shape and element type using
      // the same NumericArray[list, type] representation as the language's ExpressionJSON export.
      INumericArray array = (INumericArray) expr;
      return structure("NumericArray", exportExpressionJSON(expr.normal(false)),
          exportExpressionJSON(F.stringx(array.getStringType())));
    }
    if (expr.isASTOrAssociation()) {
      IAST ast = (IAST) expr;
      ArrayNode array = JSON_OBJECT_MAPPER.createArrayNode();
      IExpr head = ast.head();
      array.add(head.isSymbol() ? TextNode.valueOf(head.toString()) : exportExpressionJSON(head));
      for (int i = 1; i < ast.size(); i++) {
        array.add(exportExpressionJSON(ast.getRule(i)));
      }
      return array;
    }
    if (expr instanceof org.matheclipse.core.interfaces.IDataExpr && expr.head() == S.Image) {
      // an image object goes out as Image[data, "type", options], whose pixels a front end can
      // read; its string form is only a summary, and the WLJS notebook drew nothing for it
      IAST normal = ((org.matheclipse.core.interfaces.IDataExpr<?>) expr).normal(true);
      if (normal.isPresent() && normal.isAST(S.Image)) {
        return exportExpressionJSON(normal);
      }
    }
    return TextNode.valueOf(expr.toString());
  }

  /** <code>[head, parts...]</code>: a compound number such as a rational or a complex number. */
  private static ArrayNode structure(String head, JsonNode... parts) {
    ArrayNode array = JSON_OBJECT_MAPPER.createArrayNode();
    array.add(head);
    for (JsonNode part : parts) {
      array.add(part);
    }
    return array;
  }

  // private static JsonNode exportGraphics3DJSON(IExpr data3D) {
  // if (data3D.isList()) {
  // IAST list = (IAST) data3D;
  // ArrayNode temp = JSON_OBJECT_MAPPER.createArrayNode();
  // for (int i = 1; i < list.size(); i++) {
  // IExpr arg = list.getAST(i);
  // if (arg.isAST()) {
  // IAST ast = (IAST) arg;
  // if (ast.isBuiltInFunction()) {
  // StringBuilder buf = new StringBuilder();
  // IBuiltInSymbol symbol = (IBuiltInSymbol) ast.head();
  // IEvaluator evaluator = symbol.getEvaluator();
  // if (evaluator instanceof IGraphics3D) {
  // // JsonNode n = ((IGraphics3D) evaluator).graphics3D(buf, (IAST) ast);
  // // temp.add(n);
  // }
  // }
  // }
  // }
  // return temp;
  // }
  // ArrayNode temp = JSON_OBJECT_MAPPER.createArrayNode();
  // temp.add(temp.toString());
  // return temp;
  // }

  public static IExpr importExpressionJSONRecursive(JsonNode node) {
    if (node instanceof ArrayNode) {
      ArrayNode arrayNode = (ArrayNode) node;
      Iterator<JsonNode> iter = arrayNode.elements();
      IASTAppendable ast;
      if (iter.hasNext()) {
        JsonNode next = iter.next();
        IExpr temp = importExpressionJSONRecursive(next);
        if (temp.isPresent()) {
          ast = F.ast(temp, arrayNode.size() - 1);
          while (iter.hasNext()) {
            next = iter.next();
            temp = importExpressionJSONRecursive(next);
            if (temp.isPresent()) {
              ast.append(temp);
            }
          }
          return ast;
        }
      }
      return F.NIL;
    } else if (node instanceof ObjectNode) {
      IASTAppendable list = F.ListAlloc();
      ObjectNode objectNode = (ObjectNode) node;
      Iterator<Entry<String, JsonNode>> iter = objectNode.properties().iterator();
      while (iter.hasNext()) {
        Entry<String, JsonNode> next = iter.next();
        IExpr temp = importExpressionJSONRecursive(next.getValue());
        if (temp.isPresent()) {
          list.append(F.Rule(F.$str(next.getKey()), temp));
        }
      }
      return list;
    } else if (node instanceof ValueNode) {
      ValueNode valueNode = (ValueNode) node;
      IExpr value = JSONConvert.importJSONValue(valueNode);
      if (value.isPresent()) {
        return value;
      }
      if (valueNode instanceof TextNode) {
        String symbolName = valueNode.textValue();
        if (symbolName.length() > 1 && symbolName.charAt(0) == '\''
            && symbolName.charAt(symbolName.length() - 1) == '\'') {
          return F.$str(symbolName.substring(1, symbolName.length() - 1));
        }
        if (symbolName.matches("-?[0-9]+")) {
          // an integer written as a string, which is how this converter used to export one
          return F.ZZ(new BigInteger(symbolName));
        }
        if (DECIMAL_NUMBER.matcher(symbolName).matches()) {
          // an arbitrary precision real with all its digits, as numberText() writes it
          return F.num(new Apfloat(symbolName));
        }
        if (Scanner.isIdentifier(symbolName)) {
          return F.symbol(symbolName);
        }
        return F.$str(symbolName);
      }
      return F.$str(valueNode.toString());
    }
    return F.NIL;
  }

  /**
   * Convert the JSON String into a Symja expression.
   * 
   * @param jsonStr
   * @return
   * @throws JsonMappingException
   * @throws JsonProcessingException
   */
  public static IExpr importExpressionJSON(String jsonStr)
      throws JsonMappingException, JsonProcessingException {
    JsonNode node = JSON_OBJECT_MAPPER.readTree(jsonStr);
    return importExpressionJSONRecursive(node);
  }
}
