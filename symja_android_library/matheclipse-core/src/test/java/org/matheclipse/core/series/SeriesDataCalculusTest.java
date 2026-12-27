package org.matheclipse.core.series;

import org.junit.jupiter.api.Test;
import org.matheclipse.core.system.ExprEvaluatorTestCase;

/** Series with logarithms in their coefficients and at infinite points. */
public class SeriesDataCalculusTest extends ExprEvaluatorTestCase {

  @Test
  public void testDerivative() {
    check("D(Series(x*Log(x), {x,0,3}), x)", //
        "1+Log(x)+O(x)^3");
    check("D(Series(E^x*Log(x)^2, {x,0,2}), x)", //
        "(2*Log(x))/x+2*Log(x)+Log(x)^2+(Log(x)+Log(x)^2)*x+O(x)^2");
    check("D(Series(1/(2+x), {x,Infinity,3}), x)", //
        "-1/x^2+4/x^3-12/x^4+O(1/x)^5");
  }

  @Test
  public void testIntegral() {
    check("Integrate(Series(E^x*Log(x), {x,0,2}), x)", //
        "(-1+Log(x))*x+(-1/4+Log(x)/2)*x^2+(-1/18+Log(x)/6)*x^3+O(x)^4");
    check("Integrate(Series(x/(1+x^2), {x,Infinity,4}), x)", //
        "Log(x)+1/(2*x^2)+O(1/x)^4");
  }

  @Test
  public void testReplaceInCoefficients() {
    check("Series(E^(a*x), {x,0,2}) /. a->3", //
        "1+3*x+9/2*x^2+O(x)^3");
  }

  @Test
  public void testBranchPointsOfInverseFunctions() {
    check("Normal(Series(ArcTan(x), {x,-I,1})) /. x->-I+1/100 // N", //
        "0.787898+I*(-2.64916)");
    check("ArcTan(-I+1/100) // N", //
        "0.787898+I*(-2.64916)");
  }

  @Test
  public void testFractionalIndex() {
    check("SeriesCoefficient(Sqrt(x)+x^2, {x,0,1/2})", //
        "1");
    check("SeriesCoefficient(Sqrt(x)+x^2, {x,0,3/2})", //
        "0");
  }

  @Test
  public void testDeepZeroOfDenominator() {
    check("Series(1/(1-Cos(x^9)), {x,0,0})", //
        "2/x^18+1/6+O(x)^1");
  }

  @Test
  public void testKelvinFunctions() {
    check("Series(KelvinKer(0,x), {x,0,2})", //
        "-EulerGamma+Log(2)-Log(x)+1/16*Pi*x^2+O(x)^3");
    check("KelvinKer(0,0)", //
        "Infinity");
  }

  @Test
  public void testHyperbolicFunctionsOfLogarithm() {
    check("Series(Cosh(3*Log(x)), {x,0,3})", //
        "1/(2*x^3)+x^3/2+O(x)^4");
    check("Series(Sinh(Log(x)-x), {x,0,1})", //
        "-1/(2*x)-1/2+x/4+O(x)^2");
  }

  @Test
  public void testFractionalBesselOrder() {
    check("Series(BesselJ(1/4,x), {x,0,3})", //
        "x^(1/4)/(2^(1/4)*Gamma(5/4))-x^(9/4)/(5*2^(1/4)*Gamma(5/4))+O(x)^(13/4)");
    check("Series(BesselK(1/3,x), {x,0,1})", //
        "(2^(1/3)*Pi)/(Sqrt(3)*Gamma(2/3)*x^(1/3))+(-Pi*x^(1/3))/(2^(1/3)*Sqrt(3)*Gamma(4/\n" //
            + "3))+O(x)^(4/3)");
  }

  @Test
  public void testLogGamma() {
    check("Series(LogGamma(2*x), {x,0,2})", //
        "-Log(2)-Log(x)-2*EulerGamma*x+1/3*Pi^2*x^2+O(x)^3");
    // the argument is positive, but no number
    check("N(LogGamma(Sin(1/7)), 20)", //
        "1.8827497897182204687");
  }

  @Test
  public void testReciprocalOfZero() {
    // the denominators are 0, but aren't simplified to it
    check("Series(1/(Sin(x)^2-(1-Cos(2*x))/2), {x,0,2})", //
        "ComplexInfinity+O(x)^3");
    check("Series(1/(Cos(x+y)-Cos(x)*Cos(y)+Sin(x)*Sin(y)), {x,0,1})", //
        "ComplexInfinity+O(x)^2");
    // the leading term of the denominator is beyond the searched orders
    check("Series(1/(1-Cos(x^90)), {x,0,2})", //
        "Series(1/(1-Cos(x^90)),{x,0,2})");
    check("Series(1/(1-Cos(x^8)), {x,0,1})", //
        "2/x^16+1/6+O(x)^2");
  }

  @Test
  public void testLogGammaAtPoles() {
    check("Series(LogGamma(x-1), {x,0,1})", //
        "-I*Pi-Log(x)+(1-EulerGamma)*x+O(x)^2");
    check("Series(LogGamma(x), {x,-3,0})", //
        "-I*3*Pi-Log(2)-Log(3)-Log(3+x)+O(3+x)^1");
    check("Normal(Series(LogGamma(x-2), {x,0,8}))-LogGamma(x-2) /. x->1/50+I/60 // N // Chop", //
        "0");
  }

