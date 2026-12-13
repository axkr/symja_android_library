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
}
