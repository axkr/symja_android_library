package org.matheclipse.core.system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Numerical sums of infinite series whose terms oscillate, have a peak far from the start, or
 * decrease too slowly, and the options of a numerical sum.
 */
public class OscillatingSeriesTest extends ExprEvaluatorTestCase {

  private void checkClose(String input, String exact, String tolerance) {
    check("Abs(" + input + "-(" + exact + "))<" + tolerance, //
        "True");
  }

  @Test
  public void testFixedFrequency() {
    checkClose("NSum(Sin(0.9*k)/k, {k, 1, Infinity})", "(Pi-0.9)/2", "10^-14");
    checkClose("NSum(Cos(3*k)/k^2, {k, 1, Infinity})", "Pi^2/6-3*Pi/2+9/4", "10^-14");
    // small angles: the terms are added in blocks
    checkClose("NSum(Sin(k/12)/k, {k, 1, Infinity})", "(Pi-1/12)/2", "10^-14");
    checkClose("NSum((-1)^k*Cos(k)/k, {k, 1, Infinity})", "-Log(2*Cos(1/2))", "10^-14");
    checkClose("NSum(Exp(3*I*k)/k, {k, 1, Infinity})", "-Log(1-Exp(3*I))", "10^-14");
    check("NSum(Sin(2*k)/k, {k, 1, Infinity}, WorkingPrecision->30)", //
        "0.57079632679489661923132169164");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testPowerOfSine() {
    // the terms have a part which doesn't oscillate: 1/(2*k^2)-Cos(6*k)/(2*k^2)
    checkClose("NSum(Sin(3*k)^2/k^2, {k, 1, Infinity})", "(3*Pi-9)/2", "10^-14");
    // 1/(2*Sqrt(k)) diverges
    check("NSum(Sin(k)^2/Sqrt(k), {k, 1, Infinity})", //
        "ComplexInfinity");
  }

  /** An index is a zero of the denominator. */
  @Test
  public void testInfiniteTerm() {
    check("NSum(1/(k-23)^2, {k, 1, Infinity})", //
        "ComplexInfinity");
    check("NSum(1/((k-3)*(k-7/2)), {k, 1, Infinity})", //
        "ComplexInfinity");
    // no index is one
    checkClose("NSum(1/(k-3)^2, {k, 4, Infinity})", "Pi^2/6", "10^-14");
  }

  @Test
  public void testAbelSummation() {
    checkClose("NSum((-1)^k*(3*k+1), {k, 0, Infinity})", "-1/4", "10^-14");
    checkClose("NSum((-1)^k*k^(1/3), {k, 1, Infinity})", "(2^(4/3)-1)*Zeta(-1/3)", "10^-14");
    // terms which grow like a factorial or geometrically have no value
    check("NSum((-2)^k, {k, 1, Infinity})", //
        "ComplexInfinity");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testIrregularOscillation() {
    checkClose("NSum(Cos(k^2)/k^2, {k, 1, Infinity})", "0.29953096", "10^-6");
  }

  @Test
  public void testPeakFarFromTheStart() {
    checkClose("NSum(1/((k-450)^2+4), {k, 1, Infinity})", "1.568582604135805", "10^-13");
    // the exact sum over all integers without the one over the integers below 1
    checkClose("NSum(1/((k-7000)^2+3), {k, 1, Infinity})",
        "Pi*Coth(Pi*Sqrt(3))/Sqrt(3)-Im(PolyGamma(0, 7000+I*Sqrt(3)))/Sqrt(3)", "10^-13");
    checkClose("NSum(1/((k-35)^2+1), {k, 1, Infinity})", "Pi*Coth(Pi)-Im(PolyGamma(0, 35+I))",
        "10^-13");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testPeakOfOtherFunctions() {
    // a double zero of the denominator besides the peak
    checkClose("NSum(1/(k^2*((k-60)^2+2)), {k, 1, Infinity})",
        "N(Sum(1/(k^2*((k-60)^2+2)), {k, 1, 5000}), 20)", "10^-11");
    checkClose("NSum(1/((k-45)^2+2)^(3/2), {k, 1, Infinity})",
        "N(Sum(1/((k-45)^2+2)^(3/2), {k, 1, 5000}), 20)+1/(2*4955.5^2)", "10^-11");
    // a first term 0
    checkClose("NSum(Log(k)/((k-75)^2+1), {k, 1, Infinity})",
        "N(Sum(Log(k)/((k-75)^2+1), {k, 1, 5000}), 20)+(1+Log(4925.5))/4925.5", "10^-5");
    // a peak which is too far for the direct sum of a function which isn't rational
    check("NSum(1/((k-10^7)^2+2)^(3/2), {k, 1, Infinity})", //
        "NSum(1/((k-10^7)^2+2)^(3/2),{k,1,Infinity})");
  }

  @Test
  public void testSlowDivergence() {
    check("NSum(k^(-2/3), {k, 1, Infinity})", //
        "ComplexInfinity");
    check("NSum(Log(k+1)/k, {k, 1, Infinity})", //
        "ComplexInfinity");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testPartsDivergeSumConverges() {
    checkClose("NSum(1/(2*k-1)-1/(2*k+1), {k, 1, Infinity})", "1", "10^-13");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testNestedSum() {
    checkClose("NSum((-1)^i*i^(-j)/j^2, {i, 2, Infinity}, {j, 1, Infinity})",
        "0.3672528624712438", "10^-13");
  }

  /** From a large lower limit on the terms change little with a small step of the index. */
  @Test
  @Tag(TestTags.SLOW)
  public void testLargeLowerLimit() {
    check("Abs(NSum(1/k^2, {k, 3*10^6, Infinity})/N(PolyGamma(1, 3*10^6))-1)<10^-12", //
        "True");
    check("NSum(1/Sqrt(k), {k, 3*10^6, Infinity})", //
        "ComplexInfinity");
  }

  @Test
  public void testMethodOption() {
    check("NSum(1/k^3, {k, 1, Infinity}, Method->\"Foo\")", //
        "NSum(1/k^3,{k,1,Infinity},Method->Foo)");
    check("NSum(k, {k, 1, 4}, Method->\"Foo\")", //
        "NSum(k,{k,1,4},Method->Foo)");
    check("NSum(k, {k, 1, 4}, Method->{\"WynnEpsilon\", \"Degree\"->2})", //
        "10.0");
    check("NProduct(k, {k, 1, 4}, Method->\"Foo\")", //
        "NProduct(k,{k,1,4},Method->Foo)");
    check("NSum(1/k^3, {k, 1, Infinity}, Method->{\"WynnEpsilon\", \"Foo\"->2})", //
        "NSum(1/k^3,{k,1,Infinity},Method->{WynnEpsilon,Foo->2})");
    checkClose("NSum((-1)^k/k, {k, 1, Infinity}, Method->{\"WynnEpsilon\", \"Degree\"->2})",
        "-Log(2)", "10^-14");
  }

  @Test
  public void testInexactLaguerre() {
    check("LaguerreL(3, 1, 0.5*x)", //
        "4.0-3.0*x+0.5*x^2-0.0208333*x^3");
    check("LaguerreL(2, 0.5, x)", //
        "1.875-2.5*x+0.5*x^2");
    check("LaguerreL(2, 1, x)", //
        "1/2*(6-6*x+x^2)");
  }

  @Test
  public void testEntityPropertyQualifiers() {
    check("EntityValue(Entity(\"Element\", \"Gold\"), EntityProperty(\"Element\", \"AtomicNumber\", {}))", //
        "79");
    check("EntityValue(Entity(\"Element\", \"Gold\"), EntityProperty(\"Element\", \"AtomicNumber\", {\"Foo\"->1}))", //
        "Missing(UnknownProperty,{Element,AtomicNumber,{Foo->1}})");
  }

  /** The powers of a sum aren't expanded: the large coefficients would cancel. */
  @Test
  public void testInexactLaguerreOfSum() {
    checkClose("(LaguerreL(20, x-30.0)/.x->31)", "N(LaguerreL(20, 1))", "10^-11");
    checkClose("(LaguerreL(30, x-30.0)/.x->31)", "N(LaguerreL(30, 1))", "10^-11");
    checkClose("(LaguerreL(12, 1.5, x-30.0)/.x->31)", "N(LaguerreL(12, 3/2, 1))", "10^-11");
  }

  /** The terms change little up to a large index and decrease fast behind it. */
  @Test
  @Tag(TestTags.SLOW)
  public void testFlatStart() {
    // Sqrt(Pi)/2*10^6-1/2
    checkClose("NSum(Exp(-k^2/10^12), {k, 1, Infinity})", "886226.425452758", "10^-6");
    // Pi/2*10^-6-10^-12/2
    checkClose("10^6*NSum(1/(k^2+10^12), {k, 1, Infinity})", "Pi/2-10^-6/2", "10^-12");
    // a sharp peak at a large index
    checkClose("NSum(1/((k-10^6)^2+1), {k, 1, Infinity})", "Pi*Coth(Pi)-Im(PolyGamma(0, 10^6+I))",
        "10^-13");
    check("NSum(1/k, {k, 1, Infinity})", //
        "ComplexInfinity");
    check("NSum(-1/Sqrt(k), {k, 1, Infinity})", //
        "ComplexInfinity");
  }

  /** The inner series has a value with the digits of a machine number only. */
  @Test
  @Tag(TestTags.SLOW)
  public void testNestedSumWithOscillatingInnerSeries() {
    checkClose("NSum(BesselJ(0,k)/(k*2^i), {i, 1, Infinity}, {k, 1, Infinity})",
        "0.71411247333998", "10^-12");
    checkClose("NSum(BesselJ(0,k)/(1+2^i*k), {i, 1, Infinity}, {k, 1, Infinity})", "0.533609",
        "10^-6");
  }

  @Test
  public void testMethodNameIgnoresCase() {
    check("NSum(1/2^k, {k, 1, Infinity}, Method->wynnepsilon)", //
        "1.0");
    check("NSum(1/2^k, {k, 1, Infinity}, Method->WynnEpsilon)", //
        "1.0");
    check("NSum(1/2^k, {k, 1, Infinity}, Method->\"eulermaclaurin\")", //
        "1.0");
  }

  /** The check of an oscillating series ends after a time limit. */
  @Test
  @Tag(TestTags.SLOW)
  public void testExpensiveOscillatingTerms() {
    check(
        "TimeConstrained(NSum(Sin(k^2)*Hypergeometric2F1(1/3,1/2,5/4,-1/k)/k^2, {k, 1, Infinity}), 8)>0", //
        "True");
  }

  /** The common denominator of a polynomial and exact constants have no place besides 0.5. */
  @Test
  public void testInexactCoefficients() {
    check("GegenbauerC(3, 0.5, x)", //
        "-1.5*x+2.5*x^3");
    check("GegenbauerC(2, 2.0, x)", //
        "-2.0+12.0*x^2");
    check("LaguerreL(2, 1.5, x)", //
        "4.375-3.5*x+0.5*x^2");
  }

  @Test
  public void testArcTanOfMachineOrigin() {
    check("{ArcTan(0.0, 0.0), ArcTan(-0.0, 0.0), ArcTan(0, 0.0), ArcTan(-0.0, -0.0)}", //
        "{0.0,0.0,0.0,0.0}");
    check("ArcTan(0, 0)", //
        "Indeterminate");
    check("ArcTan(-2.0, -0.0)", //
        "3.14159");
  }

  @Test
  public void testToStringOfUnevaluated() {
    check("ToString(Unevaluated(2+3), InputForm)", //
        "2 + 3");
    check("ToString(Unevaluated(3+1), OutputForm)", //
        "3 + 1");
    check("ToString(HoldForm(2-1), OutputForm)", //
        "HoldForm(2 - 1)");
  }

  /** Sampled indices beyond the range of a machine integer. */
  @Test
  public void testHugeLowerLimit() {
    checkClose("10^38*NSum(1/k^3, {k, 3*10^18, Infinity})", "50/9", "10^-12");
    checkClose("10^19*NSum(1/k^2, {k, 5*10^18, Infinity})", "2", "10^-12");
    check("NSum(1/k, {k, 7*10^18, Infinity})", //
        "ComplexInfinity");
  }

  /** A power with an exponent next to 1 is measured with far terms. */
  @Test
  public void testExponentNextToOne() {
    checkClose("NSum(1/k^(10002/10000), {k, 1, Infinity})", "Zeta(10002/10000)", "10^-7");
    checkClose("NSum(1/k^1.0004, {k, 1, Infinity})", "Zeta(1.0004)", "10^-7");
    // 1/(k^s+1) == 1/k^s - 1/(k^s*(k^s+1))
    checkClose("NSum(1/(k^(10003/10000)+1), {k, 1, Infinity})", "Zeta(10003/10000)"
        + "-NSum(1/(k^(10003/10000)*(k^(10003/10000)+1)), {k, 1, Infinity})", "10^-7");
    check("NSum(1/k^(9998/10000), {k, 1, Infinity})", //
        "ComplexInfinity");
    check("NSum(1/(k-1/3), {k, 1, Infinity})", //
        "ComplexInfinity");
  }

  /** The transform of the first terms doesn't show an infinite term behind them. */
  @Test
  public void testInfiniteTermOfOscillatingSeries() {
    check("NSum((-1)^k/(k-350)^2, {k, 1, Infinity})", //
        "ComplexInfinity");
    check("NSum((-1)^k/(k-420), {k, 1, Infinity})", //
        "ComplexInfinity");
    check("NSum(Cos(k)/(k-6000), {k, 1, Infinity})", //
        "ComplexInfinity");
    check("NSum((-1)^k/(Sqrt(k)-60), {k, 1, Infinity})", //
        "ComplexInfinity");
    // no index is a pole
    checkClose("NSum((-1)^k/(k-420), {k, 421, Infinity})", "-Log(2)", "10^-13");
    checkClose("NSum((-1)^k*(k-420)/((k-420)*k), {k, 1, Infinity})", "-Log(2)", "10^-13");
  }
}
