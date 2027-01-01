package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** Definite integrals with a power, a hyperbolic function or a square root as the weight. */
public class PowerWeightIntegralsTest extends ExprEvaluatorTestCase {

  @Test
  public void testHyperbolicMoments() {
    check("Integrate(x^2*Csch(3*x),{x,0,Infinity})", //
        "7/54*Zeta(3)");
    check("Integrate(x^3*Csch(x)^2,{x,0,Infinity})", //
        "3/2*Zeta(3)");
    check("Integrate(x^3*Tanh(2*x)*Sech(2*x),{x,0,Infinity})", //
        "3/128*Pi^3");
    check("Abs(NIntegrate(x^3*Tanh(2*x)*Sech(2*x),{x,0,30})-3/128*Pi^3)<10^-10", //
        "True");
    check("Integrate(x^2*Tanh(x/3)*Sech(x/3),{x,0,Infinity})", //
        "108*Catalan");
    check("Integrate(x^4*Tanh(x)*Sech(x),{x,0,Infinity})", //
        "3/16*(HurwitzZeta(4,1/4)-HurwitzZeta(4,3/4))");
  }

  @Test
  public void testHyperbolicMomentsOfLowOrder() {
    check("Integrate(x*Sech(x/2),{x,0,Infinity})", //
        "8*Catalan");
    check("Integrate(x*Sech(3*x)^2,{x,0,Infinity})", //
        "Log(2)/9");
    check("Integrate(x*Tanh(x)*Sech(x),{x,0,Infinity})", //
        "Pi/2");
    check("Integrate(x^2*Coth(x)*Csch(x),{x,0,Infinity})", //
        "Pi^2/2");
  }

  @Test
  public void testBetaIntegralWithShiftedRange() {
    check("Integrate((x-2)^a*(7-x)^b,{x,2,7})", //
        "ConditionalExpression((5^(1+a+b)*Gamma(1+a)*Gamma(1+b))/Gamma(2+a+b),Re(a)>-1&&Re(b)>-\n" //
            + "1)");
    check("Assuming(a>0&&b>0,Integrate((x-1)^a*(4-x)^b,{x,1,4}))", //
        "(3^(1+a+b)*Gamma(1+a)*Gamma(1+b))/Gamma(2+a+b)");
    check("Abs(NIntegrate((x-2)^(1/3)*(7-x)^(1/2),{x,2,7})-5^(11/6)*Gamma(4/3)*Gamma(3/2)/Gamma(17/6))<10^-8", //
        "True");
  }

  @Test
  public void testChord() {
    // x == c+r*Cos(t) for the zeros c-r and c+r of the radicand
    check("Integrate(Cos(x)*Sqrt(6*x-x^2),{x,0,6})", //
        "3*Pi*BesselJ(1,3)*Cos(3)");
    check("Integrate(x*E^(-x)/Sqrt(4-x^2),{x,-2,2})", //
        "-2*Pi*BesselI(1,2)");
    check("Integrate(Sin(2*x)/Sqrt(x*(4-x)),{x,0,4})", //
        "Pi*BesselJ(0,4)*Sin(4)");
    check("Integrate(Cosh(x)/Sqrt(9-x^2),{x,0,3})", //
        "1/2*Pi*BesselI(0,3)");
    check("Integrate(E^x*(1-x^2)^(3/2),{x,-1,1})", //
        "3*Pi*BesselI(2,1)");
  }

  @Test
  public void testChordWithQuotient() {
    check("Abs(Integrate(E^(3*x)*Sqrt(x/(2-x)),{x,0,2})-NIntegrate(E^(3*x)*Sqrt(x/(2-x)),{x,0,2}))<10^-6", //
        "True");
    // no zero of the radicand at the end of the range
    check("FreeQ(Integrate(E^x/Sqrt(4-x^2),{x,0,1}),BesselI)", //
        "True");
  }
}
