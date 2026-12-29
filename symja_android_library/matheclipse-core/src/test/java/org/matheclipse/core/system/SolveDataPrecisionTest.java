package org.matheclipse.core.system;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;

/**
 * Equations with numbers of more digits than machine numbers: the solutions have the digits which
 * the numbers determine, also if a variable got its value in an input before.
 */
public class SolveDataPrecisionTest extends ExprEvaluatorTestCase {

  @BeforeEach
  public void setVariable() {
    check("q=N(1/7,30);", "");
  }

  /** The largest difference from the solutions of the equations with <code>q=1/7</code>. */
  private void checkDigits(String equations, String variables, int solutions) {
    check("s=Solve(" + equations + "," + variables + ");", "");
    check("Length(s)", Integer.toString(solutions));
    check("Union(Flatten(Map(Precision(#[[2]])>27&,s,{2})))", "{True}");
    // the equations with 1/7 hold to 27 digits: N keeps the digits of the solutions
    check("AllTrue(Flatten(({" + equations.replace("==", "-(") + ")}/.q->1/7)/.s),Abs(#)<10^-27&)",
        "True");
  }

  @Test
  public void testPolynomial() {
    checkDigits("3*t==q", "t", 1);
    checkDigits("t^2==q", "t", 2);
    checkDigits("t^3+2*t==q", "t", 3);
    checkDigits("t^5-t==q", "t", 5);
    checkDigits("(t-1)*(t-q)*(t-3)==0", "t", 3);
  }

  @Test
  public void testRationalAndTranscendental() {
    checkDigits("1/t+t==q", "t", 2);
    checkDigits("Sqrt(t)+t==q", "t", 1);
    checkDigits("Exp(t)==q", "t", 1);
  }

  @Test
  public void testValues() {
    check("Solve(t^3+2*t==q,t,Reals)//InputForm", //
        "{{t->7.12477361279927924350148013737`30.0022*^-2}}");
    check("SolveValues(t^3+2*t==q,t,Reals)//InputForm", //
        "{7.12477361279927924350148013737`30.0022*^-2}");
    check("Precision(Solve(t^3+2*t==N(1/7,120),t)[[3,1,2]])>119", //
        "True");
    check("Solve({t+s==q,t-s==1},{t,s})//InputForm", //
        "{{t->5.714285714285714285714285714285`30.9031*^-1,s->-4.285714285714285714285714285715`30.7782*^-1}}");
  }

  /**
   * The data determine only half of the digits of a double root of an expanded polynomial: it stays
   * a machine number. A factor which is repeated has a simple root.
   */
  @Test
  public void testMultipleRoot() {
    check("Solve(t^2-2*q*t+q^2==0,t)//InputForm", //
        "{{t->0.14285714285714285`},{t->0.14285714285714285`}}");
    check("Solve((t-q)^2==0,t)//InputForm", //
        "{{t->1.42857142857142857142857142857`30*^-1},{t->1.42857142857142857142857142857`30*^-1}}");
  }

  /** The factors of a product are solved one by one: an exact factor has exact roots. */
  @Test
  public void testFactors() {
    check("Solve(t*(t-q)^2*(t-3)==0,t)//InputForm", //
        "{{t->0},{t->1.42857142857142857142857142857`30*^-1},"
            + "{t->1.42857142857142857142857142857`30*^-1},{t->3}}");
    check("SolveValues(5*t^2*(t-q)*(t^2+2)==0,t,Reals)//InputForm", //
        "{0,0,1.42857142857142857142857142857`30*^-1}");
    check("Solve(t*(t-q)*(t-3)==0,t,MaxRoots->1)//Length", //
        "1");
    // no exact number next to a machine number
    check("Solve(t*(t-0.5)*(t-3)==0,t)//InputForm", //
        "{{t->0.0`},{t->0.5`},{t->3.0`}}");
  }

