package org.matheclipse.core.reflection.system;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.parallel.Isolated;
import org.matheclipse.core.basic.Config;
import org.matheclipse.core.system.ExprEvaluatorTestCase;

/** Roots of polynomials above {@link Config#MAX_POLYNOMIAL_DEGREE} of the tests. */
@Isolated("changes a size limit of the JVM")
public class RootDegreeLimitTest extends ExprEvaluatorTestCase {

  @Test
  public void testSparsePolynomialWithAMultipleRoot() {
    // the bisection can't separate a multiple root: the dense isolation finds the real roots
    int degree = Config.MAX_POLYNOMIAL_DEGREE;
    try {
      Config.MAX_POLYNOMIAL_DEGREE = 400;
      check("Reduce(x^201 - 6*x^101 + 9*x == 0, x, Reals)", //
          "x==0||x==Root(-3+#1^100&,1,0)||x==Root(-3+#1^100&,2,0)");
    } finally {
      Config.MAX_POLYNOMIAL_DEGREE = degree;
    }
  }
}
