package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** Equations of rational powers of one variable with inexact numbers. */
public class PowerSumEquationTest extends ExprEvaluatorTestCase {
  @Test
  public void testComplexRoots() {
    check("Solve(x^3.5-3*x^0.5==60,x)", //
        "{{x->-0.789823+I*(-3.17711)},{x->-0.789823+I*3.17711},{x->3.30244}}");
    check("Solve(x^2.4+x==50,x)", //
        "{{x->-4.52871+I*(-2.74266)},{x->-4.52871+I*2.74266},{x->4.88969}}");
    check("NSolve(x^(7/2)+2*x^(1/2)==90,x)", //
        "{{x->-0.765161+I*(-3.50759)},{x->-0.765161+I*3.50759},{x->3.57298}}");
    check("Solve(x^2.5+(1.0+I)*x^0.5==4,x)", //
        "{{x->-1.37218+I*1.33927},{x->-1.07335+I*(-0.976725)},{x->1.51088+I*(-0.245018)}}");
  }

  @Test
  public void testRealDomain() {
    check("Solve(x^3.5-3*x^0.5==60,x,Reals)", //
        "{{x->3.30244}}");
  }

  @Test
  public void testRootAtZero() {
    check("Solve(x^1.5==2*x^0.5,x)", //
        "{{x->0.0},{x->2.0}}");
    check("Solve(x^(-0.5)+x==4.0,x)", //
        "{{x->0.0645677},{x->3.4626}}");
  }

  @Test
  public void testRootsAreInTheRightSector() {
    check("Module({f=x^2.4+x-50},Chop(f/.Solve(f==0,x),10^(-9)))", //
        "{0,0,0}");
  }
}