  @Test
  public void testNSolve() {
    check("NSolve(t^3+2*t==q,t,Reals)//InputForm", //
        "{{t->7.12477361279927924350148013737`30.0022*^-2}}");
    check("NSolveValues(t^3+2*t==q,t,Reals)//InputForm", //
        "{7.12477361279927924350148013737`30.0022*^-2}");
    check("NSolve(t^3+2*t==q,t,Reals,WorkingPrecision->MachinePrecision)//InputForm", //
        "{{t->0.07124773612799279`}}");
    // the same root as for the machine number
    check("w=N(1/3,30);", "");
    check("{NSolve(Cos(t)==0.3333333333333333*t,t,Reals)}//InputForm", //
        "{{{t->-2.9381003939708124`},{t->-2.6631788833637784`},{t->1.1701209500026262`}}}");
    check("Abs(NSolve(Cos(t)==w*t,t,Reals)[[3,1,2]]-1.17012095000262605370604301185848`33)<10^-28", //
        "True");
  }

  /** Numbers with fewer digits than a machine number: the roots don't show more. */
  @Test
  public void testLowPrecision() {
    check("p=1.5`10;", "");
    check("{Solve(t^3+t==p,t,Reals),NSolve(t^3+t==p,t,Reals)}//InputForm", //
        "{{{t->8.612240997`10.2676*^-1}},{{t->8.612240997`10.2676*^-1}}}");
  }

  /** Another number of the input doesn't give digits to the roots of an equation without them. */
  @Test
  public void testMachineNumbersNextToPreciseNumber() {
    check("{N(1/7,30),Solve(t^3+t==0.3,t,Reals),NSolve(t^3+t==0.3,t,Reals),"
        + "Roots(t^2==0.25,t)}//InputForm", //
        "{1.42857142857142857142857142857`30*^-1,{{t->0.27841799032180997`}},"
            + "{{t->0.27841799032180997`}},t==-0.5`||t==0.5`}");
  }

  /** The lowest precision of the numbers decides. */
  @Test
  public void testMixedPrecision() {
    check("Solve(t^3+2*t==q+0.5,t,Reals)//InputForm", //
        "{{t->0.3069661367646322`}}");
    check("p=N(1/3,20);", "");
    check("Abs(Precision(Solve(p*t^3+2*t==q,t,Reals)[[1,1,2]])-22)<3", //
        "True");
  }

  /** The digits of a long literal are not rounded to the ones of a machine number. */
  @Test
  public void testLiteral() {
    check("Solve(t^3+t==1.5000000000000000000000000,t,Reals)//InputForm", //
        "{{t->8.6122409973957356873387877`26.2676*^-1}}");
  }

  /** The precision of the engine is the old one after the solution. */
  @Test
  public void testPrecisionIsSetBack() {
    check("{Length(Solve(t^3+t==q,t)),N(1/3)}//InputForm", //
        "{3,0.3333333333333333`}");
  }

  @Test
  public void testRootsAndReduce() {
    // the difference from the square root of 1/7, not only the number of digits shown
    check("r=Roots(t^2==q,t); {Precision(r[[2,2]])>29,Abs(r[[2,2]]-N(Sqrt(1/7),40))<10^-28}", //
        "{True,True}");
    check("Roots(t^3+2*t==q,t)[[3]]//InputForm", //
        "t==7.12477361279927924350148013737`30.0022*^-2");
    // a double root is one machine number
    check("r=Roots((t-q)^2==0,t); {Head(r),MachineNumberQ(r[[2]]),Abs(r[[2]]-1/7)<10^-15}", //
        "{Equal,True,True}");
    check("r=Reduce(t^2==q,t); {Precision(r[[2,2]])>29,Abs(r[[2,2]]-N(Sqrt(1/7),40))<10^-28}", //
        "{True,True}");
    check("Precision(NRoots(t^3+t==q,t)[[3,2]])>29", //
        "True");
  }

  @Test
  public void testNSolveParameterAndExpression() {
    // a root with a parameter is no number which could be refined
    check("x=N(1/3,30); NSolve(t^2==a*x,t)", //
        "{{t->-0.577350269189625764509148780502*Sqrt(a)},{t->0.577350269189625764509148780502*Sqrt(a)}}");
    // an expression is the equation expression == 0
    check("x=N(1/3,30); NSolve(t^2-x,t)", //
        "{{t->-0.577350269189625764509148780502},{t->0.577350269189625764509148780502}}");
    check("x=N(1/3,30); NSolveValues(t^2-x,t)", //
        "{-0.577350269189625764509148780502,0.577350269189625764509148780502}");
    // the condition is no equation
    check("x=N(1/3,30); NSolve(t^2==x&&t>0,t)", //
        "{{t->0.577350269189625764509148780502}}");
  }
}
