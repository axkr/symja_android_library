package org.matheclipse.core.system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Limits on branch cuts, of <code>Arg</code> at a zero, next to poles which come closer, and of regularized Gamma and Beta functions of growing parameters.
 */
public class LimitsAtCutsAndGrowingParametersTest extends ExprEvaluatorTestCase {

  @Test
  public void testArcCoshOnTheCut() {
    check("Limit(ArcCosh(-1+I*t),t->0,Direction->\"FromBelow\")", //
        "-I*Pi");
    check("Limit(ArcCosh(-1+I*t),t->0,Direction->\"FromAbove\")", //
        "I*Pi");
    check("Limit(ArcCosh(-1+I*t),t->0)", //
        "Indeterminate");
    check("Limit(ArcCosh(-3+I*t),t->0,Direction->\"FromBelow\")", //
        "-I*Pi+ArcCosh(3)");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testArg() {
    // the direction from which t comes to 0 decides
    check("Limit(Arg(t),t->0,Direction->I)", //
        "-Pi/2");
    check("Limit(Arg(t),t->0,Direction->-I)", //
        "Pi/2");
    check("Limit(Arg(t),t->0,Direction->1+I)", //
        "-3/4*Pi");
    check("Limit(Arg(t^2+I*t^3),t->0)", //
        "0");
    check("Limit(Tan(Arg(2+I*t))/t,t->0)", //
        "1/2");
  }

  @Test
  public void testPolesTowardsInfinity() {
    check("Limit(Exp(-t)*Sec(Sqrt(t)),t->Infinity)", //
        "Indeterminate");
    check("Limit(Csc(Sqrt(t))/t^2,t->Infinity)", //
        "Indeterminate");
  }

  @Test
  public void testRegularizedGammaAndBeta() {
    check("Limit(GammaRegularized(n,n),n->Infinity)", //
        "1/2");
    check("Limit(GammaRegularized(n,3*n),n->Infinity)", //
        "0");
    check("Limit(GammaRegularized(n,n/3),n->Infinity)", //
        "1");
    check("Limit(GammaRegularized(n,n-Sqrt(n)),n->Infinity)", //
        "Erfc(-1/Sqrt(2))/2");
    check("N(Limit(GammaRegularized(n,n-Sqrt(n)),n->Infinity))-N(GammaRegularized(10^6,10^6-10^3))<10^-2", //
        "True");
    check("Limit(BetaRegularized(1/2,n,n),n->Infinity)", //
        "1/2");
    check("Limit(BetaRegularized(1/4,n,2*n),n->Infinity)", //
        "0");
    check("Limit(BetaRegularized(1/2,n,2*n),n->Infinity)", //
        "1");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testConstantBesideAlternatingTerm() {
    check("Limit(5+(-1)^n*2^n/(2*n)!,n->Infinity)", //
        "5");
    check("Limit(3+(-1)^n/n,n->Infinity)", //
        "3");
    check("Limit(3+(-1)^n,n->Infinity)", //
        "Indeterminate");
  }

  @Test
  public void testJointLimits() {
    check("Limit(t*s*Csc(t)*Csc(s),{t,s}->{0,0})", //
        "1");
    check("Limit(t^5*s/(t^10+s^2),{t,s}->{0,0})", //
        "Indeterminate");
    check("Limit(t^7*s/(t^10+s^2),{t,s}->{0,0})", //
        "0");
  }
}
