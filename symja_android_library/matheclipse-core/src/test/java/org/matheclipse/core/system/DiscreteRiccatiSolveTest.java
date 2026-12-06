package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** The stabilizing solution of the discrete-time algebraic Riccati equation. */
public class DiscreteRiccatiSolveTest extends ExprEvaluatorTestCase {

  /** The residual of the equation, rounded to 0 if it is small. */
  private static final String RESIDUAL =
      "Chop(Transpose(ra).rx.ra - rx - (Transpose(ra).rx.rb + rp)"
          + ".Inverse(rr + Transpose(rb).rx.rb).(Transpose(rb).rx.ra + Transpose(rp)) + rq, 10^-9)";

  /** The largest absolute value of the eigenvalues of the closed loop matrix. */
  private static final String RADIUS =
      "Max(Abs(Eigenvalues(ra - rb.Inverse(rr + Transpose(rb).rx.rb)"
          + ".(Transpose(rb).rx.ra + Transpose(rp)))))";

  @Test
  public void testScalarEquation() {
    // x^2 - 10*x - 2 == 0 for a = 3, b = 1, q = 2, r = 1
    check("DiscreteRiccatiSolve({{{3}}, {{1}}}, {{{2.0}}, {{1}}}) - N({{5 + Sqrt(27)}}) // Chop", //
        "{{0}}");
    // 16*x^2 - 7*x - 12 == 0 for a = -1/2, b = 2, q = 1, r = 3
    check("DiscreteRiccatiSolve({{{-0.5}}, {{2}}}, {{{1}}, {{3}}}) - N({{(7 + Sqrt(817))/32}}) // Chop", //
        "{{0}}");
  }

  @Test
  public void testUnstableSystem() {
    check("ra = {{1.2, 0.5}, {0, 0.8}}; rb = {{0}, {1}}; rq = IdentityMatrix(2); rr = {{2}}; "
        + "rp = {{0}, {0}}; rx = DiscreteRiccatiSolve({ra, rb}, {rq, rr}); "
        + "{" + RESIDUAL + ", " + RADIUS + " < 1, rx == Transpose(rx)}", //
        "{{{0,0},{0,0}},True,True}");
  }

  @Test
  public void testCrossWeight() {
    check("ra = {{0.9, 1}, {0, 1.1}}; rb = {{1}, {0.5}}; rq = {{2, 0}, {0, 1}}; rr = {{1}}; "
        + "rp = {{0.3}, {0.1}}; rx = DiscreteRiccatiSolve({ra, rb}, {rq, rr, rp}); "
        + "{" + RESIDUAL + ", " + RADIUS + " < 1}", //
        "{{{0,0},{0,0}},True}");
  }

  @Test
  public void testStabilizingAmongSeveralSolutions() {
    // without a state weight 0 solves the equation too, but doesn't stabilize a = 4
    check("DiscreteRiccatiSolve({{{4.0}}, {{1}}}, {{{0}}, {{1}}}) - {{15}} // Chop", //
        "{{0}}");
  }

  @Test
  public void testSingularMatrices() {
    // a nilpotent state matrix and a zero input weight
    check("ra = {{0, 1.0}, {0, 0}}; rb = {{1}, {2}}; rq = IdentityMatrix(2); rr = {{0}}; "
        + "rp = {{0}, {0}}; rx = DiscreteRiccatiSolve({ra, rb}, {rq, rr}); "
        + "{" + RESIDUAL + ", " + RADIUS + " < 1}", //
        "{{{0,0},{0,0}},True}");
  }

  @Test
  public void testComplexMatrices() {
    check("ca = {{0.6 - I, 0.3}, {0.2 I, 0.4}}; cb = {{1.0}, {-I}}; cq = {{1, I/4}, {-I/4, 2}}; "
        + "cr = {{2}}; cx = DiscreteRiccatiSolve({ca, cb}, {cq, cr}); "
        + "{Chop(ConjugateTranspose(ca).cx.ca - cx - ConjugateTranspose(ca).cx.cb"
        + ".Inverse(cr + ConjugateTranspose(cb).cx.cb).ConjugateTranspose(cb).cx.ca + cq, 10^-9), "
        + "Chop(cx - ConjugateTranspose(cx)), "
        + "Max(Abs(Eigenvalues(ca - cb.Inverse(cr + ConjugateTranspose(cb).cx.cb)"
        + ".ConjugateTranspose(cb).cx.ca))) < 1}", //
        "{{{0,0},{0,0}},{{0,0},{0,0}},True}");
  }

