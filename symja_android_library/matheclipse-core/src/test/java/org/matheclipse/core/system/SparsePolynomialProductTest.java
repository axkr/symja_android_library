package org.matheclipse.core.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertTimeoutPreemptively;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.time.Duration;
import java.util.Random;
import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.SparsePolynomialProduct;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;

/**
 * <code>Expand</code> of a product of two sums of monomials, which
 * {@link org.matheclipse.core.eval.SparsePolynomialProduct} multiplies on packed exponent vectors.
 * Every result must equal the term by term product.
 */
public class SparsePolynomialProductTest extends ExprEvaluatorTestCase {

  /** The result of <code>Expand(input)</code> with the heap product on or off. */
  private String expand(String input, boolean heap) {
    boolean saved = Config.EXPAND_HEAP_PRODUCT;
    try {
      Config.EXPAND_HEAP_PRODUCT = heap;
      return evaluator.eval("Expand(" + input + ")").toString();
    } finally {
      Config.EXPAND_HEAP_PRODUCT = saved;
    }
  }

  private void checkSameAsTermByTerm(String input) {
    assertEquals(expand(input, false), expand(input, true), input);
  }

  /** A sum of <code>terms</code> random monomials in <code>variables</code>. */
  private static String randomPolynomial(Random random, String[] variables, int terms,
      int maxExponent, boolean fractions) {
    StringBuilder buf = new StringBuilder();
    for (int t = 0; t < terms; t++) {
      int numerator = random.nextInt(41) - 20;
      if (numerator == 0) {
        numerator = 1;
      }
      buf.append(t == 0 ? "" : "+").append('(').append(numerator);
      if (fractions && random.nextBoolean()) {
        buf.append('/').append(1 + random.nextInt(12));
      }
      buf.append(')');
      for (String v : variables) {
        int e = random.nextInt(maxExponent + 1);
        if (e > 0) {
          buf.append('*').append(v).append('^').append(e);
        }
      }
    }
    return buf.toString();
  }

  @Test
  public void testRandomProducts() {
    Random random = new Random(20261204L);
    String[][] variableSets = {{"x"}, {"x", "y"}, {"a", "b", "c"}, {"x", "y", "z", "t", "u"}};
    for (int k = 0; k < 60; k++) {
      String[] variables = variableSets[k % variableSets.length];
      int maxExponent = 1 + random.nextInt(k % 3 == 0 ? 40 : 6);
      String f = randomPolynomial(random, variables, 4 + random.nextInt(14), maxExponent, k % 2 == 0);
      String g = randomPolynomial(random, variables, 4 + random.nextInt(14), maxExponent, k % 5 == 0);
      checkSameAsTermByTerm("(" + f + ")*(" + g + ")");
    }
  }

  @Test
  public void testExponentPacking() {
    // the degrees of the product fill 7, 8 and 11 bits
    checkSameAsTermByTerm("(x^63+x^31*y+y^62+1+x+y+x*y+x^2)*(x^64+y+x+1+y^2+x^3*y)");
    checkSameAsTermByTerm("(x^127+y^127+x+y+1+x*y)*(x^128+y^128+x^2+y^2+3+x^5)");
    checkSameAsTermByTerm("(x^1023+x^512+x^3+x+1)*(x^1025+x^511+x^4+x^2+7)");
    // nine variables of degree 64 fill 63 bits, ten don't fit and are multiplied term by term
    checkSameAsTermByTerm("(a^63+b+c+d+e+f+g+h+i+1)*(a+b^64+c+d+e+f+g+h+i+2)");
    checkSameAsTermByTerm("(a^63+b+c+d+e+f+g+h+i+j+1)*(a+b^64+c+d+e+f+g+h+i+j+2)");
  }

  @Test
  public void testCancellingTerms() {
    check("Expand((1+x+x^2+x^3+x^4+x^5+x^6+x^7)*(x-1))", //
        "-1+x^8");
    // (1-x+x^2-x^3)*(1+x^4)*(x+1) is 1-x^8
    check("Expand((1+x+x^2+x^3+x^4+x^5+x^6+x^7)*(1-x+x^2-x^3)*(1+x^4)*(x+1))", //
        "1+x+x^2+x^3+x^4+x^5+x^6+x^7-x^8-x^9-x^10-x^11-x^12-x^13-x^14-x^15");
    // (1-x)*(1+x^8)*(1+x+...+x^7) is 1-x^16
    check("Expand((1+x+x^2+x^3+x^4+x^5+x^6+x^7)*(1-x+x^8-x^9))", //
        "1-x^16");
    // (x+y)^3*(x-y)^2 with mixed terms in z
    checkSameAsTermByTerm("(x^3+3*x^2*y+3*x*y^2+y^3+z+z^2)*(x^2-2*x*y+y^2-z-1/2)");
  }

