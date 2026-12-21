package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * Closed forms of <code>Hypergeometric2F1</code> and <code>Hypergeometric1F1</code> for integer
 * parameters: terminating series, Euler's transformation, the logarithmic forms of
 * <code>2F1(1,b,c,z)</code>, the value at <code>z == 1</code> and the poles of a non-positive
 * lower parameter.
 */
public class HypergeometricTerminatingTest extends ExprEvaluatorTestCase {

  @Test
  public void testEulerTransformTerminates() {
    check("Hypergeometric2F1(4,4,2,z)", //
        "(3+6*z+z^2)/(3*(1-z)^6)");
    // the transformed series ends at the smaller of the two degrees
    check("Hypergeometric2F1(6,3,2,z)", //
        "(1+2*z)/(1-z)^7");
    check("Hypergeometric2F1(6,3,2,1/2)", //
        "256");
    check("HypergeometricPFQ({4,4},{2},z)", //
        "(3+6*z+z^2)/(3*(1-z)^6)");
  }

  @Test
  public void testNegativeLowerParameter() {
    // the series ends before the pole of its terms
    check("Hypergeometric2F1(-2,3,-2,z)", //
        "1+3*z+6*z^2");
    check("Hypergeometric2F1(3,-2,-4,z)", //
        "1/2*(2+3*z+2*z^2)");
    // it doesn't
    check("Hypergeometric2F1(-4,3,-2,z)", //
        "ComplexInfinity");
    check("Hypergeometric2F1(2,2,-3,z)", //
        "ComplexInfinity");
    check("Hypergeometric2F1(2,3,0,z)", //
        "ComplexInfinity");
    check("Hypergeometric2F1(1,1,0,z)", //
        "ComplexInfinity");
  }

  @Test
  public void testLogarithmicForms() {
    check("Hypergeometric2F1(1,2,5,z)", //
        "(-2*(6*z-9*z^2+2*z^3+(6-12*z+6*z^2)*Log(1-z)))/z^4");
    check("Hypergeometric2F1(1,4,6,1/3)", //
        "-5*(-263+648*Log(3/2))");
    check("Hypergeometric2F1(4,1,6,-2)", //
        "5/8*(4-3*Log(3))");
    check("N(Hypergeometric2F1(1,3,7,-3/2)) - Hypergeometric2F1(1,3,7,-1.5) // Abs // Chop", //
        "0");
  }

  @Test
  public void testValueAtOne() {
    // c == a+b: the series diverges logarithmically
    check("Hypergeometric2F1(3,2,5,1)", //
        "Infinity");
    check("Hypergeometric2F1(1,1,2,1)", //
        "Infinity");
    check("Hypergeometric2F1(3,4,6,1)", //
        "ComplexInfinity");
    check("Hypergeometric2F1(2,3,7,1)", //
        "5");
  }

  @Test
  public void testHypergeometric1F1LowerParameterPole() {
    check("Hypergeometric1F1(3,-2,z)", //
        "ComplexInfinity");
    check("Hypergeometric1F1(E,-1,z)", //
        "ComplexInfinity");
    check("Hypergeometric1F1(-3,-2,z)", //
        "ComplexInfinity");
    check("Hypergeometric1F1(b,0,z)", //
        "Hypergeometric1F1(b,0,z)");
    check("Hypergeometric1F1(-2,-4,z)", //
        "1+z/2+z^2/12");
    check("Hypergeometric1F1(-2.0,-4.0,3.0)", //
        "3.25");
    check("Hypergeometric1F1(-2.0,-4.0,z)", //
        "1.0+0.5*z+0.0833333*z^2");
    check("Hypergeometric1F1(c,0,0)", //
        "Indeterminate");
    check("Hypergeometric1F1(c,-3,0)", //
        "1");
  }

  @Test
  public void testValueAtOneRationalParameters() {
    // c == a+b with positive rational parameters: the series diverges logarithmically
    check("Hypergeometric2F1(1/3,2/3,1,1)", //
        "Infinity");
    check("Hypergeometric2F1(3/4,1/4,1,1)", //
        "Infinity");
    check("Hypergeometric2F1(1/2,1/2,1,1)", //
        "Infinity");
  }