  @Test
  public void testLargerSystem() {
    check("SeedRandom(31); ra = RandomReal({-1, 1}, {12, 12}); rb = RandomReal({-1, 1}, {12, 3}); "
        + "rq = IdentityMatrix(12); rr = 2*IdentityMatrix(3); rp = ConstantArray(0, {12, 3}); "
        + "rx = DiscreteRiccatiSolve({ra, rb}, {rq, rr}); "
        + "{Max(Abs(Flatten(" + RESIDUAL + "))), " + RADIUS + " < 1}", //
        "{0,True}");
  }

  @Test
  public void testNoStabilizingSolution() {
    // an unstable mode which the input doesn't reach
    check("DiscreteRiccatiSolve({{{1.5}}, {{0.0}}}, {{{1.0}}, {{1.0}}})", //
        "DiscreteRiccatiSolve({{{1.5}},{{0.0}}},{{{1.0}},{{1.0}}})");
    check("Check(DiscreteRiccatiSolve({{{1.5}}, {{0.0}}}, {{{1.0}}, {{1.0}}}), failed, "
        + "{DiscreteRiccatiSolve::nosol})", //
        "failed");
    // an uncontrollable mode on the unit circle
    check("Check(DiscreteRiccatiSolve({{{-1.0, 0}, {0, 0.2}}, {{0}, {1}}}, {{{1, 0}, {0, 1}}, {{1}}}), "
        + "failed, {DiscreteRiccatiSolve::ncsol})", //
        "failed");
    // closed loop eigenvalues on the unit circle
    check("Check(DiscreteRiccatiSolve({{{0.5}}, {{1.0}}}, {{{-2.0}}, {{1.0}}}), failed, "
        + "{DiscreteRiccatiSolve::ncsol})", //
        "failed");
    check("Check(DiscreteRiccatiSolve({{{1.0}}, {{1.0}}}, {{{0.0}}, {{1.0}}}), failed, "
        + "{DiscreteRiccatiSolve::ncsol})", //
        "failed");
  }

  @Test
  public void testExactScalarEquation() {
    check("DiscreteRiccatiSolve({{{3}}, {{1}}}, {{{2}}, {{1}}})", //
        "{{5+3*Sqrt(3)}}");
    // with a cross weight the root of x^2 - 2*x - 3/4 == 0
    check("DiscreteRiccatiSolve({{{2}}, {{1}}}, {{{1}}, {{1}}, {{1/2}}}) - {{(2 + Sqrt(7))/2}} // Simplify", //
        "{{0}}");
    // the input doesn't reach the stable state
    check("DiscreteRiccatiSolve({{{1/2}}, {{0}}}, {{{3}}, {{1}}})", //
        "{{4}}");
    check("Check(DiscreteRiccatiSolve({{{3}}, {{0}}}, {{{2}}, {{1}}}), failed, "
        + "{DiscreteRiccatiSolve::nosol})", //
        "failed");
    check("Check(DiscreteRiccatiSolve({{{1/2}}, {{1}}}, {{{-2}}, {{1}}}), failed, "
        + "{DiscreteRiccatiSolve::ncsol})", //
        "failed");
  }

  @Test
  public void testArbitraryPrecision() {
    check("rx = DiscreteRiccatiSolve({{{3`30}}, {{1}}}, {{{2}}, {{1}}}); "
        + "{Precision(rx), Chop(rx - N({{5 + 3*Sqrt(3)}}, 30), 10^-28)}", //
        "{30,{{0}}}");
    check("ra = {{3`25, 0}, {0, 1/2}}; rb = {{1}, {1}}; rq = {{2, 0}, {0, 1}}; rr = {{1}}; "
        + "rp = {{0}, {0}}; rx = DiscreteRiccatiSolve({ra, rb}, {rq, rr}); "
        + "{Precision(rx), " + RESIDUAL.replace("10^-9", "10^-22") + "}", //
        "{25,{{0,0},{0,0}}}");
    // a machine number gives a machine solution
    check("Precision(DiscreteRiccatiSolve({{{3`30}}, {{1.0}}}, {{{2}}, {{1}}}))", //
        "16");
  }