  @Test
  public void testNotMonomials() {
    // machine numbers, constants, other heads and negative exponents keep the term by term product
    checkSameAsTermByTerm("(1.5+x+y+x*y+x^2)*(2+x+y+x^2*y+y^3)");
    checkSameAsTermByTerm("(Pi+x+y+x*y+x^2)*(2+x+y+x^2*y+y^3)");
    checkSameAsTermByTerm("(Sin(x)+x+y+x*y+x^2)*(2+x+y+x^2*y+y^3)");
    checkSameAsTermByTerm("(1/x+x+y+x*y+x^2)*(2+x+y+x^2*y+y^3)");
    checkSameAsTermByTerm("(I+x+y+x*y+x^2)*(2+x+y+x^2*y+y^3)");
  }

  @Test
  public void testRandomPowers() {
    Random random = new Random(20261210L);
    String[][] variableSets = {{"x"}, {"x", "y"}, {"a", "b", "c"}, {"x", "y", "z", "t", "u"}};
    for (int k = 0; k < 60; k++) {
      String[] variables = variableSets[k % variableSets.length];
      int maxExponent = 1 + random.nextInt(k % 3 == 0 ? 20 : 4);
      String f = randomPolynomial(random, variables, 2 + random.nextInt(5), maxExponent, k % 2 == 0);
      int exponent = 2 + random.nextInt(6);
      checkSameAsTermByTerm("(" + f + ")^" + exponent);
    }
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testPowers() {
    // 20!/(7!*5!*8!)
    check("Coefficient(Expand((1+x+y)^20), x^7*y^5)", //
        "99768240");
    // a dense univariate power is multiplied out factor by factor
    check("Length(Expand((1+x+x^2+x^3+x^4+x^5+x^6+x^7+x^8+x^9)^10))", //
        "91");
    checkSameAsTermByTerm("(1+x+x^2+x^3+x^4+x^5+x^6+x^7+x^8+x^9)^6");
    checkSameAsTermByTerm("(1+2*x+3*x^2-x^3/2)^10");
    checkSameAsTermByTerm("(x-1)^20");
    checkSameAsTermByTerm("(x^2-y^2+x*y)^9");
    // sparse: every term of the multinomial theorem is a different monomial
    checkSameAsTermByTerm("(1+x+y+z+t)^6");
    checkSameAsTermByTerm("(a-b+2*c-d/3+e+f)^4");
    // the degrees of the power fill 15 bits
    checkSameAsTermByTerm("(x^1000+x*y+y^3+1)^30");
    // ten variables of degree 60 fill 6 bits each, 60 bits; degree 64 needs 7 bits, 70 don't fit
    // and the power is expanded term by term
    checkSameAsTermByTerm("(a^15+b+c+d+e+f+g+h+i+j)^4");
    checkSameAsTermByTerm("(a^16+b+c+d+e+f+g+h+i+j)^4");
  }

  @Test
  public void testPowersNotMonomials() {
    checkSameAsTermByTerm("(1.5+x+y)^8");
    checkSameAsTermByTerm("(Pi+x+y)^8");
    checkSameAsTermByTerm("(I+x+y)^8");
    checkSameAsTermByTerm("(1/x+x+y)^8");
    checkSameAsTermByTerm("(Sin(x)+x+y)^8");
    // the rule for m^2 applies to the terms of the power
    check("m /: m^2 = 5", //
        "5");
    checkSameAsTermByTerm("(m+1+y+z)^4");
  }

  /** The result of <code>input</code> with the heap product on or off. */
  private String eval(String input, boolean heap) {
    boolean saved = Config.EXPAND_HEAP_PRODUCT;
    try {
      Config.EXPAND_HEAP_PRODUCT = heap;
      return evaluator.eval(input).toString();
    } finally {
      Config.EXPAND_HEAP_PRODUCT = saved;
    }
  }

  @Test
  public void testStampedResultMeetsPowerRule() {
    // the result is stamped as evaluated only if no rule of Power, Times or Plus can apply to it
    try {
      evaluator.eval("Unprotect(Power); Power(w,3)=powerrule");
      String input = "Expand((1+w+v+u)^4)";
      String expected = eval(input, false);
      assertTrue(expected.contains("powerrule"), expected);
      assertEquals(expected, eval(input, true));
      String product = "Expand((1+w+v+u+w*u)*(1+w^2+v+u^2+w*v))";
      assertEquals(eval(product, false), eval(product, true));
    } finally {
      evaluator.eval("Power(w,3)=.; Protect(Power)");
    }
    assertEquals("{}", evaluator.eval("Select(DownValues(Power), !FreeQ(#, w)&)").toString());
  }

  @Test
  public void testStampedResultMeetsTimesRule() {
    // no rule of Power: only the rule of Times keeps the result from being stamped
    try {
      evaluator.eval("Unprotect(Times); Times(6,v,w)=timesrule");
      String input = "Expand((1+w+v+u)^3)";
      String expected = eval(input, false);
      assertTrue(expected.contains("timesrule"), expected);
      assertEquals(expected, eval(input, true));
    } finally {
      evaluator.eval("Times(6,v,w)=.; Protect(Times)");
    }
    assertEquals("{}", evaluator.eval("DownValues(Times)").toString());
  }

  @Test
  public void testStampedResultMeetsPlusRule() {
    // no rule of Power or Times: only the rule of Plus keeps the result from being stamped
    try {
      evaluator.eval("Unprotect(Plus); Plus(v^3,w^3,rest___):=plusrule+rest");
      String input = "Expand((1+w+v+u)^3)";
      String expected = eval(input, false);
      assertTrue(expected.contains("plusrule"), expected);
      assertEquals(expected, eval(input, true));
    } finally {
      evaluator.eval("Plus(v^3,w^3,rest___)=.; Protect(Plus)");
    }
    assertEquals("{}", evaluator.eval("DownValues(Plus)").toString());
  }

  @Test
  public void testPowerSizeLimits() {
    // more than Integer.MAX_VALUE steps both ways: the term by term expansion gives up at once
    String huge = "Expand(Sum(x^i,{i,0,199})^100000)";
    String expected = eval(huge, false);
    assertTimeoutPreemptively(Duration.ofSeconds(10), () -> assertEquals(expected, eval(huge, true)));
    int maxASTSize = Config.MAX_AST_SIZE;
    try {
      // 27001 terms: an intermediate power exceeds the limit long before the last multiplication
      Config.MAX_AST_SIZE = 1000;
      String dense = "Expand(Sum(x^i,{i,0,9})^3000)";
      String limited = eval(dense, false);
      assertTimeoutPreemptively(Duration.ofSeconds(10),
          () -> assertEquals(limited, eval(dense, true)));
      // 181 terms fit, although the multinomial theorem has 10015005 of them
      check("Length(Expand(Sum(x^i,{i,0,9})^20))", //
          "181");
    } finally {
      Config.MAX_AST_SIZE = maxASTSize;
    }
  }

  @Test
  public void testNoStampInNumericMode() {
    // numeric mode turns the rational coefficients into numbers, so the result isn't a fixed point
    EvalEngine engine = evaluator.getEvalEngine();
    IAST plus = (IAST) evaluator.eval("1/3+x+y+z");
    boolean numericMode = engine.isNumericMode();
    try {
      engine.setNumericMode(true);
      IExpr numeric = SparsePolynomialProduct.power(plus, 4, engine);
      assertTrue(numeric.isPlus(), numeric.toString());
      assertEquals(0L, ((IAST) numeric).getEvalEpoch());
      engine.setNumericMode(false);
      IExpr symbolic = SparsePolynomialProduct.power(plus, 4, engine);
      assertTrue(symbolic.isPlus(), symbolic.toString());
      assertNotEquals(0L, ((IAST) symbolic).getEvalEpoch());
    } finally {
      engine.setNumericMode(numericMode);
    }
  }

  @Test
  public void testSymbolWithDefinitions() {
    // the rule for m^2 applies to the product: 4+2*m*(y+y^2+y^3)+(y+y^2+y^3)^2
    check("m /: m^2 = 5; Expand((m+1+y+y^2+y^3)*(m-1+y+y^2+y^3))", //
        "4+2*m*y+y^2+2*m*y^2+2*y^3+2*m*y^3+3*y^4+2*y^5+y^6");
  }
}
