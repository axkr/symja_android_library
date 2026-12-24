package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** The exponential of a numeric matrix with a symbolic factor. */
public class MatrixExpFactorTest extends ExprEvaluatorTestCase {

  @Test
  public void testCommonFactor() {
    check("MatrixExp(t*{{1,2},{2,1}})", //
        "{{1/2*(E^(-t)+E^(3*t)),(-1+E^(4*t))/(2*E^t)},\n {(-1+E^(4*t))/(2*E^t),1/2*(E^(-t)+E^(3*t))}}");
    check("MatrixExp(t*{{0,1},{-1,0}})", //
        "{{Cos(t),Sin(t)},{-Sin(t),Cos(t)}}");
    check("Simplify(MatrixExp(-t*{{2,1},{0,2}}))", //
        "{{E^(-2*t),-t/E^(2*t)},{0,E^(-2*t)}}");
  }
}
