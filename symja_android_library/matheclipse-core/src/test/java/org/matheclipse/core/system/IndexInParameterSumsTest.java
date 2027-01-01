package org.matheclipse.core.system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Sums with the index in a parameter of a hypergeometric function or with inexact coefficients. */
public class IndexInParameterSumsTest extends ExprEvaluatorTestCase {

  @Test
  public void testIndexInParameter() {
    // for a symbolic k the series has a pole, its value for a number k is a polynomial
    check("Table(Sum(Hypergeometric2F1(-k,k+1,-k-1,n-k),{k,0,n}),{n,0,5})", //
        "{1,2,4,10,33,141}");
    check("Sum(Hypergeometric2F1(-k,k+2,-k-2,6-k),{k,0,6})", //
        "2753/5");
    check("Product(Hypergeometric2F1(-k,k+2,-k-2,3-k),{k,0,3})", //
        "14");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testInexactCoefficient() {
    // the closed form has complex roots, the sum is real
    check("Sum(1/(k^3+2.5),{k,1,Infinity})", //
        "0.454032");
    check("Head(Sum(1/(k^3+1.5*k+4),{k,0,Infinity}))", //
        "Real");
  }

  @Test
  public void testLargePowerSeries() {
    check("Series((x/(1-x))^3000,{x,0,10})", //
        "O(x)^3000");
    check("SeriesCoefficient((x/(1-2*x))^3000,{x,0,10})", //
        "0");
  }

  @Test
  public void testHalfIntegerDenominatorParameter() {
    check("Hypergeometric1F1(1,7/2,4)", //
        "-55/64+15/256*E^4*Sqrt(Pi)*Erf(2)");
    check("Hypergeometric1F1(1,-3/2,-1)", //
        "3-4/3*(Sqrt(Pi)*Erfi(1))/E");
    check("Hypergeometric1F1(1,5/2,0)", //
        "1");
    check("Abs(N(Hypergeometric1F1(1,7/2,4)-HypergeometricPFQ({1,2},{7/2,2+10^-40},4),20))<10^-18", //
        "True");
    check("Sum(3^k/(k+1/2)!,{k,0,Infinity})", //
        "(E^3*Erf(Sqrt(3)))/Sqrt(3)");
  }

  @Test
  public void testBetaWithInteger() {
    check("FunctionExpand(Beta(x+4,4))", //
        "6/((4+x)*(5+x)*(6+x)*(7+x))");
    check("FunctionExpand(Beta(a,2))", //
        "1/(a*(1+a))");
    check("FunctionExpand(Beta(2,a))", //
        "1/(a*(1+a))");
    check("FunctionExpand(Beta(a,1/2))", //
        "(Sqrt(Pi)*Gamma(a))/Gamma(1/2+a)");
  }

  @Test
  public void testExponentialIntegralOfComplexArgument() {
    // I*Pi*E^(-z) belongs to the product: no series if it oscillates or grows
    check("FreeQ(Series(ExpIntegralEi(3*I*x)/Exp(3*I*x),{x,Infinity,3}),ExpIntegralEi)", //
        "False");
    check("FreeQ(Series(ExpIntegralEi(2-I*x)/Exp(2-I*x),{x,Infinity,3}),ExpIntegralEi)", //
        "False");
    check("FreeQ(Series(ExpIntegralEi(2*I+1/x)/Exp(2*I+1/x),{x,0,3}),ExpIntegralEi)", //
        "False");
    // the real part grows
    check("Series(ExpIntegralEi((2+I)*x)/Exp((2+I)*x),{x,Infinity,1})", //
        "(2/5-I*1/5)/x+O(1/x)^2");
    check("With({f=ExpIntegralEi(3*I+2*x)/Exp(3*I+2*x)},Abs(N((Normal(Series(f,{x,Infinity,3}))-f)/.x->50))<10^-5)", //
        "True");
  }

  @Test
  public void testShiftedExponentialIntegral() {
    check("Series(Exp(x+2)*ExpIntegralE(1,2+x),{x,Infinity,4})", //
        "1/x-3/x^2+10/x^3-38/x^4+O(1/x)^5");
    check("Series(1/(1-ExpIntegralEi(1/x)/Exp(1/x)),{x,0,5})", //
        "1+x+2*x^2+5*x^3+15*x^4+54*x^5+O(x)^6");
    check("Series(Gamma(0,3+1/x)*Exp(1/x),{x,0,3})", //
        "x/E^3+(-4*x^2)/E^3+(17*x^3)/E^3+O(x)^4");
    check("Series(ExpIntegralEi(2*x-1),{x,Infinity,3})", //
        "(1/(2*x)+1/(2*x^2)+5/(8*x^3)+O(1/x)^4)*E^(2*x-1+O(1/x)^4)");
    check("With({f=ExpIntegralEi(2+1/x)/Exp(1/x)},Abs(N((Normal(Series(f,{x,0,6}))-f)/.x->1/100,20))<10^-10)", //
        "True");
  }

  @Test
  public void testHighPrecisionRootOfPowers() {
    check("NSolve(x^(x+2)==x^x+x^2,x,Reals,WorkingPrecision->50)", //
        "{{x->1.4917797093328498412523283387465897735355953027257}}");
  }
}
