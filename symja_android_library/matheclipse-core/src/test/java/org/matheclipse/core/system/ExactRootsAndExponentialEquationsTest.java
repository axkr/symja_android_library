package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * Real solutions of exponential equations, exact roots in recurrences and series of large powers.
 */
public class ExactRootsAndExponentialEquationsTest extends ExprEvaluatorTestCase {

  @Test
  public void testBothSignsOfRealSolutions() {
    check("Solve(E^(-x^2)==x^2, x, Reals)", //
        "{{x->-Sqrt(ProductLog(1))},{x->Sqrt(ProductLog(1))}}");
    check("Solve(x^2+Log(x^2)==0, x, Reals)", //
        "{{x->-1/E^(ProductLog(1)/2)},{x->E^(-ProductLog(1)/2)}}");
    check("Solve(E^(-x^2)==x^2&&x<0, x)", //
        "{{x->-Sqrt(ProductLog(1))}}");
    check("Reduce(x^2*E^(x^2)==3, x, Reals)", //
        "x==-Sqrt(ProductLog(3))||x==Sqrt(ProductLog(3))");
  }

  @Test
  public void testLinearFactorTimesExponential() {
    check("Solve((4-x)*E^x==4, x, Reals)", //
        "{{x->0},{x->4+ProductLog(-4/E^4)}}");
    check("SolveValues(2*x+2*E^x*x-E^x*x^2==0, x, Reals)", //
        "{0,2+ProductLog(2/E^2)}");
    check("Solve(x*E^x/(E^x-1)==3, x, Reals)", //
        "{{x->3+ProductLog(-3/E^3)}}");
    check("Reduce((1-x)*E^x==1, x, Reals)", //
        "x==0");
    check("Reduce((1-x)*E^x==2, x, Reals)", //
        "False");
    check("Solve(x/(E^x-1)==1, x, Reals)", //
        "{}");
  }

  @Test
  public void testMaximumInside() {
    check("Maximize({x^2/(1+E^x),x>0}, x)", //
        "{(2+ProductLog(2/E^2))^2/(1+E^(2+ProductLog(2/E^2))),{x->2+ProductLog(2/E^2)}}");
    check("Maximize({x^3/(E^x-1),x>0}, x)", //
        "{(3+ProductLog(-3/E^3))^3/(-1+E^(3+ProductLog(-3/E^3))),{x->3+ProductLog(-3/E^3)}}");
  }

  @Test
  public void testTrigonometricEquationWithoutMachineNumbers() {
    check("Solve(Sin(x)^5+Sin(x)==1/2&&0<x<1, x)", //
        "{{x->2*ArcTan(Root(1-4*#1+5*#1^2-16*#1^3+10*#1^4-88*#1^5+10*#1^6-16*#1^7+5*#1^8-\n" //
            + "4*#1^9+#1^10&,1,0))}}");
  }

  @Test
  public void testRecurrenceWithRootObjects() {
    check("RSolve({a(n+5)==a(n+1)+a(n),a(0)==5,a(1)==0,a(2)==0,a(3)==0,a(4)==4}, a(n), n)", //
        "{{a(n)->Root(-1-#1+#1^5&,1,0)^n+Root(-1-#1+#1^5&,2,0)^n+Root(-1-#1+#1^5&,3,0)^n+Root(-\n" //
            + "1-#1+#1^5&,4,0)^n+Root(-1-#1+#1^5&,5,0)^n}}");
    check("FreeQ(RSolve(a(n)==a(n-1)+a(n-5)+a(n-7), a(n), n), _Real|_Complex)", //
        "True");
    check("sol=RSolve({a(n)==a(n-2)+a(n-3)+a(n-6),a(0)==1,a(1)==0,a(2)==2,a(3)==3,a(4)==2,a(5)==5}, a(n), n);Table(Round(Re(N(a(n)/.sol[[1]]/.n->k))),{k,0,9})", //
        "{1,0,2,3,2,5,6,7,13,16}");
  }

  @Test
  public void testSeriesOfLargePowers() {
    check("Series((1-t^10)^3000000000, {t,0,11})", //
        "1-3000000000*t^10+O(t)^12");
    check("(1+t+O(t)^3)^5000000000", //
        "1+5000000000*t+12499999997500000000*t^2+O(t)^3");
    check("Series(t^(-10^10), {t,0,3})", //
        "1/(t+O(t)^4)^10000000000");
  }
}
