package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** <code>Rescale</code> of an empty range, and Padé approximants at special points. */
public class EmptyRangeAndPadeTest extends ExprEvaluatorTestCase {

  @Test
  public void testRescaleEmptyRange() {
    check("Rescale(-3,{-3,-3})", //
        "0");
    check("Rescale({4,4,4})", //
        "{0,0,0}");
    check("Rescale(1.5,{1.5,1.5})", //
        "0.0");
    check("Rescale({b,b},{b,b},{2,6})", //
        "{2,2}");
    check("Rescale({4,6},{4,4})", //
        "{0,ComplexInfinity}");
  }

  @Test
  public void testPadeAtInfinity() {
    check("PadeApproximant(E^(2/x),{x,Infinity,{1,1}})", //
        "(1+1/x)/(1-1/x)");
    check("PadeApproximant(E^x,{x,Infinity,{2,2}})", //
        "PadeApproximant(E^x,{x,Infinity,{2,2}})");
  }

  @Test
  public void testPadeWithLogarithm() {
    // each power of the logarithm has an approximant of its own
    check("PadeApproximant(E^(2*x)*Log(x),{x,0,{1,1}})", //
        "((1+x)*Log(x))/(1-x)");
    check("PadeApproximant(E^(2*x)*Log(x)^2+Cos(x),{x,0,{1,1}})", //
        "1+((1+x)*Log(x)^2)/(1-x)");
    check("Abs(N(PadeApproximant(BesselK(0,x),{x,0,{4,4}})/.x->1)-BesselK(0,1.0))<10^-6", //
        "True");
  }

  @Test
  public void testPadeApproximantOfLogarithmAtInfinity() {
    check("PadeApproximant(Log(x),{x,Infinity,{2,1}})", //
        "Log(x)");
    check("PadeApproximant(Log(1/x),{x,0,{2,1}})", //
        "Log(1/x)");
    check("PadeApproximant(E^(2/x)*Log(x),{x,Infinity,{1,1}})", //
        "((1+1/x)*Log(x))/(1-1/x)");
    check("PadeApproximant(E^(2/x)*Log(x),{x,-Infinity,{1,1}})", //
        "((1+1/x)*Log(x))/(1-1/x)");
  }

  @Test
  public void testPadeApproximantInPowersOfTheDistance() {
    check("PadeApproximant(x^2+3*x,{x,1,{2,1}})/.x->3", //
        "18");
    check("PadeApproximant(1/(2+x^2),{x,1,{0,2}})", //
        "1/(3*(1+(1-x)^2/3+2/3*(-1+x)))");
    check("PadeApproximant(E^x,{x,2,{1,1}})", //
        "(E^2+1/2*E^2*(-2+x))/(1+1/2*(2-x))");
  }

  @Test
  public void testPadeApproximantInFractionalPowers() {
    check("PadeApproximant(Sqrt(x)*E^(2*x),{x,0,{1,1}})", //
        "Sqrt(x)/(1-2*x)");
    check("PadeApproximant(x^(1/3)*Cos(x),{x,0,{2,2}})", //
        "x^(1/3)/(1+x^2/2)");
  }

  @Test
  public void testPadeApproximantDependsOnTheDirection() {
    check("PadeApproximant(ArcTan(2*x),{x,-Infinity,{1,1}})", //
        "-Pi/2-1/(2*x)");
    check("PadeApproximant(ArcTan(2*x),{x,Infinity,{1,1}})", //
        "Pi/2-1/(2*x)");
  }

  @Test
  public void testPadeApproximantAtAPole() {
    check("PadeApproximant(1/x^4,{x,0,{1,1}})", //
        "PadeApproximant(1/x^4,{x,0,{1,1}})");
    // the pole is too large for the denominator, which isn't a missing series expansion
    check("Quiet(Check(PadeApproximant(Cos(x)/(x-1)^3,{x,1,{2,2}}),pole,"
        + "PadeApproximant::degden))", //
        "pole");
    check("Quiet(Check(PadeApproximant(E^(3/x),{x,0,{2,2}}),missed,PadeApproximant::nser))", //
        "missed");
    check("PadeApproximant((5+x)/x^3,{x,0,{1,3}})", //
        "(5+x)/x^3");
  }

  @Test
  public void testPadeApproximantOfAFractionalZero() {
    check("Quiet(Check(PadeApproximant(x^(7/2),{x,0,{2,1}}),zero,PadeApproximant::degnum))", //
        "zero");
    check("Quiet(Check(PadeApproximant((x-2)^(5/3)*E^x,{x,2,{1,2}}),zero,"
        + "PadeApproximant::degnum))", //
        "zero");
    check("Quiet(Check(PadeApproximant(1/x^(7/2),{x,Infinity,{2,2}}),zero,"
        + "PadeApproximant::degnum))", //
        "zero");
    check("PadeApproximant(x^(7/2),{x,0,{4,1}})", //
        "x^(7/2)");
  }
}
