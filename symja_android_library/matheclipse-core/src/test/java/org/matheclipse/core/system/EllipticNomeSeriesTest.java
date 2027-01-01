package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** Values, series and derivatives of the elliptic nome and its inverse. */
public class EllipticNomeSeriesTest extends ExprEvaluatorTestCase {

  @Test
  public void testSpecialValues() {
    check("EllipticNomeQ({0,1,1/2,-1})", //
        "{0,1,E^(-Pi),-1/E^Pi}");
  }

  @Test
  public void testSeriesOfNome() {
    check("Series(EllipticNomeQ(3*x^2),{x,0,5})", //
        "3/16*x^2+9/32*x^4+O(x)^6");
    check("Limit(EllipticNomeQ(x)/x,x->0)", //
        "1/16");
  }

  @Test
  public void testTimeLimitOfSeries() {
    check("First(AbsoluteTiming(TimeConstrained(Series(EllipticNomeQ(x),{x,0,650}),0.1)))<5", //
        "True");
  }

  @Test
  public void testSeriesOfInverseNome() {
    check("Series(InverseEllipticNomeQ(x),{x,0,4})", //
        "16*x-128*x^2+704*x^3-3072*x^4+O(x)^5");
  }

  @Test
  public void testInverseNomeOfOneHalf() {
    check("InverseEllipticNomeQ({E^(-Pi),EllipticNomeQ(1/2)})", //
        "{1/2,1/2}");
  }

  @Test
  public void testDerivativeOfInverseNome() {
    check("D(InverseEllipticNomeQ(x^2),x)/.x->0.3", //
        "2.31259");
    check("D(InverseEllipticNomeQ(x),x)/.x->0", //
        "16");
  }
}
