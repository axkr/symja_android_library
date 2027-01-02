package org.matheclipse.core.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.matheclipse.core.expression.F.CI;
import static org.matheclipse.core.expression.F.CInfinity;
import static org.matheclipse.core.expression.F.Sinc;
import static org.matheclipse.core.expression.F.Times;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Isolated;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.EvalUtilities;
import org.matheclipse.core.eval.util.SourceCodeProperties;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.parser.client.ParserConfig;

/** */
@Isolated("changes the parser settings of the JVM")
public class JavaFormTestCase extends ExprEvaluatorTestCase {

  @Test
  public void testJavaForm001() {
    // don't distinguish between lower- and uppercase identifiers
    ParserConfig.PARSER_USE_LOWERCASE_SYMBOLS = true;
    EvalUtilities util = new EvalUtilities(false, true);

    IAST function = Sinc(Times(CI, CInfinity));

    IExpr result = EvalEngine.get().evalHoldPattern(function);
    assertEquals("Sinc(CIInfinity)", result.internalFormString(true, -1).toString());

    result = util.evaluate(function);
    assertEquals("oo", result.internalFormString(true, -1).toString());
  }

  private static final SourceCodeProperties SYMBOL_FACTORY_PROPERTIES =
      SourceCodeProperties.of(true, false, SourceCodeProperties.Prefix.CLASS_NAME, false);
  private static final SourceCodeProperties SYMBOL_FACTORY_PROPERTIES_FULL_NAMES =
      SourceCodeProperties.of(true, false, SourceCodeProperties.Prefix.FULLY_QUALIFIED_CLASS_NAME,
          false);

  @Test
  public void testJavaForm002() {
    // don't distinguish between lower- and uppercase identifiers
    ParserConfig.PARSER_USE_LOWERCASE_SYMBOLS = true;
    EvalUtilities util = new EvalUtilities(false, true);

    IAST function = Sinc(Times(CI, CInfinity));

    IExpr result = EvalEngine.get().evalHoldPattern(function);
    assertEquals("F.Sinc(F.CIInfinity)",
        result.internalJavaString(SYMBOL_FACTORY_PROPERTIES, -1, x -> null).toString());

    result = util.evaluate(function);
    assertEquals("F.oo",
        result.internalJavaString(SYMBOL_FACTORY_PROPERTIES, -1, x -> null).toString());
  }

  @Test
  public void testJavaFormPower001() {
    // don't distinguish between lower- and uppercase identifiers
    ParserConfig.PARSER_USE_LOWERCASE_SYMBOLS = true;
    EvalUtilities util = new EvalUtilities(false, true);

    IAST function = F.Power(F.CN1, F.ZZ(17));

    IExpr result = EvalEngine.get().evalHoldPattern(function);
    assertEquals("F.Power(-1,F.ZZ(17L))",
        result.internalJavaString(SYMBOL_FACTORY_PROPERTIES, -1, x -> null).toString());

    result = util.evaluate(function);
    assertEquals("F.CN1",
        result.internalJavaString(SYMBOL_FACTORY_PROPERTIES, -1, x -> null).toString());
  }

  @Test
  public void testJavaForm002_fullyQualifiedName() {
    // don't distinguish between lower- and uppercase identifiers
    ParserConfig.PARSER_USE_LOWERCASE_SYMBOLS = true;
    EvalUtilities util = new EvalUtilities(false, true);
    IAST function = Sinc(Times(CI, CInfinity));

    IExpr result = EvalEngine.get().evalHoldPattern(function);
    assertEquals(
        "org.matheclipse.core.expression.F.Sinc(org.matheclipse.core.expression.F.CIInfinity)",
        result.internalJavaString(SYMBOL_FACTORY_PROPERTIES_FULL_NAMES, -1, x -> null).toString());

    result = util.evaluate(function);
    assertEquals("org.matheclipse.core.expression.F.oo",
        result.internalJavaString(SYMBOL_FACTORY_PROPERTIES_FULL_NAMES, -1, x -> null).toString());
  }

