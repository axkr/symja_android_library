package org.matheclipse.core.system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Sums of powers whose exponent is linear in the index, derivatives of sums by their index,
 * <code>ArcCot(Cot(w))</code> under assumptions, Laplace transforms of staircase powers and impulse
 * derivatives, the order of composed series and the machine error function.
 */
public class IndexPowerSumsAndImpulseTransformsTest extends ExprEvaluatorTestCase {

  @Test
  public void testSumOfIndexPowers() {
    // b^(c*k) == (b^c)^k for the integer index k
    check("Sum(E^(3*k*u), {k, 1, Infinity})", //
        "E^(3*u)/(1-E^(3*u))");
    check("Sum(E^(k*u)*3^k, {k, 0, Infinity})", //
        "1/(1-3*E^u)");
    // a polynomial times a symbolic ratio
    check("Sum(k*E^(k*u), {k, 1, Infinity})", //
        "E^u/(1-E^u)^2");
    check("Sum(k*z^(-k), {k, 1, Infinity})", //
        "z/(1-z)^2");
  }

  @Test
  public void testDerivativeOfSumByItsIndex() {
    check("D(Sum(g(j)*y^j, {j, 1, m}), j)", //
        "0");
    check("D(Sum(h(i, j, y), {i, 0, m}, {j, 0, i}), i)", //
        "0");
    check("D(Sum(g(j)*y^j, {j, 1, m}), y)", //
        "Sum((j*g(j))/y^(1-j),{j,1,m})");
    check("D(Product(y + c(j), {j, 1, m}), j)", //
        "0");
    // a limit which depends on the index: no sum to differentiate
    check("D(Sum(g(j), {j, 1, j}), j)", //
        "D(Sum(g(j),{j,1,j}),j)");
  }

  @Test
  public void testIteratorLimitWithItsOwnVariable() {
    check("Sum(g(j), {j, 1, j})", //
        "Sum(g(j),{j,1,j})");
    check("Product(g(j), {j, 1, j + 2})", //
        "Product(g(j),{j,1,2+j})");
    check("Table(j, {j, 1, j})", //
        "Table(j,{j,1,j})");
    // a lower limit with the index in it would give the index a value with itself in it
    check("Table(x, {x, x, x + 2})", //
        "Table(x,{x,x,x+2})");
    check("Sum(f(x), {x, x, x})", //
        "f(x)");
    // the value from outside
    check("j = 3; Table(j^2, {j, 1, j})", //
        "{1,4,9}");
  }

  @Test
  public void testArcCotOfCotUnderAssumptions() {
    check("Simplify(ArcCot(Cot(w)), -Pi/2 < w < Pi/2)", //
        "w");
    check("Refine(ArcCot(Cot(w)), 0 < w < 1)", //
        "w");
    check("Simplify(ArcCot(Cot(w)), 0 < w < 3)", //
        "ArcCot(Cot(w))");
    // ArcCot(0) == Pi/2
    check("Simplify(ArcCot(Cot(w)), -Pi/2 < w <= Pi/2)", //
        "w");
    check("Simplify(ArcTan(Tan(w)), -Pi/2 < w <= Pi/2)", //
        "ArcTan(Tan(w))");
  }

  @Test
  public void testLaplaceTransformOfStaircasePowers() {
    check("LaplaceTransform(3^Floor(u), u, s)", //
        "(-1+E^s)/((-3+E^s)*s)");
    check("LaplaceTransform((-1)^Floor(2*u), u, s)", //
        "(-1+E^(s/2))/((1+E^(s/2))*s)");
    check("LaplaceTransform(7*b^Floor(u/3), u, s)", //
        "(7*(-1+E^(3*s)))/((-b+E^(3*s))*s)");
    // exponents e0+e1*Floor(c*t)
    check("LaplaceTransform((1/3)^Floor(u), u, s)", //
        "(-1+E^s)/((-1/3+E^s)*s)");
    check("LaplaceTransform(5^(2+Floor(u)), u, s)", //
        "(25*(-1+E^s))/((-5+E^s)*s)");
    // a symbolic slope
    check("LaplaceTransform(Floor(a*u), u, s)", //
        "1/((-1+E^(s/a))*s)");
  }

