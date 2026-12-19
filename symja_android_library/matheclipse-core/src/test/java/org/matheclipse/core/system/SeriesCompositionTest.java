package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * Series in different variables, a series at a number, numeric functions of a series, powers of
 * <code>O(x)</code> and the definite integral of a series.
 */
public class SeriesCompositionTest extends ExprEvaluatorTestCase {

  @Test
  public void testDifferentVariablesNest() {
    check("Series(Cos(u),{u,0,4}) + Series(Exp(v),{v,0,2})", //
        "2+v+v^2/2+O(v)^3-u^2/2+u^4/24+O(u)^5");
    check("Series(Exp(v),{v,0,2})*Series(Sin(u),{u,0,3})", //
        "(1+v+v^2/2+O(v)^3)*u+(-1/6-v/6-v^2/12+O(v)^3)*u^3+O(u)^4");
    check("O(u)+O(w)", //
        "O(w)^1+O(u)^1");
    check("Normal(Series(Cos(u),{u,0,2}) + Series(Exp(v),{v,0,2}))", //
        "2-u^2/2+v+v^2/2");
    check("Series(Exp(x),{x,0,3}) + Series(Exp(x),{x,2,2})", //
        "1+x+x^2/2+x^3/6+O(x)^4+E^2+E^2*(-2+x)+1/2*E^2*(2-x)^2+O(-2+x)^3");
  }

  @Test
  public void testValueAtNumber() {
    check("Series(Cos(x),{x,0,4}) /. x->1", //
        "13/24");
    check("Series(Cos(x),{x,0,4}) /. x->3", //
        "Indeterminate");
    // at 0 every term c*0^k is evaluated: a constant term is 0^0
    check("Series(Sin(x)+2,{x,0,4}) /. x->0", //
        "Indeterminate");
    check("Series(x^2+x^3,{x,0,4}) /. x->0", //
        "0");
    check("Series(1/x^3+x,{x,0,2}) /. x->0", //
        "ComplexInfinity");
    check("O(x)^-3 /. x->0", //
        "ComplexInfinity");
    // only about the point 0
    check("Series(Exp(x),{x,2,2}) /. x->3", //
        "Indeterminate");
    // 1+Pi is no number, but no variable either: the series stays
    check("Head(Series(Exp(x),{x,Pi,2}) /. x->1+Pi)", //
        "SeriesData");
    check("Series(Cos(x),{x,0,4}) /. x->1.0", //
        "0.541667");
  }

  @Test
  public void testEmptySeriesAndIntegrals() {
    check("O(y,Infinity)^3 // InputForm", //
        "SeriesData(y,Infinity,{},3,3,1)");
    check("SeriesData(y,0,{0.,0,0},2,5,1) // InputForm", //
        "SeriesData(y,0,{},5,5,1)");
    // a definite integral over another variable integrates each coefficient
    check("Integrate(Series(Cos(x),{x,0,2}),{y,1,3})", //
        "2-x^2+O(x)^3");
    check("Integrate(y*Series(Exp(x),{x,0,1}),{y,0,2})", //
        "2+2*x+O(x)^2");
  }

  @Test
  public void testInverseSeriesPoint() {
    check("InverseSeries(Series(3+x+x^3,{x,0,4}))", //
        "(-3+x)-(-3+x)^3+O(-3+x)^5");
  }

  @Test
  public void testNumericFunctionOfSeries() {
    check("Gamma(2+x+O(x)^3)", //
        "1+(1-EulerGamma)*x+1/2*(-1+(1-EulerGamma)^2+Pi^2/6)*x^2+O(x)^3");
    check("Erfc(x+O(x)^4)", //
        "1+(-2*x)/Sqrt(Pi)+2/3*x^3/Sqrt(Pi)+O(x)^4");
    check("BesselI(0,x+O(x)^5)", //
        "1+x^2/4+x^4/64+O(x)^6");
    check("PolyGamma(1,1+x+O(x)^3)", //
        "Pi^2/6+PolyGamma(2,1)*x+1/30*Pi^4*x^2+O(x)^3");
    check("Zeta(1+2*x+O(x)^3)", //
        "1/(2*x)+EulerGamma+O(x)^1");
    check("Abs(x+O(x)^3)", //
        "Abs(x+O(x)^3)");
    // not analytic at the constant term
    check("HeavisideLambda(x+O(x)^2)", //
        "HeavisideLambda(x+O(x)^2)");
    // an elementary function of a series without a term in x
    check("{Sin(c+O(x)^3), Log(5+O(x)^2), Log(x+O(x)^2)}", //
        "{Sin(c)+O(x)^3,Log(5)+O(x)^2,Log(x)+O(x)^1}");
  }

  @Test
  public void testPowersOfOrderTerm() {
    check("O(x)^(-2)", //
        "O(x)^(-2)");
    check("O(x)^(1/3)", //
        "O(x)^(1/3)");
    check("O(x,Infinity)", //
        "O(1/x)^1");
    check("SeriesData(x,0,{0,0,0},1,4,1)", //
        "O(x)^4");
    // the order of the power doesn't fit an int
    check("Head((O(x)^3)^(10^25))", //
        "Power");
  }

  @Test
  public void testDefiniteIntegral() {
    check("Integrate(Series(Exp(x),{x,0,3}),{x,0,2})", //
        "6");
    check("Integrate(Series(Sin(x),{x,0,4}),{x,a,b})", //
        "-a^2/2+a^4/24+b^2/2-b^4/24");
  }

}