  private static final SourceCodeProperties NO_SYMBOL_FACTORY_PROPERTIES =
      SourceCodeProperties.of(false, false, SourceCodeProperties.Prefix.CLASS_NAME, false);
  private static final SourceCodeProperties NO_SYMBOL_FACTORY_PROPERTIES_FULL_NAMES =
      SourceCodeProperties.of(false, false, SourceCodeProperties.Prefix.FULLY_QUALIFIED_CLASS_NAME,
          false);

  @Test
  public void testJavaFormQuantity_unitKG() {
    IExpr quantity = F.Quantity(F.ZZ(43L), F.stringx("Kilograms"));
    assertEquals("F.Quantity(F.ZZ(43L),F.$str(\"Kilograms\"))",
        quantity.internalJavaString(NO_SYMBOL_FACTORY_PROPERTIES, -1, x -> null).toString());
  }

  @Test
  public void testJavaFormQuantity_unitKGAndFullyQualifiedName() {
    IExpr quantity =
        org.matheclipse.core.expression.F.Quantity(org.matheclipse.core.expression.F.ZZ(43L),
            org.matheclipse.core.expression.F.stringx("Kilograms"));
    assertEquals(
        "org.matheclipse.core.expression.F.Quantity(org.matheclipse.core.expression.F.ZZ(43L),org.matheclipse.core.expression.F.$str(\"Kilograms\"))",
        quantity.internalJavaString(NO_SYMBOL_FACTORY_PROPERTIES_FULL_NAMES, -1, x -> null)
            .toString());
  }

  @Test
  public void testJavaFormQuantity_unitOne() {
    IExpr quantity = F.Quantity(F.ZZ(43L), F.stringx("PureUnities"));
    assertEquals("F.Quantity(F.ZZ(43L),F.$str(\"PureUnities\"))",
        quantity.internalJavaString(NO_SYMBOL_FACTORY_PROPERTIES, -1, x -> null).toString());
  }

  @Test
  public void testJavaFormQuantity_unitOneAndFullyQualifiedName() {
    IExpr quantity =
        org.matheclipse.core.expression.F.Quantity(org.matheclipse.core.expression.F.ZZ(43L),
            org.matheclipse.core.expression.F.stringx("PureUnities"));
    assertEquals(
        "org.matheclipse.core.expression.F.Quantity(org.matheclipse.core.expression.F.ZZ(43L),org.matheclipse.core.expression.F.$str(\"PureUnities\"))",
        quantity.internalJavaString(NO_SYMBOL_FACTORY_PROPERTIES_FULL_NAMES, -1, x -> null)
            .toString());
  }

  @Test
  public void testJavaFormBigFraction_tooLargeForLong() {
    IExpr quantity =
        F.QQ(F.ZZ("43000000000000000000000000000000000000000000000000000000", 10), F.ZZ(3));
    assertEquals(
        "F.QQ(F.ZZ(\"43000000000000000000000000000000000000000000000000000000\", 10),F.C3)",
        quantity.internalJavaString(NO_SYMBOL_FACTORY_PROPERTIES, -1, x -> null).toString());

    IExpr quantity2 =
        F.QQ(F.ZZ("43000000000000000000000000000000000000000000000000000000", 10), F.ZZ(27));
    assertEquals(
        "F.QQ(F.ZZ(\"43000000000000000000000000000000000000000000000000000000\", 10),F.ZZ(27))",
        quantity2.internalJavaString(NO_SYMBOL_FACTORY_PROPERTIES, -1, null).toString());

  }

  /**
   * A string is written into Java source as a string literal, so what would end or alter a literal
   * - a quote, a backslash, a line break - has to be escaped.
   */
  @org.junit.jupiter.api.Test
  public void testStringLiteralIsEscaped() {
    org.matheclipse.core.interfaces.IExpr text =
        org.matheclipse.core.expression.F.stringx("say \"hi\" \\ there\nnext");
    String source = text.internalJavaString(
        org.matheclipse.core.eval.util.SourceCodeProperties.JAVA_FORM_PROPERTIES,
        -1, x -> null).toString();
    org.junit.jupiter.api.Assertions.assertTrue(
        source.endsWith("$str(\"say \\\"hi\\\" \\\\ there\\nnext\")"), source);
    org.junit.jupiter.api.Assertions.assertTrue(
        text.internalFormString(true, -1).toString().contains("say \\\"hi\\\""));
  }
}
