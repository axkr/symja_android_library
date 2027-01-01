package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** Exact digits of tiny fractions, terminating series and steps of Newton iterations. */
public class ExactNumericStepsTest extends ExprEvaluatorTestCase {

  @Test
  public void testRealDigitsOfTinyFractions() {
    check("RealDigits(1/8^30000,2,4)", //
        "{{1,0,0,0},-89999}");
    check("RealDigits(1/7^9000,2,5)", //
        "{{1,1,0,1,1},-25266}");
  }

  @Test
  public void testTerminatingHypergeometricPFQ() {
    check("HypergeometricPFQ({-3/4,0,1/4,1/2},{1,1,1},1)", //
        "1");
    check("HypergeometricPFQ({-5/2,-2,3},{1,2},x)", //
        "1+15/2*x+15/4*x^2");
  }

  @Test
  public void testFindRootLineSearch() {
    check("FindRoot(x^3-2*x+2==0,{x,0})", //
        "{x->-1.76929}");
  }

  @Test
  public void testFindRootTrialPointAtPole() {
    // the first halved step ends exactly at the pole
    check("Check(FindRoot(2/x-6,{x,1}),messages)", //
        "{x->0.333333}");
  }

  @Test
  public void testFunctionExpandBetaOfLargeInteger() {
    check("FunctionExpand(Beta(a,5))", //
        "24/(a*(1+a)*(2+a)*(3+a)*(4+a))");
    check("FreeQ(FunctionExpand(Beta(a,5000)),Gamma)", //
        "False");
  }

  @Test
  public void testStepMonitorSeesTheHalvedSteps() {
    check("pts={}; FindRoot(ArcTan(x)+x/50,{x,4},StepMonitor:>AppendTo(pts,x))", //
        "{x->0.0}");
    // every step goes to a smaller absolute value of the function
    check("AllTrue(Differences(Abs(ArcTan(pts)+pts/50)),#<=0&)", //
        "True");
  }

  @Test
  public void testLineSearchWithOverflowingSquares() {
    // the square of the function value is beyond the largest machine number
    check("TimeConstrained(FindRoot(10^170*(x^2+1),{x,3}),5)", //
        "{x->1.47818*10^-8}");
    check("TimeConstrained(FindRoot(10^170*ArcTan(x),{x,3}),5)", //
        "{x->0.0}");
  }

  @Test
  public void testNSolveBothSidesOfAnExtremum() {
    check("NSolve(3*x^(x-2)==4^(x-1),x)", //
        "{{x->1.67053},{x->4.48991}}");
    check("NSolve(x^x==5^x/9,x)", //
        "{{x->-4.25648+I*(-0.951074)},{x->-4.25648+I*0.951074}}");
  }
}