  @Test
  public void testLogarithmicClosedFormBeyondOne() {
    // 1-z < 0 keeps the principal logarithm: the closed form agrees with the numeric value
    check("Chop(N(Hypergeometric2F1(1,3,6,4))-Hypergeometric2F1(1,3,6,4.0))", //
        "0");
    check("Chop(N(Hypergeometric2F1(1,2,7,1/4))-Hypergeometric2F1(1,2,7,0.25))", //
        "0");
  }

  @Test
  public void testMachineTerminatingRoundsOnce() {
    // the polynomial is summed exactly at the binary values of the doubles and rounded once;
    // summing in machine arithmetic is a few units in the last place off
    check("Hypergeometric2F1(1.5,-3,2.5,0.6)-0.3108571428571428", //
        "1.11022*10^-16");
    check("Hypergeometric2F1(-3,1.5,2.5,0.6)-0.3108571428571428", //
        "1.11022*10^-16");
    check("RealDigits(Hypergeometric2F1(5,-2,3,0.9))", //
        "{{2,5,0,0,0,0,0,0,0,0,0,0,0,0,0,3},-1}");
    check("Hypergeometric2F1(5,-2,3,9/10)", //
        "1/40");
    // a pole of the terms before the series ends
    check("Hypergeometric2F1(-3,2,-2,0.3)", //
        "Hypergeometric2F1(-3.0,2.0,-2.0,0.3)");
  }

  @Test
  public void testIntegerParameters1F1ExactNumber() {
    // integers 0 < a < b and an exact numeric argument
    check("Hypergeometric1F1(1,2,E)", //
        "(-1+E^E)/E");
    check("Hypergeometric1F1(1,3,Sqrt(3))", //
        "2/3*(-1-Sqrt(3)+E^Sqrt(3))");
    check("Hypergeometric1F1(2,4,Pi/2)", //
        "(24*(4-4*E^(Pi/2)+Pi+E^(Pi/2)*Pi))/Pi^3");
    check("HypergeometricPFQ({1},{3},Pi)", //
        "(2*(-1+E^Pi-Pi))/Pi^2");
  }

