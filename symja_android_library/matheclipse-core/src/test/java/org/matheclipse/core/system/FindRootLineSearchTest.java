package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * <code>FindRoot</code> from a complex start value: a Newton step which doesn't decrease the
 * residual enough is halved, so a far start which overshoots the region of convergence still
 * reaches the root.
 */
public class FindRootLineSearchTest extends ExprEvaluatorTestCase {

  @Test
  public void testOvershootingNewtonSteps() {
    // the full Newton steps of ArcTan(z) from |z| > 1.39 grow without bound
    check("Chop(z/.FindRoot(ArcTan(z),{z,2+I/10}))", //
        "0");
    check("Chop(z/.FindRoot(ArcTan(z-1)+z/10,{z,4+I/5}))", //
        "0.908863");
  }

  @Test
  public void testDampedSystemSteps() {
    // the full Newton steps from v == 5 settle away from the root; the capped steps damped by the
    // line search on the merit reach it
    check("FindRoot({u*Exp(v)+v==4, u^2+Exp(-v)==3}, {{u,-1},{v,5}})", //
        "{u->1.58609,v->0.725034}");
    check("Chop({u*Exp(v)+v-4, u^2+Exp(-v)-3} /. "
        + "FindRoot({u*Exp(v)+v==4, u^2+Exp(-v)==3}, {{u,-1},{v,5}}))", //
        "{0,0}");
    // a badly scaled system, which the damped steps solve in a few steps
    check("Chop({2400^4-w^4-1.77*^-6*q, w^2-s^2+2454*(w-s)-0.2319*q, s-320-8.164*^-8*q} /. "
        + "FindRoot({2400^4-w^4-1.77*^-6*q==0, w^2-s^2+2454*(w-s)-0.2319*q==0, "
        + "s-320-8.164*^-8*q==0}, {{w,2400},{s,1},{q,1}}), 0.01)", //
        "{0,0,0}");
  }

  @Test
  public void testFullStepsAfterDampedSteps() {
    // the damped steps don't reach the root of this badly scaled system, the full steps from the
    // start value do
    check("FindRoot({Exp(x)-1.0*^8*y==0, x*y-2==0}, {{x,1},{y,1}})", //
        "{x->16.32135,y->0.122539}");
    // the monitor sees only the steps of the run whose point is reported: no more than the
    // iterations of one run and the reported point
    check("Length(Reap(FindRoot({Sin(x)+y^2+3==0, x-y==0}, {{x,1},{y,1}}, "
        + "StepMonitor :> Sow(1)))[[2,1]]) <= 101", //
        "True");
  }

  @Test
  public void testCappedStepsFromComplexStart() {
    // the first Newton step from a complex start is 10^5 long; capped to 10 times the size of the
    // point, the halvings reach a point whose value doesn't overflow
    check("Chop(x/.FindRoot(Exp(x)==10^5, {x, 0.5+0.25*I}))", //
        "11.51293");
  }

  @Test
  public void testComplexStartWithZeroImaginaryPart() {
    // 1.0+0.0*I is a complex start value, the search is in complex arithmetic
    check("FindRoot(Exp(x)==10^5, {x, 2.0+0.0*I})", //
        "{x->11.51293}");
    check("FindRoot(x^3==27, {x, 1.0+0.0*I})", //
        "{x->3.0}");
    // a held start value which evaluates to a real number is real
    check("FindRoot(x^2==2, {x, Abs(3+4*I)})", //
        "{x->1.41421}");
  }

  @Test
  public void testSingularJacobian() {
    // a horizontal tangent at the start: FindRoot::jsing and the point
    check("FindRoot(x^3==27, {x, 0})", //
        "{x->0.0}");
    check("FindRoot(x^4==5, {x, 0.0+0.0*I})", //
        "{x->0.0}");
    check("FindRoot({x^2+y^2==2, x*y==1}, {{x,0},{y,0}})", //
        "{x->0.0,y->0.0}");
    // the point isn't refined to a higher working precision
    check("FindRoot(x^3==27, {x, 0}, WorkingPrecision->30)", //
        "{x->0.0}");
    // a start value which is a multiple root
    check("FindRoot(x^3-3*x+2==0, {x, 1})", //
        "{x->1.0}");
  }

  @Test
  public void testSingularJacobianIsNoRootOfSolve() {
    // the slope of the function underflows with it far out: no root
    check("Solve(5.0/(E^x*(1.0+E^(-x))^2)==0, x)", //
        "Solve(5.0/(E^x*(1.0+E^(-x))^2)==0,x)");
    // the numeric search of Solve stops at the singular point and gives no root
    check("Maximize({4.0/(1.0+E^(-x))-4.0, x>0}, x)", //
        "Maximize({-4.0+4.0/(1.0+E^(-x)),x>0},x)");
  }
}