  @Test
  public void testArbitraryPrecisionWithZeroEntries() {
    // the decoupled states give a solution with exact zeros
    check("rx = DiscreteRiccatiSolve({{{0.5`30, 0}, {0, 1/4}}, {{1}, {0}}}, {IdentityMatrix(2), {{1}}}); "
        + "{Precision(rx), Chop(rx - {{(1 + Sqrt(65))/8, 0}, {0, 16/15}}, 10^-28)}", //
        "{30,{{0,0},{0,0}}}");
  }

  @Test
  public void testArbitraryPrecisionWithoutSymmetry() {
    // a state weight which isn't symmetric gives a solution which isn't either
    check("ra = {{1/2, 1}, {0, 1/2}}; rb = {{0}, {1}}; rq = N({{1, 2}, {0, 1}}, 30); rr = {{1}}; "
        + "rp = {{0}, {0}}; rx = DiscreteRiccatiSolve({ra, rb}, {rq, rr}); "
        + "{Precision(rx), " + RESIDUAL.replace("10^-9", "10^-27") + "}", //
        "{30,{{0,0},{0,0}}}");
    check("ca = 1/2`30 + I/3; cx = DiscreteRiccatiSolve({{{ca}}, {{1}}}, {{{1 + I}}, {{1}}})[[1, 1]]; "
        + "{Precision(cx), Chop(Conjugate(ca)*cx*ca - cx - Conjugate(ca)*cx*cx*ca/(1 + cx) + 1 + I, "
        + "10^-27)}", //
        "{30,0}");
    // the machine solution has the same accuracy
    check("ra = {{0.5, 1}, {0, 0.5}}; rb = {{0}, {1}}; rq = {{1, 2}, {0, 1}}; rr = {{1}}; "
        + "rp = {{0}, {0}}; rx = DiscreteRiccatiSolve({ra, rb}, {rq, rr}); "
        + RESIDUAL.replace("10^-9", "10^-13"), //
        "{{0,0},{0,0}}");
  }

  @Test
  public void testWeaklyControllableState() {
    // an unstable state which the input reaches only weakly needs a large weight
    check("rx = DiscreteRiccatiSolve({{{1.5}}, {{1.0*10^-6}}}, {{{1.0}}, {{1}}}); "
        + "c1 = 5/4 + 10^-12; Chop(rx[[1, 1]]/N((c1 + Sqrt(c1^2 + 4*10^-12))/(2*10^-12)) - 1, 10^-9)", //
        "0");
    // the input doesn't reach it at all
    check("Check(DiscreteRiccatiSolve({{{1.5}}, {{0.0}}}, {{{1.0}}, {{1}}}), failed, "
        + "{DiscreteRiccatiSolve::nosol})", //
        "failed");
  }

  @Test
  public void testMessages() {
    check("Check(DiscreteRiccatiSolve({{{0.5}}, {{1.0}}}, {{{1}}, {{1}}}, Foo -> 1), failed, "
        + "{DiscreteRiccatiSolve::optx})", //
        "failed");
    check("Check(DiscreteRiccatiSolve({{{0.5}}, {{1.0}}}, Method -> Automatic), failed, "
        + "{DiscreteRiccatiSolve::argr})", //
        "failed");
    check("Check(DiscreteRiccatiSolve({{{0.5}}, {1.0}}, {{{1}}, {{1}}}), failed, "
        + "{DiscreteRiccatiSolve::matrix})", //
        "failed");
    check("Check(DiscreteRiccatiSolve({{{0.5}}, {{1.0}}}, {{{1}}, {{1}}, {1}}), failed, "
        + "{DiscreteRiccatiSolve::matrix})", //
        "failed");
    // an entry beyond the range of machine numbers stays unevaluated without a message
    check("Head(Check(DiscreteRiccatiSolve({{{0.5}}, {{1`30*^400}}}, {{{1}}, {{1}}}), failed))", //
        "DiscreteRiccatiSolve");
  }