  @Test
  public void testTerminatingWithOtherParameterSymbolic() {
    // a negative integer a or b ends the series also when the other parameters are symbolic or
    // fractions
    check("Hypergeometric2F1(-2, s, t, z)", //
        "(t+t^2-2*s*z-2*s*t*z+s*z^2+s^2*z^2)/(t*(1+t))");
    check("Hypergeometric2F1(s, -1, t, z)", //
        "(t-s*z)/t");
    check("Hypergeometric2F1(-5/2, -1, 3, z)", //
        "1/6*(6+5*z)");
    check("Hypergeometric2F1(-7/3, -2, 2, -3)", //
        "-4/3");
    // both negative integers: the shorter series
    check("Hypergeometric2F1(-4, -1, t, z)", //
        "(t+4*z)/t");
    // a symbolic or inexact parameter with a series which ends before the pole of c
    check("Hypergeometric2F1(-2, s, -5, z)", //
        "1/20*(20+8*s*z+s*z^2+s^2*z^2)");
    check("Hypergeometric2F1(-2, 0.5, -5, z)", //
        "1+0.2*z+0.0375*z^2");
    // the term of z^2 has a pole of Pochhammer(-1, 2)
    check("Hypergeometric2F1(-2, s, -1, z)", //
        "ComplexInfinity");
    // the series ends before the pole of c: no ComplexInfinity
    check("Hypergeometric2F1(-520, s, -540, z) // Head", //
        "Hypergeometric2F1");
    check("Hypergeometric2F1(-2.0, s, -5, z) // Head", //
        "Hypergeometric2F1");
    // a long series with symbolic parameters stays a sum, its combined form is much larger
    check("LeafCount(Hypergeometric2F1(-40, s, t, z)) < 10000", //
        "True");
    // a positive integer c: also a series of a degree above 500 is expanded
    check("PolynomialQ(Hypergeometric2F1(-520, 2, 3, z), z)", //
        "True");
  }
  /**
   * A terminating series with inexact arguments is summed exactly at the binary values of the
   * arguments and rounded once: summed in machine numbers, the terms of a long series or of a
   * complex argument cancel to noise.
   */
  @Test
  public void testInexactTerminatingSum() {
    // references of at most 16 digits keep the input in machine precision
    check("{MachineNumberQ(Hypergeometric2F1(-650, 1.25, 2.75, 2.0)), "
        + "MachineNumberQ(Hypergeometric2F1(-650, 1.25, 2.75, 2.0 + I))}", //
        "{True,True}");
    check("Abs(Hypergeometric2F1(-650, 1.25, 2.75, 2.0)/0.0002696166040016865 - 1) < 10^-13", //
        "True");
    check("Abs(Hypergeometric2F1(-650, 1.25, 2.75, 2.0 + I)/"
        + "(-1.702576067347038*10^93 + 3.250393401524474*10^93*I) - 1) < 10^-13", //
        "True");
    check("Abs(Hypergeometric2F1(-120, 1.25, 2.75, 0.5 + 0.5*I)/"
        + "(0.003879820762085136 - 0.00574187314673511*I) - 1) < 10^-13", //
        "True");
    // a complex parameter
    check("Abs(Hypergeometric2F1(-60, 1.25 + 0.5*I, 2.75, 2.0 + I)/"
        + "(2593765.505111534 - 763881.9085333223*I) - 1) < 10^-13", //
        "True");
    // the same sum at 30 digits
    check("N(Hypergeometric2F1(-650, 5/4, 11/4, 2 + I), 30)", //
        "-1.70257606734703812986696236069*10^93+I*3.25039340152447422719913682630*10^93");
  }

  /**
   * Arbitrary precision arguments are summed in floating point with guard digits for the
   * cancellation: exact fractions of 100-digit decimals grew beyond what apfloat can hold.
   */
  @Test
  public void testArbitraryPrecisionTerminatingSum() {
    check("N(Hypergeometric2F1(-600, 1/3, 2/7, 3/11), 50)", //
        "-0.026669414064427397211231195080759949808319939530479");
    check("Abs(N(Hypergeometric2F1(-600, 1/3, 2/7, 3/11), 100) + "
        + "0.0266694140644273972112311950807599498083199395304794661326777318530297298952663503450211057914806298344704951540) < 10^-99", //
        "True");
  }

  /** Next to the branch point z == 1 the machine argument is taken at its binary value. */
  @Test
  public void testMachineArgumentNextToOne() {
    check("Abs(Hypergeometric2F1(4.375, 5.5, 6.25, 1 - 2.0^-23)/"
        + "(1.729153816991483*10^25) - 1) < 2*10^-16", //
        "True");
    // the imaginary part is 10^12 times smaller than the real part
    check("Abs(Im(Hypergeometric2F1(3.25, 2.25, 3.5, 1 + 2.0^-20)) + 1.588520841340609) < 10^-14", //
        "True");
    check("Abs(Hypergeometric2F1(2.5, 1.5, 3.0 + 0.5*I, 0.9999999)/"
        + "(6443982.871486346 - 1.169647574574659*10^7*I) - 1) < 10^-15", //
        "True");
    // c-a-b is the integer -1 at the decimal values of the parameters
    check("Abs(Hypergeometric2F1(1.2, 1.3, 1.5, 0.7) - 3.459448466439501) < 10^-13", //
        "True");
    check("Abs(Hypergeometric2F1(1.2, 1.3, 1.5, 1 - 2.0^-23) - 9021775.369453424) < 10^-7", //
        "True");
  }

