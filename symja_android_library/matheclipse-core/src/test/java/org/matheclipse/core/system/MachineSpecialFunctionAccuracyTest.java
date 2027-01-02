package org.matheclipse.core.system;

import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Order;
import org.junit.jupiter.api.Test;
import org.matheclipse.core.expression.DMath;

/**
 * Machine values of special functions which are rounded correctly. <code>SetPrecision(x, 20)</code>
 * shows the binary value of a machine number <code>x</code>, so a wrong last bit is visible.
 */
@Order(TestTags.LONG_RUNNING_FIRST)
public class MachineSpecialFunctionAccuracyTest extends ExprEvaluatorTestCase {

  @Test
  public void testArcTanh() {
    check("SetPrecision(ArcTanh(0.3), 20)", //
        "0.30951960420311175337");
    check("SetPrecision(ArcTanh(-0.7), 20)", //
        "-0.86730052769405308055");
    check("SetPrecision(ArcTanh(0.05), 20)", //
        "0.050041729278491271782");
  }

  @Test
  public void testSincAtMachineZero() {
    check("Sinc(0.0)", //
        "1.0");
    check("Sinc(0)", //
        "1");
  }

  @Test
  public void testCosIntegralNegative() {
    // Ci(-x) == Ci(x)+I*Pi
    check("SetPrecision(Re(CosIntegral(-1.5)), 20)", //
        "0.47035631719539988671");
    check("Im(CosIntegral(-1.5))", //
        "3.14159");
    check("SetPrecision(Re(CoshIntegral(-0.8)), 20)", //
        "0.51839998483339155833");
    check("Im(CoshIntegral(-0.8))", //
        "3.14159");
    check("SetPrecision(SinIntegral(1.3), 20)", //
        "1.1839580090760628561");
  }

  @Test
  public void testPolyLogSeries() {
    check("SetPrecision(PolyLog(3,-0.4), 20)", //
        "-0.38203710293930998043");
    check("SetPrecision(PolyLog(4,0.45), 20)", //
        "0.46397949403631344456");
  }

  @Test
  public void testNFractionalPrecision() {
    check("Precision(N(E,1/3))", //
        "0.3333333333333333");
    check("Precision(N(Pi,0.5))", //
        "0.5");
  }

  /** Next to a zero the machine value has the relative accuracy it has elsewhere. */
  @Test
  public void testHypergeometric0F1NextToZero() {
    // the reference values are 9.1917025976763194*10^-18, -1.6779089404709905*10^-18,
    // -1.1742293669704799*10^-17: the series, the asymptotic expansion and a half-integer parameter
    // with a closed form
    check("Map(Round(10^30*Hypergeometric0F1(N(#[[1]]),N(#[[2]])))&, {{9/4,-701335501724021/2^41}, "
        + "{9/4,-5177813478898345/2^38}, {3/2,-3125302502557517/2^39}})", //
        "{9191702597676,-1677908940471,-11742293669705}");
  }

  /**
   * The phase of a huge argument has more digits in front of its decimal point than a value next to
   * a zero elsewhere is calculated with.
   */
  @Test
  public void testHypergeometric0F1NextToZeroOfHugeArgument() {
    // the reference value is 4.2806938222944415*10^-43, at about -1.47*10^80
    check("Round(10^56*Hypergeometric0F1(1.5,N(-5599448196468665*2^214)))", //
        "42806938222944");
  }

  /** Below the first zero of the Bessel function nothing is next to a zero. */
  @Test
  public void testHypergeometric0F1OfLargeParameter() {
    check("Abs(Hypergeometric0F1(50.,-100.)-N(Hypergeometric0F1(50,-100),20)) < 10^(-14)", //
        "True");
    check("First(AbsoluteTiming(Do(Hypergeometric0F1(80.5,-1000.-k/10), {k,300}))) < 2", //
        "True");
  }

  /**
   * Next to a zero of a function the error of the argument is a large part of the value:
   * <code>N(f(x), p)</code> has <code>p</code> right digits all the same.
   */
  @Test
  public void testArbitraryPrecisionNextToZero() {
    // the reference values are those of a calculation with 50 more digits
    String equal = "Abs(N(f,22)/N(f,70)-1) < 10^(-21)";
    for (String f : new String[] { //
        "Hypergeometric0F1(9/4, -3189304614916277786/10^16)", //
        "Sin(31415926535897932385/10^19+1/3^50)", //
        "Cos(47123889803846898577/10^19/3+1/7^30)", //
        "Tan(6283185307179586477/10^18+1/3^45)", //
        "BesselJ(0, 552007811028631065/10^17+1/3^45)", //
        "BesselY(1, 219714132603101704/10^17+1/3^45)", //
        "AiryAi(-408794944413097062/10^17-1/3^45)", //
        "PolyGamma(0, 1461632144968362341/10^18+1/3^45)", //
        "Zeta(-4+1/3^45)", //
        "LogGamma(2-1/3^45)"}) {
      check("f = " + f + "; Abs(N(f,70)) < 10^(-14) && " + equal, //
          "True");
    }
    // Pi with 40 digits
    check("N(Sin(3141592653589793238462643383279502884197/10^39), 20)", //
        "1.6939937510582097494*10^-40");
    // the difference in a variable
    check("d = Pi-355/113; Abs(N(d,20)/N(d,60)-1) < 10^(-19)", //
        "True");
    // small without a zero nearby
    check("N({Erfc(29/3), BesselK(0,200/3)}, 20)/N({Erfc(29/3), BesselK(0,200/3)}, 60)-1 "
        + "// Abs // Max // #<10^(-19)&", //
        "True");
    // a value which is 0 stays 0
    check("N({UnitStep(-1/3), Im(1/3), Floor(1/3)}, 30)", //
        "{0,0,0}");
  }

  /** The guard digits cover the few digits a decaying function loses: one evaluation is enough. */
  @Test
  public void testArbitraryPrecisionOfDecayingFunctions() {
    check("Max(Table(Abs(N(f(23/3),30)/N(f(23/3),50)-1), {f,{Erfc,AiryAi,Sech}})) < 10^(-29)", //
        "True");
  }

  @Test
  public void testAiryOfModerateArgument() {
    // relative to the amplitude for negative arguments
    check("Max(Table(Abs(f(N(k/8))-N(f(k/8),30))/If(k<0,1/2,Abs(N(f(k/8),30))), "
        + "{f,{AiryAi,AiryAiPrime,AiryBi,AiryBiPrime}},"
        + "{k,{-95,-50,-9,-1,1,3,17,60,95}}))<10^(-14)", //
        "True");
    // an arbitrary precision series takes 45 ms for each value
    final long start = System.nanoTime();
    for (int i = 0; i < 400; i++) {
      DMath.airyAi(-10.0 + i / 20.0);
    }
    assertTrue(System.nanoTime() - start < 5_000_000_000L);
  }
}
