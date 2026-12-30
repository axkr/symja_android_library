package org.matheclipse.core.system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Nested integrals of piecewise functions with a working precision, and series of quotients of Gamma functions.
 */
public class NestedPiecewiseQuadratureTest extends ExprEvaluatorTestCase {

  @Test
  @Tag(TestTags.SLOW)
  public void testPiecewiseIntegrands() {
    check("NIntegrate(s*If(t+s>1,0,1),{t,0,1},{s,0,1},WorkingPrecision->30)", //
        "0.166666666666666666666666666667");
    check("NIntegrate(Abs(t-s),{t,0,1},{s,0,2},WorkingPrecision->20)", //
        "1.3333333333333333333");
    check("NIntegrate(t*s*If(t+s>1.25,0,1),{t,0,1},{s,0,1},WorkingPrecision->20)", //
        "0.09619140625");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testThreeDimensions() {
    check("NIntegrate(If(t+s+u>1,0,2),{t,0,1},{s,0,1},{u,0,1},WorkingPrecision->20)", //
        "0.33333333333333333333");
  }

  @Test
  public void testBreakAtMovingEnd() {
    // the inner range ends before the jump at 1/2 for s>1/2
    check("NIntegrate(t^2*If(t>1/2,1,0),{s,0,1},{t,0,1-s},WorkingPrecision->20)", //
        "0.057291666666666666667");
    check("NIntegrate(t^2*If(t>1/2,1,0),{s,0,1},{t,0,1-s})", //
        "0.0572917");
  }

  @Test
  public void testInnerIntegralWithSameVariable() {
    check("NIntegrate(NIntegrate(t^3,{t,0,1}),{t,0,4})", //
        "1.0");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testSeriesOfGammaQuotients() {
    check("NSum(Gamma(j+1/2)/(j*Gamma(j+1)),{j,2,Infinity})", //
        "1.57092");
    check("NSum(j!/Gamma(j+9/4),{j,0,Infinity},WorkingPrecision->25)", //
        "4.413050605283349029759129");
    check("N(Sum(j!/Gamma(j+9/4),{j,0,Infinity}),25)", //
        "4.413050605283349029759129");
    check("NSum(Gamma(j+1/3)*Gamma(j+1/2)/(j!*(j+1)!),{j,1,Infinity},WorkingPrecision->20)", //
        "0.7578053957290902158");
  }

  @Test
  public void testPrecisionBesideZeroPiece() {
    // for s>2/3 the inner integral is 0
    check("Precision(NIntegrate(If(t>1/3,t,0),{s,0,1},{t,0,1-s},WorkingPrecision->25))", //
        "25");
    check("NIntegrate(If(t>1/3,t,0),{s,0,1},{t,0,1-s},WorkingPrecision->25)", //
        "0.1234567901234567901234568");
  }
}
