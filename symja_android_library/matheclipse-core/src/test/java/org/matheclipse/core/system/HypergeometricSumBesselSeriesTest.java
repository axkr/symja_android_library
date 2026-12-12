package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * Closed forms of power series with <code>k!^2</code> or a rational function of <code>k</code> in
 * the denominator, series in <code>Sqrt(x)</code>, and machine values of Bessel functions of
 * integer and half-integer order.
 */
public class HypergeometricSumBesselSeriesTest extends ExprEvaluatorTestCase {

  @Test
  public void testFactorialSquaredSums() {
    // 0F1(;1;c*z) as a Bessel function: I for a positive, J for a negative coefficient
    check("Sum(5^k*z^k/k!^2, {k, 0, Infinity})", //
        "BesselI(0,2*Sqrt(5)*Sqrt(z))");
    check("Sum((-2*z)^k/k!^2, {k, 0, Infinity})", //
        "BesselJ(0,2*Sqrt(2)*Sqrt(z))");
    // from a later start, the head terms are subtracted
    check("Sum(z^k/k!^2, {k, 3, Infinity})", //
        "-1-z-z^2/4+BesselI(0,2*Sqrt(z))");
  }

  @Test
  public void testGeometricTimesRationalSums() {
    check("Sum(2^k*7^k*z^k, {k, 0, Infinity})", //
        "1/(1-14*z)");
    check("Sum(z^k/(k + 3), {k, 0, Infinity})", //
        "(-2*z-z^2-2*Log(1-z))/(2*z^3)");
    check("Sum(z^k/(k*(k + 4)), {k, 1, Infinity})", //
        "(12*z+6*z^2+4*z^3+3*z^4+12*Log(1-z)-12*z^4*Log(1-z))/(48*z^4)");
    check("Abs(Sum(z^k/(k*(k + 4)), {k, 1, Infinity}) - Sum(z^k/(k*(k + 4)), {k, 1, 60}) "
        + "/. z -> 0.3) < 10^-13", //
        "True");
    // every second term
    check("Sum(k*z^k, {k, 1, Infinity, 2})", //
        "(z*(1+z^2))/((1-z)^2*(1+z)^2)");
    // a squared pole and a polynomial part, over one denominator
    check("Sum(z^k/(k^2*(k + 3)), {k, 1, Infinity})", //
        "(-6*z-3*z^2-2*z^3-6*Log(1-z)+6*z^3*Log(1-z)+18*z^3*PolyLog(2,z))/(54*z^3)");
    check("Sum((k^2 + 3)*z^k/(k + 1), {k, 0, Infinity})", //
        "(-z+2*z^2-4*Log(1-z)+8*z*Log(1-z)-4*z^2*Log(1-z))/((1-z)^2*z)");
  }

  @Test
  public void testAlternatingOddPowers() {
    // the alternating series of odd powers is ArcTan, not ArcTanh
    check("Sum((-1)^k*w^(2*k + 1)/(2*k + 1), {k, 0, Infinity})", //
        "ArcTan(w)");
    check("Sum((-1)^k*(1/3)^(2*k + 1)/(2*k + 1), {k, 0, Infinity})", //
        "ArcTan(1/3)");
    check("Sum((-1)^k/(2*k + 1), {k, 0, Infinity})", //
        "Pi/4");
    // the head term cancels against the sum from 1
    check("Sum((3*I*w)^(2*k + 1)/(2*k + 1), {k, 0, Infinity})", //
        "I*ArcTan(3*w)");
    // every second term of a series in k!^2: BesselJ of the negated argument
    check("Sum(w^k/k!^2, {k, 1, Infinity, 2})", //
        "1/2*(BesselI(0,2*Sqrt(w))-BesselJ(0,2*Sqrt(w)))");
    check("Sum(w^k/(k*(k + 4)), {k, 4, Infinity, 2})", //
        "(6*w^2+3*w^4-4*w^6+6*Log(1-w^2)-6*w^4*Log(1-w^2))/(48*w^4)");
  }

  @Test
  public void testSeriesInSquareRoot() {
    check("Series(Cos(2*Sqrt(z)), {z, 0, 3})", //
        "1-2*z+2/3*z^2-4/45*z^3+O(z)^4");
    check("Series(Sinh(Sqrt(z))/Sqrt(z), {z, 0, 3})", //
        "1+z/6+z^2/120+z^3/5040+O(z)^4");
    check("Series(BesselI(0, Sqrt(z)), {z, 0, 2})", //
        "1+z/4+z^2/64+O(z)^3");
    // a Puiseux series in Sqrt(z)
    check("Series(BesselI(1, Sqrt(z)), {z, 0, 2})", //
        "Sqrt(z)/2+z^(3/2)/16+O(z)^(5/2)");
  }

  @Test
  public void testMachineBesselIntegerOrder() {
    // the logarithmic series for K and Y of integer order
    check("Abs(BesselK(4, 0.7 + 0.2*I) - Apply(N, {BesselK(4, 7/10 + 1/5*I), 30})) "
        + "< 10^-14*Abs(BesselK(4, 0.7 + 0.2*I))", //
        "True");
    check("Abs(BesselY(3, 1.3 - 0.4*I) - Apply(N, {BesselY(3, 13/10 - 2/5*I), 30})) < 10^-14", //
        "True");
    check("BesselY(-3, 1.3 - 0.4*I) + BesselY(3, 1.3 - 0.4*I)", //
        "0.0");
    check("First(AbsoluteTiming(Do(BesselK(-3, x + 0.6*I), {x, -3., 3., 0.1}))) < 5", //
        "True");
  }

  @Test
  public void testMachineBesselIHalfIntegerOrder() {
    // the elementary form of half-integer order cancels for a small machine argument
    check("Abs(BesselI(3.5, 0.02 + 0.01*I) - Apply(N, {BesselI(7/2, 1/50 + 1/100*I), 30})) "
        + "< 10^-22", //
        "True");
    check("MachineNumberQ(BesselI(3.5, 0.02 + 0.01*I))", //
        "True");
  }

  @Test
  public void testConstantArgumentNearOne() {
    // a constant z beyond 1/2 takes more terms of the numeric check
    check("Sum(Pochhammer(c, n)*(5/8)^n/n!, {n, 0, Infinity})", //
        "2^(3*c)/3^c");
    check("Sum(Pochhammer(c, n)*(23/25)^n/n!, {n, 0, Infinity})", //
        "5^(2*c)/2^c");
  }
}