  /**
   * The regularized functions at a non-positive integer lower parameter: the terms before
   * z^(1-b) vanish.
   */
  @Test
  public void testRegularizedNonPositiveLowerParameter() {
    check("Hypergeometric0F1Regularized(-3, z)", //
        "z^4*Hypergeometric0F1Regularized(5,z)");
    check("Hypergeometric0F1Regularized(0, z)", //
        "z*Hypergeometric0F1Regularized(2,z)");
    check("Hypergeometric1F1Regularized(3, -2, z)", //
        "10*E^z*z^3*(1+z/2+z^2/20)");
    check("Hypergeometric1F1Regularized(a, -1, z)", //
        "a*(1+a)*z^2*Hypergeometric1F1Regularized(2+a,3,z)");
    // 1/Gamma(b) vanishes at b=-1, the regularized function doesn't
    check("FunctionExpand(Hypergeometric1F1Regularized(a, -1, z))", //
        "1/2*a*(1+a)*z^2*Hypergeometric1F1(2+a,3,z)");
    check("Hypergeometric2F1Regularized(a, b, -2, z)", //
        "a*(1+a)*(2+a)*b*(1+b)*(2+b)*z^3*Hypergeometric2F1Regularized(3+a,3+b,4,z)");
    check("FunctionExpand(Hypergeometric2F1Regularized(a, b, -1, z))", //
        "1/2*a*(1+a)*b*(1+b)*z^2*Hypergeometric2F1(2+a,2+b,3,z)");
    check("Chop(N(Hypergeometric2F1Regularized(3/2, 5/4, -1, 1/3)) - Hypergeometric2F1Regularized(1.5, 1.25, -1, N(1/3)))", //
        "0");
    check("HypergeometricPFQRegularized({a, b}, {-1, c}, z)", //
        "a*(1+a)*b*(1+b)*z^2*HypergeometricPFQRegularized({2+a,2+b},{3,2+c},z)");
    check("HypergeometricPFQRegularized({a}, {-2, -1}, z)", //
        "a*(1+a)*(2+a)*z^3*HypergeometricPFQRegularized({3+a},{4,2},z)");
    check("Chop(N(HypergeometricPFQRegularized({3/2, 1}, {-1, 5/2}, 1/4)) - HypergeometricPFQRegularized({1.5, 1.0}, {-1, 2.5}, 0.25))", //
        "0");
    check("Hypergeometric1F1Regularized(-1, -2, z)", //
        "0");
    check("Hypergeometric1F1Regularized(1/2, 0, z)", //
        "1/2*z*Hypergeometric1F1Regularized(3/2,2,z)");
    check("Chop(N(Hypergeometric1F1Regularized(3, -2, 2)) - Hypergeometric1F1Regularized(3, -2, 2.0))", //
        "0");
  }

  /** a-b a positive integer: Kummer's transformation ends. */
  @Test
  public void testKummerTransformationTerminates() {
    check("Hypergeometric1F1(6, 4, z)", //
        "E^z*(1+z/2+z^2/20)");
    check("Hypergeometric1F1(7/2, 1/2, z)", //
        "E^z*(1+6*z+4*z^2+8/15*z^3)");
    check("Hypergeometric1F1(5, 3, Sqrt(3))", //
        "(5/4+2/Sqrt(3))*E^Sqrt(3)");
    check("Hypergeometric1F1(t + 3, t, z)", //
        "Hypergeometric1F1(3+t,t,z)");
    check("FunctionExpand(Hypergeometric1F1(t + 3, t, z))", //
        "(E^z*(2*t+3*t^2+t^3+6*z+9*t*z+3*t^2*z+6*z^2+3*t*z^2+z^3))/(t*(1+t)*(2+t))");
    check("Chop(FunctionExpand(Hypergeometric1F1(t + 3, t, z)) - Hypergeometric1F1(3.75, 0.75, -1.25) /. {t -> 0.75, z -> -1.25})", //
        "0");
    check("Hypergeometric1F1(6, 4, 2)", //
        "11/5*E^2");
    check("Chop(N(Hypergeometric1F1(7/2, 1/2, 3/2)) - Hypergeometric1F1(3.5, 0.5, 1.5))", //
        "0");
  }
}
