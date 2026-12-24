package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * A machine number like <code>1.5</code> in the input sets the precision of the engine for the
 * whole input. A number with a precision of its own must keep its digits in the products, quotients
 * and sums next to it.
 */
public class OwnPrecisionNextToMachineNumbersTest extends ExprEvaluatorTestCase {

  @Test
  public void testRealNumber() {
    check("x=N(1/3,30);", "");
    check("{1.5,2*x,x/7}", //
        "{1.5,0.666666666666666666666666666667,0.047619047619047619047619047619}");
    check("{1.5,x*x,x*Pi}", //
        "{1.5,0.111111111111111111111111111111,1.04719755119659774615421446109}");
    check("{1.5,{x,x}.{1/7,2}}", //
        "{1.5,0.714285714285714285714285714286}");
    check("{1.5,Precision(2*x),Precision(x*(1+2*I))}", //
        "{1.5,30,30}");
    // the machine number itself decides the precision of its product
    check("{1.5,1.5*x}", //
        "{1.5,0.5}");
  }

  @Test
  public void testComplexNumber() {
    check("x=N(1/3,30);z=N(1/3+I/7,30);", "");
    check("{1.5,2*z}", //
        "{1.5,0.666666666666666666666666666667+I*0.285714285714285714285714285714}");
    check("{1.5,x*(1+2*I)}", //
        "{1.5,0.333333333333333333333333333333+I*0.666666666666666666666666666667}");
    check("{1.5,z+1/7}", //
        "{1.5,0.47619047619047619047619047619+I*0.142857142857142857142857142857}");
    check("{1.5,z-x}", //
        "{1.5,I*0.142857142857142857142857142857}");
    check("{1.5,Cos(z)^2-Sin(z)^2-Cos(2*z)}", //
        "{1.5,0.0*10^-29}");
    // the exact factor is calculated with the digits of x, not with the ones of the input
    check("{1.50000000000000000000,x*Exp(1/2)}", //
        "{1.5,0.549573756900042715616216929271}");
  }

  /** The exact factors of a product, like <code>-1</code> and <code>Pi</code>, keep their digits. */
  @Test
  public void testExactFactors() {
    check("x=N(1/3,30);", "");
    check("{1.5,-x/3,-Pi*x}", //
        "{1.5,-0.111111111111111111111111111111,-1.04719755119659774615421446109}");
    check("{1.5,-Pi^2*x,-2/7*Pi*x}", //
        "{1.5,-3.28986813369645287294483033329,-0.299199300341885070329775560312}");
  }

  @Test
  public void testEqualTermsCancel() {
    check("x=N(1/3,30);z=N(1/3+I/7,30);", "");
    check("{1.5,Pi*x-Pi*x==0,-x/3+x/3==0,Sqrt(2)*x-Sqrt(2)*x==0,E*x-E*x==0}", //
        "{1.5,True,True,True,True}");
    check("{1.5,Pi^2*x-Pi^2*x==0,(1+Pi)*x-x-Pi*x==0,Pi*z-Pi*z==0}", //
        "{1.5,True,True,True}");
    check("{1.5,Sign(Pi*x-Pi*x),-Pi*x==-(Pi*x)}", //
        "{1.5,0,True}");
    check("{1.5,1/(Pi*x-Pi*x)}", //
        "{1.5,ComplexInfinity}");
  }

  @Test
  public void testRequestedPrecision() {
    check("x=N(1/3,30);", "");
    check("N({1/7,2*x},20)", //
        "{0.14285714285714285714,0.66666666666666666667}");
  }

  /** <code>N(x)</code> gives machine numbers, also for a number with more digits. */
  @Test
  public void testMachineNumberOfPreciseNumber() {
    check("x=N(1/3,30);", "");
    check("{N(x),N(2*x),N(x*(1+2*I)),N({x}),N(f(x)),Map(N,{x})}//InputForm", //
        "{0.3333333333333333`,0.6666666666666666`,0.3333333333333333` + 0.6666666666666666`*I,"
            + "{0.3333333333333333`},f(0.3333333333333333`),{0.3333333333333333`}}");
    check("Precision(N(x))==Precision(1.5)", //
        "True");
    check("N(<|k->x,m->{x}|>)//InputForm", //
        "<|k->0.3333333333333333`,m->{0.3333333333333333`}|>");
    // beyond the range of the machine numbers a number with their precision, below it zero
    check("{Precision(N(N(10^400,30))),N(N(10^(-400),30))}//InputForm", //
        "{16,0.0`}");
    check("{N(x,MachinePrecision),N({x},MachinePrecision),N(N(1/3,30)+0``10)}//InputForm", //
        "{0.3333333333333333`,{0.3333333333333333`},0.3333333333333333`}");
    // also a number with fewer digits
    check("{N(1.5`8+a),N(0``20),N(1.5`8*(1+I))}//InputForm", //
        "{1.5` + a,0.0`,1.5` + 1.5`*I}");
    // the N of a built-in function keeps the precision of the data
    check("Precision(Solve(t^2==N(1/3,30),t)[[1,1,2]])>25", //
        "True");
  }

  /** A coefficient which is a product or sum of fractions, but an integer, is no fraction. */
  @Test
  public void testExpandIntegerCoefficient() {
    check("FullForm(Select(Expand((y/2-7/6*z)*(6/7*x^2+1+x+y+z+x*y+x*z+y*z)),MemberQ(#,x^2)&))", //
        "Plus(Times(Rational(3,7), Power(x, 2), y), Times(-1, Power(x, 2), z))");
  }
}
