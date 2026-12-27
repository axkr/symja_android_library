package org.matheclipse.core.system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Sums over primes with a logarithm, the numeric value of definite sums, products and integrals
 * inside an exact expression, and series with a pole.
 */
public class PrimeSumsAndPoleSeriesTest extends ExprEvaluatorTestCase {

  @Test
  public void testPrimeSumWithLogarithm() {
    // Sum(Log(p)/p^3) is -PrimeZetaP'(3)
    check("NSum(Log(Prime(k))/Prime(k)^3,{k,1,Infinity},WorkingPrecision->30)", //
        "0.150757555543950422179836516365");
    check("N(PrimeZetaP'(3),30)", //
        "-0.150757555543950422179836516365");
    // Sum(Log(p)/(p^2-1)) is -Zeta'(2)/Zeta(2)
    check(
        "Abs(NSum(Log(Prime(k))/(Prime(k)^2-1),{k,1,Infinity},WorkingPrecision->30)+N(Zeta'(2)/Zeta(2),30))<10^-28", //
        "True");
  }

  @Test
  public void testPrimeZetaDerivative() {
    checkNumeric("PrimeZetaP'(3.0)", //
        "-0.15075755554395042");
    // compared with difference quotients
    check("Abs(PrimeZetaP''(3.0)-(PrimeZetaP'(3.0001)-PrimeZetaP'(2.9999))/0.0002)<10^-6", //
        "True");
    check(
        "Abs(PrimeZetaP'(2.0+3.0*I)-(PrimeZetaP(2.0001+3.0*I)-PrimeZetaP(1.9999+3.0*I))/0.0002)<10^-6", //
        "True");
    // the series needs a real part above 1
    check("PrimeZetaP'(0.5)", //
        "PrimeZetaP'(0.5)");
    check("PrimeZetaP'(x)", //
        "PrimeZetaP'(x)");
  }

  @Test
  public void testNumericValueOfDefiniteSum() {
    check("NSum(Zeta(3*n)-1,{n,1,Infinity},WorkingPrecision->30)", //
        "0.221689395109267038392118421183");
    check("NSum(1/k+1/k^2,{k,1,Infinity})", //
        "ComplexInfinity");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testNumericValueOfIntegral() {
    check("N(EulerGamma+Integrate(LogGamma(x+1)/x,{x,0,1}),30)", //
        "0.320341142512793836272561093212");
  }

  @Test
  public void testNumericValueOfIntegralFromEvaluation() {
    check("N(Table(Integrate(Exp(-x^4-2*x),{x,0,j}),{j,1,2}),25) == "
        + "{NIntegrate(Exp(-x^4-2*x),{x,0,1},WorkingPrecision->25),"
        + "NIntegrate(Exp(-x^4-2*x),{x,0,2},WorkingPrecision->25)}", //
        "True");
    check("f(t_):=Integrate(Exp(-x^4-2*x),{x,0,t});Precision(N(f(1)+f(2),25))", //
        "25");
  }

  @Test
  public void testNumericValueEvaluatesArgumentOnce() {
    check("c=0;N((c++;Integrate(Exp(-x^4-2*x),{x,0,1})),25);c", //
        "1");
    check("c=0;N((c++;Sum(1/(Prime(k)^3-3),{k,1,Infinity})),25);c", //
        "1");
  }

  @Test
  public void testNumericValueOfInexactIntegral() {
    // no more digits than the numbers of the integral have
    checkNumeric("N(Integrate(Exp(-x^4-1.3*x),{x,0,1}),25)", //
        "0.5048056713800309");
    check("Precision(N(Integrate(Exp(-x^4-1.3`18*x),{x,0,1}),25))", //
        "18");
  }

  @Test
  public void testInverseSeriesAtNegativeInfinity() {
    // x is negative
    check("InverseSeries(Series(x^2-4*x,{x,-Infinity,3}),q)//Normal", //
        "2+2/q^(3/2)-2/Sqrt(q)-Sqrt(q)");
    check("InverseSeries(Series(x^2-4*x,{x,Infinity,3}),q)//Normal", //
        "2-2/q^(3/2)+2/Sqrt(q)+Sqrt(q)");
    check("InverseSeries(Series(x-3/x,{x,-Infinity,3}),q)//Normal", //
        "-9/q^3+3/q+q");
    check("InverseSeries(Series(-x^3,{x,-Infinity,3}),q)//Normal", //
        "-q^(1/3)");
    // q is negative
    check("InverseSeries(Series(-x^2,{x,Infinity,3}),q)", //
        "InverseSeries(-x^2+O(1/x)^4,q)");
  }

  @Test
  public void testInverseSeriesWithLogarithm() {
    check("InverseSeries(Series(2/x+Log(x),{x,0,2}),q)", //
        "InverseSeries(2/x+Log(x)+O(x)^3,q)");
  }

  @Test
  public void testBinomialSumWithParameter() {
    check("(Sum(Binomial(k^2+a,9)/4^k,{k,1,Infinity})/.a->3)-Sum(Binomial(k^2+3,9)/4^k,{k,1,Infinity})", //
        "0");
  }

  @Test
  public void testInverseSeriesAtPole() {
    check("InverseSeries(Series(x+Cot(x),{x,0,5}),q)//Normal", //
        "146/(105*q^7)+13/(15*q^5)+2/(3*q^3)+1/q");
    check("InverseSeries(Series(x+1/x,{x,Infinity,5}),q)//Normal", //
        "-2/q^5-1/q^3-1/q+q");
    // a regular point
    check("InverseSeries(Series(Sin(x),{x,0,5}),q)//Normal", //
        "q+q^3/6+3/40*q^5");
  }

  @Test
  public void testCoefficientOfSeries() {
    check("Coefficient(x^2+O(x)^3,x,0)", //
        "0");
    check("Coefficient(x^2+O(x)^3,x,2)", //
        "1");
    check("Coefficient(Series(Exp(x*y),{x,0,3},{y,0,3}),x,2)", //
        "y^2/2");
  }

  @Test
  public void testCoefficientListOfReciprocal() {
    check("CoefficientList(1/q+3/q^3,1/q)", //
        "{0,1,0,3}");
    check("CoefficientList(5+7*q^(-2),1/q)", //
        "{5,0,7}");
  }

  @Test
  public void testBinomialSeriesCoefficients() {
    check("Expand(7!*SeriesCoefficient(Series((1-x)^(-y),{x,0,8}),7))", //
        "720*y+1764*y^2+1624*y^3+735*y^4+175*y^5+21*y^6+y^7");
    // the binomial of another variable stays
    check("Series(Binomial(y,7)+x*y,{x,0,2})//Normal", //
        "x*y+Binomial(y,7)");
    check("Sum(Binomial(k^2,6)/2^k,{k,3,Infinity})", //
        "73897824");
  }
}
