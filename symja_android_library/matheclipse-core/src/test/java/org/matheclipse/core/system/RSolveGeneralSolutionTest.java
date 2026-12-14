package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** General solutions of linear recurrences have as many free constants as their order. */
public class RSolveGeneralSolutionTest extends ExprEvaluatorTestCase {

  @Test
  public void testFirstOrderProductLowerLimit() {
    // the values: the particular solution 2 and the homogeneous part 2*C(1)/(n*(n-1))
    check("Table(Evaluate(b(n)/.First(RSolve(n*b(n)==(n-2)*b(n-1)+4,b(n),n))),{n,3,5})", //
        "{2+C(1)/3,2+C(1)/6,2+C(1)/10}");
  }

  @Test
  public void testSecondOrderTiedConstants() {
    check("RSolve((n+2)*a(n+2)-(2*n+5)*a(n+1)+(n+3)*a(n)==0,a(n),n)", //
        "{{a(n)->C(1)-2/3*C(2)+1/2*n*C(2)+1/6*n^2*C(2)}}");
  }
}