  @Test
  public void testFunctionsWithoutDerivative() {
    check("Series(Im(x), {x,2,1})", //
        "Im(x)");
    check("Series(x*Conjugate(x), {x,0,3})", //
        "x*Conjugate(x)");
    check("Series(Sign(x), {x,-3,1}) // InputForm", //
        "Sign(SeriesData(x,-3,{-3,1},0,2,1))");
    check("Series(Mod(x,5), {x,1/3,1}) // InputForm", //
        "Mod(SeriesData(x,1/3,{1/3,1},0,2,1),5)");
    check("Series(Clip(3*x), {x,0,2})", //
        "3*x+O(x)^3");
    check("Series(Clip(x), {x,-4,2})", //
        "-1");
    check("{Series(Ramp(x-3), {x,1,2}), Series(3*Clip(x)-Ramp(x), {x,-2,2})}", //
        "{0,-3}");
    check("Series(Clip(x)+x, {x,-4,2})", //
        "-5+(+4+x)+O(4+x)^3");
  }

  @Test
  public void testClipNextToPoint() {
    // a constant piece has no order term
    check("Series(Clip(x^2-3), {x,3,4})", //
        "1");
    check("Series(Clip(x,{-5,6}), {x,9,2})", //
        "6");
    check("Series(Clip(x,{-5,6},{u,v}), {x,-8,2})", //
        "u");
    check("Series(Clip(x)*Exp(x), {x,4,1})", //
        "E^4+E^4*(-4+x)+O(-4+x)^2");
    check("Series(Clip(x,{-5,6}), {x,2,2})", //
        "2+(-2+x)+O(-2+x)^3");
    // the piece isn't known
    check("Series(Clip(x+y), {x,0,1})", //
        "Clip(x+y)");
    check("Series(Clip(x), {x,a,2}, Assumptions->a>1)", //
        "1");
  }

  @Test
  public void testComposedSeriesEndsWithOuterSeries() {
    // the first derivative of Ramp at y isn't known: the term with x must not be dropped
    check("Series(Ramp(x+y), {x,0,2})", //
        "Ramp(y)+O(x)^1");
    check("Series(Ramp(x^2+y), {x,0,3})", //
        "Ramp(y)+O(x)^2");
  }

  @Test
  public void testArcSinhAtNegativeInfinity() {
    check("Series(ArcSinh(x), {x,-Infinity,2})", //
        "-Log(-2*x)-1/(4*x^2)+O(1/x)^3");
  }

  @Test
  public void testSeriesCoefficientWithAssumptions() {
    check("SeriesCoefficient(1/(1-2*x), {x,0,n}, Assumptions->n>=0)", //
        "2^n");
    check("SeriesCoefficient(1/(1-2*x), {x,0,n}, Assumptions->n<0)", //
        "0");
    check("SeriesCoefficient(Exp(b*x), {x,0,4}, Assumptions->b>0)", //
        "b^4/24");
    check("SeriesCoefficient(x^b*Sin(x), {x,0,2}, Assumptions->b>0)", //
        "SeriesCoefficient(x^b*Sin(x),{x,0,2},Assumptions->b>0)");
  }

  @Test
  public void testZetaDerivativeAtZero() {
    check("Derivative(3)[Zeta][0.0]", //
        "-6.00471");
    check("N(Derivative(2)[Zeta][0],25)", //
        "-2.0063564559085848512101");
  }

  @Test
  public void testBesselKOfIntegerOrder() {
    check("Series(BesselK(0,3*x),{x,0,2})", //
        "-EulerGamma+Log(2)-Log(3)-Log(x)+1/4*(9-9*EulerGamma+9*Log(2)-9*Log(3)-9*Log(x))*x^\n"
            + "2+O(x)^3");
    check("Series(BesselK(2,x),{x,0,1})", //
        "2/x^2-1/2+O(x)^2");
    check("Series(BesselK(1,Sqrt(x)),{x,0,1})", //
        "1/Sqrt(x)+1/4*(-1+2*EulerGamma-2*Log(2)+Log(x))*Sqrt(x)+O(x)^(3/2)");
    check("Series(BesselY(1,3*Sqrt(x)),{x,0,1})", //
        "-2/(3*Pi*Sqrt(x))+((-3+6*EulerGamma-6*Log(2)+6*Log(3)+3*Log(x))*Sqrt(x))/(2*Pi)+O(x)^(\n"
            + "3/2)");
    // the numeric value next to the point
    check("Abs(Normal(Series(BesselK(3,x+x^2),{x,0,9}))-BesselK(3,x+x^2)/.x->1/100``40)<10^-15", //
        "True");
  }

  @Test
  public void testHighOrderOfRationalSeries() {
    check("s=Series(Log(1+x),{x,0,1500}); {SeriesCoefficient(s,1499),SeriesCoefficient(s,1500)}", //
        "{1/1499,-1/1500}");
    check("s=Series(Exp(2*x),{x,0,400}); SeriesCoefficient(s,300)==2^300/300!", //
        "True");
    check("s=Series(Sin(x)/(1-x),{x,0,300}); "
        + "SeriesCoefficient(s,300)==Sum((-1)^k/(2*k+1)!,{k,0,149})", //
        "True");
  }

  @Test
  public void testProductOfRationalSeries() {
    // the product in integers has the zeros, the negative exponents and the order of the factors
    check("SeriesData(x,0,Table(1/k,{k,20}),-3,17,1)*SeriesData(x,0,Table((-1)^k*k,{k,18}),1,19,1)"
        + "-Sum(SeriesData(x,0,{1/k},k-4,17,1)*SeriesData(x,0,Table((-1)^j*j,{j,18}),1,19,1),{k,20})", //
        "O(x)^16");
    check("Series(Cos(2*x)*(1-x^2),{x,0,40})-Series(Cos(2*x),{x,0,40})+x^2*Series(Cos(2*x),{x,0,40})", //
        "O(x)^41");
  }
}
