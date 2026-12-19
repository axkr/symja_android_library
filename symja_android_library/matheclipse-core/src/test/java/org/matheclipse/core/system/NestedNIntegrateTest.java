package org.matheclipse.core.system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Multidimensional <code>NIntegrate</code> with singular points on the boundary, cancellation in
 * the integrand, and <code>FindRoot</code> of a function given by a numerical integral.
 */
public class NestedNIntegrateTest extends ExprEvaluatorTestCase {

  @Test
  public void testBoundVariableWithTheNameOfAnIntegrationVariable() {
    // the integrand is evaluated before the outer value is substituted, which would also replace
    // the parameter u of the function
    check("k(f_) := NIntegrate(f(u, v), {u, 0, 1}, {v, 0, 2}); k(Function({u, v}, u*v^2))", //
        "1.33333");
    check("h(f_) := NIntegrate(f(u, v), {u, 0, 1}, {v, 0, 1}); "
        + "h(Function({u, v}, Sin(u) + v))", //
        "0.959698");
  }

  @Test
  public void testDivergentIntegral() {
    // a variable which no factor of a separable integrand contains, over an infinite range
    check("Check(NIntegrate(1, {a, 0, 1}, {b, 0, Infinity}), bad)", //
        "bad");
    check("Check(NIntegrate(Exp(-a^2), {a, -Infinity, Infinity}, {b, -Infinity, Infinity}), bad)", //
        "bad");
    check("NIntegrate(0, {a, 0, 1}, {b, 0, Infinity})", //
        "0.0");
    // the symbolic attempt tells a divergent integral, not an extrapolated estimate
    check("Check(NIntegrate(1, {b, 3, Infinity}), bad)", //
        "bad");
    check("Check(NIntegrate(1/Sqrt(b), {b, 2, Infinity}), bad)", //
        "bad");
    check("Block({$MessageList = {}}, Quiet(NIntegrate(b, {b, 0, Infinity})); $MessageList)", //
        "{}");
    check("Block({$MessageList = {}}, NIntegrate(b, {b, 0, Infinity}); $MessageList)", //
        "{NIntegrate::idiv}");
    check("Block({$MessageList = {}}, NIntegrate(1/b^3, {b, 1, Infinity}); $MessageList)", //
        "{}");
    // the arbitrary-precision rule gives up as soon as its samples grow at the end of the range
    check("Check(NIntegrate(1, {b, 0, Infinity}, WorkingPrecision -> 30), bad)", //
        "bad");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testEmptyRangeAtWorkingPrecision() {
    check("NIntegrate(b^2, {b, 3, 3}, WorkingPrecision -> 25) // InputForm", //
        "0``25");
    check("NIntegrate(Cos(b), {b, Pi/2, Pi/2}, WorkingPrecision -> 25) // InputForm", //
        "0``25");
    check("NIntegrate(b, {b, Infinity, Infinity}, WorkingPrecision -> 25) // InputForm", //
        "0``25");
    check("NIntegrate(b, {b, 1, 1 + 10^-20}, WorkingPrecision -> 30) > 0", //
        "True");
    // the width of an exact range below the distance of machine numbers keeps its digits
    check("NIntegrate(10^20, {b, 1, 1 + 10^-20}, WorkingPrecision -> 30) // InputForm", //
        "1`30");
    check("NIntegrate(b, {b, 1, 1 + 10^-30}, WorkingPrecision -> 40) // InputForm", //
        "1.0000000000000000000000000000005`40*^-30");
  }

  @Test
  public void testNarrowExactRange() {
    // exact bounds which round to the same machine number don't enclose an empty range
    check("NIntegrate(a, {a, 0, 1}, {b, 1, 1 + 10^-20})", //
        "5.*10^-21");
    check("NIntegrate(10^20*b, {b, 2, 2 + 10^-20})", //
        "2.0");
    check("NIntegrate(a, {a, 0, 1}, {b, 1.0, 1.0})", //
        "0.0");
    // symbolic limits are no empty range
    check("NIntegrate(b, {b, c, c})", //
        "NIntegrate(b,{b,c,c})");
    check("NIntegrate(a*b, {a, 0, 1}, {b, c, c})", //
        "NIntegrate(a*b,{a,0,1},{b,c,c})");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testQuasiMonteCarloAutomaticFromFiveDimensions() {
    // no separable or polynomial integrand: from 5 dimensions on quasi-Monte Carlo points instead
    // of nested rules; Integrate(Exp(x1*...*xn), unit cube) is Sum(1/(k!*(k+1)^n), {k, 0, Infinity})
    check("r = NIntegrate(Exp(a*b*c*d*e), {a, 0, 1}, {b, 0, 1}, {c, 0, 1}, {d, 0, 1}, {e, 0, 1}); "
        + "Abs(r - Sum(1/(k!*(k+1)^5), {k, 0, 30}))/r < 10^-4", //
        "True");
    check("r = NIntegrate(Exp(a*b*c*d*e*f), {a, 0, 1}, {b, 0, 1}, {c, 0, 1}, {d, 0, 1}, {e, 0, 1}, "
        + "{f, 0, 1}); Abs(r - Sum(1/(k!*(k+1)^6), {k, 0, 30}))/r < 10^-4", //
        "True");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testQuasiMonteCarloMethodAccuracy() {
    // an explicit method runs also for an integrand which the box rules would integrate exactly
    check("r = NIntegrate(Cos(a + b + c + d + e + f), {a, 0, 1}, {b, 0, 1}, {c, 0, 1}, {d, 0, 1}, "
        + "{e, 0, 1}, {f, 0, 1}, Method -> \"QuasiMonteCarlo\"); "
        + "Abs(r - Re(((E^I - 1)/I)^6)) < 10^-4", //
        "True");
    // the same seed gives the same points, another seed other ones
    check("g(s_) := NIntegrate(Exp(a*b*c*d*e), {a, 0, 1}, {b, 0, 1}, {c, 0, 1}, {d, 0, 1}, "
        + "{e, 0, 1}, Method -> {\"QuasiMonteCarlo\", \"RandomSeed\" -> s}); "
        + "{g(11) == g(11), g(11) == g(12), Abs(g(11) - g(12)) < 10^-3}", //
        "{True,False,True}");
  }

  @Test
  public void testQuasiMonteCarloMethod() {
    // infinite limits are mapped onto the unit interval
    check("r = NIntegrate(Exp(-a^2 - b^2 - c^2), {a, -Infinity, Infinity}, {b, 0, Infinity}, "
        + "{c, 0, 1}, Method -> \"QuasiMonteCarlo\", PrecisionGoal -> 3); "
        + "Abs(r - Pi/4*Sqrt(Pi)*Erf(1)) < 10^-3", //
        "True");
    // pseudorandom points with the default relative goal 10^-2
    check("r = NIntegrate(Cos(a + b + c + d + e + f), {a, 0, 1}, {b, 0, 1}, {c, 0, 1}, {d, 0, 1}, "
        + "{e, 0, 1}, {f, 0, 1}, Method -> {\"MonteCarlo\", \"RandomSeed\" -> 3}); "
        + "Abs(r - Re(((E^I - 1)/I)^6)) < 0.05", //
        "True");
    // too few points for the goal: the estimate, with the message NIntegrate::maxp
    check("r = NIntegrate(Exp(a*b*c*d*e), {a, 0, 1}, {b, 0, 1}, {c, 0, 1}, {d, 0, 1}, {e, 0, 1}, "
        + "Method -> \"QuasiMonteCarlo\", MaxPoints -> 4096); Abs(r - 1.03348) < 0.01", //
        "True");
    // a MaxPoints below the points of two default rounds is kept
    check("calls = 0; g(a_?NumericQ, b_, c_, d_, e_) := (calls++; Exp(a*b*c*d*e)); "
        + "r = NIntegrate(g(a, b, c, d, e), {a, 0, 1}, {b, 0, 1}, {c, 0, 1}, {d, 0, 1}, {e, 0, 1}, "
        + "Method -> {\"QuasiMonteCarlo\", \"MaxPoints\" -> 500}); {calls <= 500, Abs(r - 1.03348) < 0.05}", //
        "{True,True}");
    // an empty range, also from Infinity to Infinity
    check("NIntegrate(Exp(-e^2)*a, {a, 0, 1}, {b, 0, 1}, {c, 0, 1}, {d, 0, 1}, "
        + "{e, Infinity, Infinity}, Method -> \"QuasiMonteCarlo\")", //
        "0.0");
    // without a method: the box rule, whose range length would be Infinity-Infinity
    check("NIntegrate(1, {a, 0, 1}, {b, 0, 1}, {c, 0, 1}, {d, 0, 1}, {e, Infinity, Infinity})", //
        "0.0");
    check("NIntegrate(a*b, {a, 0, 1}, {b, 0, 1}, {e, -Infinity, -Infinity})", //
        "0.0");
    check("NIntegrate(a*b, {a, 0, 1}, {b, 0, 1}, {e, Infinity, Infinity}, "
        + "WorkingPrecision -> 30) // InputForm", //
        "0``30");
    // limits which depend on an outer variable: the nested rules
    check("NIntegrate(x*y, {x, 0, 1}, {y, 0, x}, Method -> \"QuasiMonteCarlo\")", //
        "0.125");
  }

  @Test
  public void testCosineCancellation() {
    // 1-Cos(x) keeps no digits for small x, the half angle form does
    check("Abs(NIntegrate(x^2/(1 - Cos(x)), {x, 0, 1}, PrecisionGoal -> 14) "
        + "- 2.057270784429146) < 10^-14", //
        "True");
    check("Abs(NIntegrate((x^2 + y^2)/(2 - Cos(x) - Cos(y)), {x, 0, 1/10}, {y, 0, 1/10}, "
        + "PrecisionGoal -> 14) - 0.0200075366101153) < 10^-15", //
        "True");
  }

  @Test
  public void testNarrowInteriorPeak() {
    // a peak of width 10^-6 in the inner range: the plain adaptive rule finds what QAGS gives up on
    check("Abs(NIntegrate(With({c = (Cos(1/1000) + Cos(b))/2}, "
        + "(1 - c)/((1 - c)^2 + (Sin(1/1000)/8 + Sin(b)/6)^2)), {b, -Pi, Pi}, "
        + "PrecisionGoal -> 12) - 37.69866653336808) < 10^-10", //
        "True");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testSingularVertexOnTheBoundary() {
    // singular at the corner {0, 0}: a peak along b = -ArcSin(3/4*Sin(a)) leaves it into the inner
    // range, which is split at the zero b = 0 of the denominator for a = 0
    check("Abs(NIntegrate(With({c = (Cos(a) + Cos(b))/2}, "
        + "(1 - c)/((1 - c)^2 + (Sin(a)/8 + Sin(b)/6)^2)), {a, 0, Pi}, {b, -Pi, Pi}, "
        + "PrecisionGoal -> 12) - 33.22696507415113) < 10^-9", //
        "True");
    check("Abs(NIntegrate(With({c = (2*Cos(a) + Cos(b))/3}, "
        + "(1 - c)/((1 - c)^2 + (Sin(a)/9 + Sin(b)/9)^2)), {a, 0, Pi}, {b, -Pi, Pi}, "
        + "PrecisionGoal -> 12) - 37.38019713222372) < 10^-9", //
        "True");
  }

  @Test
  public void testFindRootOfOpaqueFunction() {
    // a function of numeric arguments only has no derivative: the secant method from the two
    // start values, not Newton with numerical derivatives
    check("n = 0; g(x_?NumericQ) := (n++; x^3 - 2); "
        + "{x /. FindRoot(g(x) == 0, {x, 1, 2}), n <= 10}", //
        "{1.25992,True}");
    // a residual which stops changing in the last digits ends the search
    check("m = 0; r(x_?NumericQ) := (m++; Round(x^3 - 2, 10^-9)); "
        + "{Abs((x /. FindRoot(r(x), {x, 1, 2})) - 2^(1/3)) < 10^-9, m <= 20}", //
        "{True,True}");
  }

  @Test
  public void testNIntegrateImaginaryRoundingNoise() {
    // w*Conjugate(w) is real; its imaginary part is rounding noise, which isn't integrated
    check("w(x_) := Exp(-x^2)*(Cos(x) + 0.5*I*Sin(x)); g = w(x)*Conjugate(w(x)); "
        + "{NIntegrate(g, {x, -6, 6}), "
        + "Chop(NIntegrate(g, {x, -6, 6}) - NIntegrate(Exp(-2*x^2)*(Cos(x)^2 + 0.25*Sin(x)^2), {x, -6, 6}))}", //
        "{1.06839,0}");
  }
}