  @Test
  public void testExactUnitModulus() {
    // the golden ratio minus its inverse is 1
    check("Check(DiscreteRiccatiSolve({{{(1 + Sqrt(5))/2 - 2/(1 + Sqrt(5))}}, {{0}}}, {{{1}}, {{1}}}), "
        + "failed, {DiscreteRiccatiSolve::ncsol})", //
        "failed");
  }

  @Test
  public void testNumericEntriesAndSparseArrays() {
    check("DiscreteRiccatiSolve({{{Pi/4}}, {{1}}}, {{{E}}, {{1.0}}}) "
        + "- {{N((E - 1 + Pi^2/16 + Sqrt((1 - Pi^2/16 - E)^2 + 4*E))/2)}} // Chop", //
        "{{0}}");
    check("DiscreteRiccatiSolve({SparseArray({{0.5, 0}, {0, 0.25}}), {{1}, {0}}}, "
        + "{IdentityMatrix(2), {{1}}}) - {{N((1 + Sqrt(65))/8), 0}, {0, 16/15}} // Chop", //
        "{{0,0},{0,0}}");
  }

  @Test
  public void testOptions() {
    check("Options(DiscreteRiccatiSolve)", //
        "{Method->Automatic}");
    check("DiscreteRiccatiSolve({{{3}}, {{1}}}, {{{2.0}}, {{1}}}, Method -> Automatic) - N({{5 + Sqrt(27)}}) // Chop", //
        "{{0}}");
  }

  @Test
  public void testUnevaluated() {
    // exact matrices of more than one state
    check("DiscreteRiccatiSolve({{{1, 1}, {0, 1}}, {{0}, {1}}}, {{{1, 0}, {0, 1}}, {{1}}})", //
        "DiscreteRiccatiSolve({{{1,1},{0,1}},{{0},{1}}},{{{1,0},{0,1}},{{1}}})");
    check("rx = N(DiscreteRiccatiSolve({{{1, 1}, {0, 1}}, {{0}, {1}}}, {{{1, 0}, {0, 1}}, {{1}}})); "
        + "ra = {{1, 1}, {0, 1}}; rb = {{0}, {1}}; rq = IdentityMatrix(2); rr = {{1}}; rp = {{0}, {0}}; "
        + RESIDUAL, //
        "{{0,0},{0,0}}");
    // a symbolic entry
    check("DiscreteRiccatiSolve({{{s}}, {{1.0}}}, {{{1}}, {{1}}})", //
        "DiscreteRiccatiSolve({{{s}},{{1.0}}},{{{1}},{{1}}})");
    // the state matrix isn't square, the input weight has the wrong size
    check("DiscreteRiccatiSolve({{{1, 2}}, {{1.0}}}, {{{1}}, {{1}}})", //
        "DiscreteRiccatiSolve({{{1,2}},{{1.0}}},{{{1}},{{1}}})");
    check("DiscreteRiccatiSolve({{{0.5}}, {{1}}}, {{{1}}, {{1, 0}, {0, 1}}})", //
        "DiscreteRiccatiSolve({{{0.5}},{{1}}},{{{1}},{{1,0},{0,1}}})");
    // the cross weight has the wrong size
    check("DiscreteRiccatiSolve({{{0.5}}, {{1}}}, {{{1}}, {{1}}, {{1, 2}}})", //
        "DiscreteRiccatiSolve({{{0.5}},{{1}}},{{{1}},{{1}},{{1,2}}})");
    check("DiscreteRiccatiSolve({{{0.5}}, {{1}}}, {{{1}}})", //
        "DiscreteRiccatiSolve({{{0.5}},{{1}}},{{{1}}})");
    check("DiscreteRiccatiSolve({{{0.5}}, {{1}}}, {{{1}}, {{1}}}, y)", //
        "DiscreteRiccatiSolve({{{0.5}},{{1}}},{{{1}},{{1}}},y)");
    check("DiscreteRiccatiSolve(f({{0.5}}, {{1}}), {{{1}}, {{1}}})", //
        "DiscreteRiccatiSolve(f({{0.5}},{{1}}),{{{1}},{{1}}})");
    check("DiscreteRiccatiSolve({{{0.5}}, {{1}}})", //
        "DiscreteRiccatiSolve({{{0.5}},{{1}}})");
  }
}
