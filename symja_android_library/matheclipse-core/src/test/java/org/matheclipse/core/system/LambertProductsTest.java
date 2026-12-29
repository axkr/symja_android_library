package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * Equations with a product or quotient of a power of the variable and an exponential or logarithm.
 */
public class LambertProductsTest extends ExprEvaluatorTestCase {

  @Test
  public void testReduceProducts() {
    check("Reduce(t^2*E^t==1/5, t, Reals)", //
        "t==2*ProductLog(-1,-1/(2*Sqrt(5)))||t==2*ProductLog(-1/(2*Sqrt(5)))||t==2*ProductLog(\n" //
            + "1/(2*Sqrt(5)))");
    check("Reduce(t^2*E^t==4, t, Reals)", //
        "t==2*ProductLog(1)");
    check("Reduce(t^2*E^t==-4, t, Reals)", //
        "False");
    check("Reduce(3*t^2==E^(-t), t, Reals)", //
        "t==2*ProductLog(-1,-1/(2*Sqrt(3)))||t==2*ProductLog(-1/(2*Sqrt(3)))||t==2*ProductLog(\n" //
            + "1/(2*Sqrt(3)))");
    check("Reduce(t^3*E^t==5, t, Reals)", //
        "t==3*ProductLog(5^(1/3)/3)");
    check("Reduce(t^3*E^t==-1/2, t, Reals)", //
        "t==3*ProductLog(-1,-1/(3*2^(1/3)))||t==3*ProductLog(-1/(3*2^(1/3)))");
    check("Reduce(Sqrt(t)*E^t==3, t, Reals)", //
        "t==ProductLog(18)/2");
    check("Reduce(Sqrt(t)*E^t==-3, t, Reals)", //
        "False");
    check("Reduce(E^t/t^2==4, t, Reals)", //
        "t==-2*ProductLog(1/4)||t==-2*ProductLog(-1/4)||t==-2*ProductLog(-1,-1/4)");
    check("Reduce(t^2*E^t==4*t, t, Reals)", //
        "t==0||t==ProductLog(4)");
    check("Reduce(t^2*3^t==1/20, t, Reals)", //
        "t==(2*ProductLog(-1,-Log(3)/(4*Sqrt(5))))/Log(3)||t==(2*ProductLog(-Log(3)/(4*Sqrt(\n" //
            + "5))))/Log(3)||t==(2*ProductLog(Log(3)/(4*Sqrt(5))))/Log(3)");
  }

  @Test
  public void testReduceLogarithms() {
    check("Reduce(Log(t)/t==1/4, t, Reals)", //
        "t==E^(-ProductLog(-1/4))||t==E^(-ProductLog(-1,-1/4))");
    check("Reduce(Log(t)/t==1/E, t, Reals)", //
        "t==E");
    check("Reduce(Log(t)/t==2, t, Reals)", //
        "False");
    check("Reduce(Log(t)/t^2==1/8, t, Reals)", //
        "t==E^(-ProductLog(-1/4)/2)||t==E^(-ProductLog(-1,-1/4)/2)");
    check("Reduce(t^2*Log(2*t)==-1/20, t, Reals)", //
        "False");
    check("Reduce(Log(4/t)==5*t, t, Reals)", //
        "t==4/E^ProductLog(20)");
    check("Reduce(Log(7/Log(t))==3*Log(t), t, Reals)", //
        "t==E^(7/E^ProductLog(21))");
  }

  @Test
  public void testReduceInequalities() {
    check("Reduce(t^2*E^t>1/3, t, Reals)", //
        "(t>2*ProductLog(-1,-1/(2*Sqrt(3)))&&t<2*ProductLog(-1/(2*Sqrt(3))))||t>2*ProductLog(\n" //
            + "1/(2*Sqrt(3)))");
    check("Reduce(Log(t)/t>1/4, t, Reals)", //
        "t>E^(-ProductLog(-1/4))&&t<E^(-ProductLog(-1,-1/4))");
  }

  @Test
  public void testSolveLogarithms() {
    check("Solve(Log(4/t)==5*t, t)", //
        "{{t->ProductLog(20)/5}}");
    check("Solve(Log(c/t)==d*t, t)", //
        "{{t->ProductLog(c*d)/d}}");
    check("Solve(t*Log(4/t)==1/2, t)", //
        "{{t->4*E^ProductLog(-1/8)},{t->4*E^ProductLog(-1,-1/8)}}");
    check("Solve(Log(7/Log(t))==3*Log(t), t)", //
        "{{t->E^(7/E^ProductLog(21))}}");
    check("Solve(1/t+3*Log(t)==1, t)", //
        "{{t->1},{t->E^(1/3+ProductLog(-1,-1/(3*E^(1/3))))}}");
    check("Solve(1-t+3*t*Log(t)==0, t)", //
        "{{t->E^(1/3+ProductLog(-1,-1/(3*E^(1/3))))},{t->1}}");
  }

  @Test
  public void testMaximizeWithLowerBranch() {
    check("N(Maximize({t-t^2+t^2*Log(t), 0<t<=1}, t))", //
        "{0.101816,{t->0.284668}}");
  }

  /** A power with a positive base has no zero, and the other factor none where it is defined. */
  @Test
  public void testSolveFactorsWithoutZeros() {
    check("Solve(E^(2/t)*t==0, t)", //
        "{}");
    check("Solve(3^t/t^3==0, t)", //
        "{}");
    check("Solve(E^(1/t)*(t-5)==0, t)", //
        "{{t->5}}");
    check("Solve(E^t*t*(t+4)==0, t)", //
        "{{t->-4},{t->0}}");
  }

  /** <code>Log(c/t)</code> and <code>-Log(t/c)</code> differ for a negative argument. */
  @Test
  public void testSolveReciprocalLogarithms() {
    check("Solve(Log(1/t)==Log(t), t)", //
        "{{t->-1},{t->1}}");
    check("Solve(3*Log(5/t)==3*Log(t/5), t)", //
        "{{t->-5},{t->5}}");
  }

  /** <code>Sqrt(t)</code> isn't real for a negative root. */
  @Test
  public void testReduceFractionalPowers() {
    check("Reduce(Sqrt(t)*E^t==-3*t^(3/2), t, Reals)", //
        "t==0");
    check("Reduce(Sqrt(t)*E^t==1/2*t^(5/2), t, Reals)", //
        "t==0");
    check("Reduce(E^t/Sqrt(t)==4*t^(1/2), t, Reals)", //
        "t==-ProductLog(-1/4)||t==-ProductLog(-1,-1/4)");
  }
}
