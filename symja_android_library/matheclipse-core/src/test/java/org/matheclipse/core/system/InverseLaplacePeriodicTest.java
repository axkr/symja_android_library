package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * Inverse Laplace transforms of functions with E^(-c*s) in the denominator and of functions in
 * Sqrt(s).
 */
public class InverseLaplacePeriodicTest extends ExprEvaluatorTestCase {

  @Test
  public void testPeriodicAndStaircase() {
    check("InverseLaplaceTransform((Exp(-2*s)-Exp(-5*s))/s,s,t)", //
        "-HeavisideTheta(-5+t)+HeavisideTheta(-2+t)");
    check("InverseLaplaceTransform(1/(s*(1+Exp(-2*s))),s,t)", //
        "1/2*(1+(-1)^Floor(t/2))");
    check("InverseLaplaceTransform(1/(s*(1-Exp(-4*s))),s,t)", //
        "1+Floor(t/4)");
    check("InverseLaplaceTransform(1/(s*(1-3*Exp(-2*s))),s,t)", //
        "1/2*(-1+3^(1+Floor(t/2)))");
    check("InverseLaplaceTransform(Tanh(2*s)/s,s,t)", //
        "(-1)^Floor(t/4)");
    check("InverseLaplaceTransform(1/(s*Cosh(s)),s,t)", //
        "(1+(-1)^Floor(1/2*(-1+t)))*HeavisideTheta(-1+t)");
    check("InverseLaplaceTransform(1/(s^2*(1+Exp(-2*s))),s,t)", //
        "1/2*(1+(-1)^Floor(t/2))*t+1/2*(1-(-1)^Floor(t/2)*(1+2*Floor(t/2)))");
  }

  @Test
  public void testSquareRootOfVariable() {
    check("InverseLaplaceTransform(1/(Sqrt(s)+2),s,t)", //
        "1/(Sqrt(Pi)*Sqrt(t))-2*E^(4*t)*Erfc(2*Sqrt(t))");
    check("InverseLaplaceTransform(Exp(-3*Sqrt(s)),s,t)", //
        "3/(2*E^(9/(4*t))*Sqrt(Pi)*t^(3/2))");
    check("InverseLaplaceTransform(Exp(-4*Sqrt(s))/s,s,t)", //
        "Erfc(2/Sqrt(t))");
    check("InverseLaplaceTransform(Exp(-4*Sqrt(s))/Sqrt(s),s,t)", //
        "1/(E^(4/t)*Sqrt(Pi)*Sqrt(t))");
    check("InverseLaplaceTransform(Exp(-a*Sqrt(s)),s,t)", //
        "ConditionalExpression(a/(2*E^(a^2/(4*t))*Sqrt(Pi)*t^(3/2)),a>0)");
  }

  @Test
  public void testExponentialFactors() {
    check("InverseLaplaceTransform(Exp(-3*s-2)/s^2,s,t)", //
        "((-3+t)*HeavisideTheta(-3+t))/E^2");
    check("InverseLaplaceTransform(Exp(2/s)/s^(3/2),s,t)", //
        "1/2*Sqrt(2/Pi)*Sinh(2*Sqrt(2)*Sqrt(t))");
    check("InverseLaplaceTransform(Exp(5/s)/s,s,t)", //
        "BesselI(0,2*Sqrt(5)*Sqrt(t))");
  }

  @Test
  public void testNumericRationalInRoot() {
    check("Check(N(InverseLaplaceTransform(1/(Sqrt(s)*(s+4)),s,3));\"quiet\",\"failed\")", //
        "quiet");
    check("N(InverseLaplaceTransform(1/(Sqrt(s)+3),s,1/2))", //
        "0.0688009");
  }

  /** A function which would start before 0 has no original. */
  @Test
  public void testPositiveShift() {
    check("InverseLaplaceTransform(E^(2*s)/s,s,t)", //
        "InverseLaplaceTransform(E^(2*s)/s,s,t)");
    check("InverseLaplaceTransform(E^(-2*s)/s,s,t)", //
        "HeavisideTheta(-2+t)");
  }

  /** Exponentials of the square root need a positive factor. */
  @Test
  public void testExponentialOfRoot() {
    check("InverseLaplaceTransform(E^(-2*Sqrt(s))*Sqrt(s),s,t)", //
        "(4-2*t)/(4*E^(1/t)*Sqrt(Pi)*t^(5/2))");
    check("InverseLaplaceTransform(E^(-c*Sqrt(s))/s,s,t)", //
        "ConditionalExpression(Erfc(c/(2*Sqrt(t))),c>0)");
  }
}
