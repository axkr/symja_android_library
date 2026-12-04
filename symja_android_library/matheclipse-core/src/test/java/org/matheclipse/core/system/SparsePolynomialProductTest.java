package org.matheclipse.core.system;

import static org.junit.jupiter.api.Assertions.assertEquals;
import java.util.Random;
import org.junit.jupiter.api.Test;
import org.matheclipse.core.basic.Config;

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
  public void testSymbolWithDefinitions() {
    // the rule for m^2 applies to the product: 4+2*m*(y+y^2+y^3)+(y+y^2+y^3)^2
    check("m /: m^2 = 5; Expand((m+1+y+y^2+y^3)*(m-1+y+y^2+y^3))", //
        "4+2*m*y+y^2+2*m*y^2+2*y^3+2*m*y^3+3*y^4+2*y^5+y^6");
  }
}