  @Test
  public void testLaplaceTransformOverCommonDenominator() {
    check("LaplaceTransform(4*Sin(3*u) + 5*Cos(3*u), u, s)", //
        "(12+5*s)/(9+s^2)");
    check("LaplaceTransform(Cos(u + c), u, s)", //
        "(s*Cos(c)-Sin(c))/(1+s^2)");
    check("LaplaceTransform(Sin(2*u) - u, u, s)", //
        "-1/s^2+2/(4+s^2)");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testLaplaceTransformOfImpulseDerivatives() {
    check("LaplaceTransform(Derivative(1)[DiracDelta][u - 5], u, s)", //
        "s/E^(5*s)");
    // the integral from the origin takes all of an impulse there
    check("LaplaceTransform(Derivative(2)[DiracDelta][u], u, s)", //
        "s^2");
    check("LaplaceTransform(4*Derivative(1)[DiracDelta][u + 1], u, s)", //
        "0");
    check("LaplaceTransform(Derivative(2)[DiracDelta][3*u - 1], u, s)", //
        "s^2/(27*E^(s/3))");
    // an impulse at an unknown point
    check("LaplaceTransform(Derivative(1)[DiracDelta][u - c], u, s)", //
        "(s*HeavisideTheta(c))/E^(c*s)");
    // times a smooth function: (-1)^n*D(g(t)*E^(-s*t), {t, n}) at the impulse
    check("LaplaceTransform(Sin(u)*Derivative(1)[DiracDelta][u - 2], u, s)", //
        "-Cos(2)/E^(2*s)+(s*Sin(2))/E^(2*s)");
    check("LaplaceTransform(u^2*Derivative(2)[DiracDelta][u - 1], u, s)", //
        "2/E^s+(-4*s)/E^s+s^2/E^s");
    // a constant factor with a jump in it is no restriction
    check("LaplaceTransform(Floor(a)*Derivative(1)[DiracDelta][u - 2], u, s)", //
        "(s*Floor(a))/E^(2*s)");
    // an impulse off the real line
    check("LaplaceTransform(Derivative(1)[DiracDelta][u - 2*I], u, s)", //
        "LaplaceTransform(DiracDelta'(-I*2+u),u,s)");
    // the convolution with 1
    check("LaplaceTransform(Integrate(g(v), {v, 0, u}), u, s)", //
        "LaplaceTransform(g(u),u,s)/s");
  }

  @Test
  public void testOrderOfComposedSeries() {
    // a power of the inner series keeps its relative order
    check("Series(x^3 + x^5, {x, 0, 7}) /. x -> Series(t - t^2, {t, 0, 4})", //
        "t^3-3*t^4+4*t^5-6*t^6+O(t)^7");
    // the remainder of the outer series bounds the composition
    check("ComposeSeries(Series(Log(x), {x, 1, 2}), Series(1 + 2*t, {t, 0, 6}))", //
        "2*t-2*t^2+O(t)^3");
    check("ComposeSeries(Series(1/(1 - x), {x, 0, 3}), Series(t, {t, 0, 8}))", //
        "1+t+t^2+t^3+O(t)^4");
    check("ComposeSeries(Series(Sqrt(x), {x, 0, 2}), Series(t - t^3, {t, 0, 7}))", //
        "Sqrt(t)+O(t)^(5/2)");
    // O(x)^n with x ~ t^v is O(t)^(n+v-1) in both forms
    check("Series(Exp(x), {x, 0, 3}) /. x -> Series(t^2 + t^3, {t, 0, 9})", //
        "1+t^2+t^3+t^4/2+O(t)^5");
    check("ComposeSeries(Series(Exp(x), {x, 0, 3}), Series(t^2 + t^3, {t, 0, 9}))", //
        "1+t^2+t^3+t^4/2+O(t)^5");
    // never beyond O(t)^(n*v): for 1/x+O(x)^0 the constant term isn't known
    check("SeriesData(x, 0, {1}, -1, 0, 1) /. x -> Series(t^2 + t^3, {t, 0, 8})", //
        "1/t^2-1/t+O(t)^0");
    check("ComposeSeries(SeriesData(x, 0, {1}, -1, 0, 1), Series(t^2 + t^3, {t, 0, 8}))", //
        "1/t^2-1/t+O(t)^0");
  }

  @Test
  public void testSeriesWithAConstantForItsVariable() {
    // a constant is no variable, the series stays
    check("Series(Sin(x), {x, 0, 3}) /. x -> Pi", //
        "Pi-Pi^3/6+O(Pi)^4");
    check("Series(Sin(x), {x, 0, 3}) /. x -> 0.5", //
        "Indeterminate");
  }

  @Test
  public void testMachineErfCorrectlyRounded() {
    check("Erf(0.5) - 0.5204998778130465", //
        "0.0");
    check("Erf(0.1) - 0.1124629160182849", //
        "0.0");
    // Erf(x0, x1) from double-double values
    check("Erf(0.38, 0.43) - 0.04787724112984625", //
        "0.0");
    check("Erf(-0.92, -0.1) - 0.6943048055294768", //
        "0.0");
    // one infinite limit
    check("Erf(3, Infinity)", //
        "Erfc(3)");
    check("Erf(-Infinity, y)", //
        "Erfc(-y)");
    check("Erf(Infinity, 0.25) + Erfc(0.25)", //
        "0.0");
  }
}
