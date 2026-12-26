package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * Sums, series coefficients, limits and coefficients of expressions which have to be split into
 * their terms, and <code>Hypergeometric2F1</code> at the points <code>0</code> and <code>1</code>.
 */
public class ExpandedTermsAndDominantGrowthTest extends ExprEvaluatorTestCase {

  @Test
  public void testHypergeometric2F1AtZeroAndOne() {
    // a closed form in z has a removable singularity at 0 and 1
    check("Hypergeometric2F1(1/2,1/2,3,1)", //
        "32/(9*Pi)");
    check("Hypergeometric2F1(-1/2,3/2,3,1)", //
        "32/(15*Pi)");
    check("Hypergeometric2F1(1/2,2,7/2,1)", //
        "15/8");
    check("Hypergeometric2F1(3/2,2,5/2,1)", //
        "ComplexInfinity");
    check("Hypergeometric2F1(1/2,1/2,4,0)", //
        "1");
    check("Hypergeometric2F1(1/2,1,5/2,0)", //
        "1");
    check("Hypergeometric2F1(1,3/2,2,1/4)", //
        "8*(-1+2/Sqrt(3))");
    check("Hypergeometric2F1(1,3/2,-3/2,1/2)", //
        "46");
    check("Hypergeometric2F1(1/2,1/2,3/2,x^2)", //
        "ArcSin(x)/x");
  }

  @Test
  public void testInnerProductFromIndex() {
    // the range of the inner product starts at a polynomial in the outer index
    check("Series(Sum(x^(k^2)/Product(1-x^j,{j,k+2,Infinity}),{k,1,Infinity}),{x,0,9})", //
        "x+2*x^4+x^5+x^6+2*x^7+3*x^8+5*x^9+O(x)^10");
  }

  @Test
  public void testSumOfMultipliedOutTerms() {
    // the terms of the multiplied out summand have closed forms, the summand has none
    check("Sum((5^k+2^k)*x^k/k!,{k,0,Infinity})", //
        "E^(2*x)+E^(5*x)");
    check("Sum((3^k+4^k)/7^k,{k,0,Infinity})", //
        "49/12");
    check("Sum((2^k+k)/5^k,{k,0,Infinity})", //
        "95/48");
    check("Sum((3^k-1)^2/11^k,{k,0,Infinity})", //
        "77/20");
    check("Sum((4^k-3^k)*x^k/k,{k,1,Infinity})", //
        "-Log(1-4*x)+Log(1-3*x)");
    check("Sum((2^k+h(k))/5^k,{k,0,Infinity})", //
        "Sum((2^k+h(k))/5^k,{k,0,Infinity})");
  }

  @Test
  public void testSumAtUnitArgument() {
    // Hypergeometric2F1(1/2,1/2,2,1)==4/Pi, a series which converges too slowly to be compared
    check("Sum(Binomial(2*k,k)^2/(k+1)/16^k,{k,0,Infinity})", //
        "4/Pi");
    check("Sum(Binomial(2*k,k)/(k+1)/4^k,{k,0,Infinity})", //
        "2");
    check("Sum(Binomial(2*k,k)^2/(2*k-1)/16^k,{k,0,Infinity})", //
        "-2/Pi");
  }

  @Test
  public void testRationalCoefficientAtZero() {
    // the constant of the partial fractions belongs to the order 0 only
    check("SeriesCoefficient((2+x)/(1-3*x),{x,0,n})", //
        "Piecewise({{2,n==0},{7/3^(1-n),n>=1}},0)");
    check("SeriesCoefficient((1-x+x^2)/(1-5*x),{x,0,n})", //
        "Piecewise({{1,n==0},{4,n==1},{21/5^(2-n),n>=2}},0)");
    check("Table(SeriesCoefficient((2+x)/(1-3*x),{x,0,n})/.n->m,{m,0,3})", //
        "{2,7,21,63}");
    check("CoefficientList(Normal(Series((2+x)/(1-3*x),{x,0,3})),x)", //
        "{2,7,21,63}");
  }

  @Test
  public void testQuadraticDenominatorCoefficient() {
    // denominators with irrational roots
    check("SeriesCoefficient(x/(1-4*x+x^2),{x,0,n})", //
        "Piecewise({{-(2-Sqrt(3))^n/(2*Sqrt(3))+(2+Sqrt(3))^n/(2*Sqrt(3)),n>=0}},0)");
    check("SeriesCoefficient((2-4*x)/(1-4*x+x^2),{x,0,n})", //
        "Piecewise({{2*ChebyshevT(n,2),n>=0}},0)");
    check("SeriesCoefficient(x/((1-x)*(1-x-x^2)),{x,0,n})", //
        "Piecewise({{-1+Fibonacci(n)+Fibonacci(1+n),n>=0}},0)");
    check("SeriesCoefficient((1+x)/(1+x+x^2),{x,0,n})", //
        "Piecewise({{ChebyshevU(-1+n,-1/2)+ChebyshevU(n,-1/2),n>=0}},0)");
  }

  @Test
  public void testTrigonometricProductCoefficient() {
    // products of exponential and trigonometric functions
    check("SeriesCoefficient(E^(3*x)*Cosh(2*x),{x,0,n})", //
        "Piecewise({{(1+5^n)/(2*n!),n>=0}},0)");
    check("SeriesCoefficient(Cos(2*x)^2,{x,0,n})", //
        "Piecewise({{1,n==0},{(I^n*(1+(-1)^n))/(2^(2-2*n)*n!),n>=1}},0)");
    check("SeriesCoefficient(x*E^(2*x)*Sinh(x),{x,0,n})", //
        "Piecewise({{(-1+3^(-1+n))/(2*(-1+n)!),n>=1}},0)");
  }

  @Test
  public void testCancelledPowersOfSums() {
    // the powers of the sum cancel
    check("CoefficientList((1-2*x)^(5/2)*(x/(1-2*x)^(3/2)+3/(1-2*x)^(5/2)),x)", //
        "{3,1,-2}");
    check("Coefficient((1+x)^4*(x/(1+x)^2+5/(1+x)^3),x,2)", //
        "2");
    check("Exponent((1+x)^4*(x/(1+x)^2+5/(1+x)^3),x)", //
        "3");
  }

  @Test
  public void testLimitDominantExponential() {
    // the exponential function with the largest base decides
    check("Limit(4^(n+1)/(4^n+(-3)^n),n->Infinity)", //
        "4");
    check("Limit((2^n-(-1/3)^n)/(2^n+(-1/3)^n),n->Infinity)", //
        "1");
    check("Limit((2+Sqrt(5))^(n+1)/((2+Sqrt(5))^n+(2-Sqrt(5))^n),n->Infinity)", //
        "2+Sqrt(5)");
    check("Limit((n^2+(-1)^n)/(3*n^2+(-1)^n*n),n->Infinity)", //
        "1/3");
    check("Limit((3^n+(-3)^n)/3^n,n->Infinity)", //
        "Indeterminate");
  }

  @Test
  public void testLimitOscillatingSummand() {
    // one summand has no limit, the others converge
    check("Limit(1+(-1)^n,n->Infinity)", //
        "Indeterminate");
    check("DiscreteLimit((3^n+(-3)^n)/3^n,n->Infinity)", //
        "Indeterminate");
    check("Limit((1+(-1)^n)/n,n->Infinity)", //
        "0");
    check("Limit(Cos(n)+Cos(n+Pi)+2,n->Infinity)", //
        "2");
    // constant on the integers
    check("DiscreteLimit(1+Cos(2*Pi*n+1),n->Infinity)", //
        "1+Cos(1)");
  }

  @Test
  public void testHypergeometric2F1SymbolicAtOne() {
    check("Hypergeometric2F1(1,b,2,1)", //
        "1/(1-b)");
    check("Hypergeometric2F1(2,b,2,1)", //
        "0^(-b)");
    // Gamma(-1/2)*Gamma(3/2) is negative
    check("Hypergeometric2F1(-1/2,3/2,1,1)", //
        "-Infinity");
    check("Hypergeometric2F1(1/5,4/5,3/2,x)", //
        "5/3*Sin(3/5*ArcSin(Sqrt(x)))/Sqrt(x)");
  }

  @Test
  public void testSumHypergeometricFunction() {
    check("Sum(x^k/(k!)^3,{k,0,Infinity})", //
        "HypergeometricPFQ({},{1,1},x)");
    check("Sum((2*k+1)*Binomial(2*k,k)^2*x^k,{k,0,Infinity})", //
        "(2*EllipticK(16*x))/Pi+8*x*Hypergeometric2F1(3/2,3/2,2,16*x)");
    // the terms of Hypergeometric2F1(-1/2,-1/2,1,16*x) from the second one on
    check("Sum(CatalanNumber(k)^2*x^k,{k,0,Infinity})", //
        "(-1+Hypergeometric2F1(-1/2,-1/2,1,16*x))/(4*x)");
    check("Sum(CatalanNumber(k)^2/16^k,{k,0,Infinity})", //
        "4*(-1+4/Pi)");
    // Clausen's formula
    check("Sum(Binomial(2*k,k)^3/256^k,{k,0,Infinity})", //
        "(4*EllipticK(1/2*(1-Sqrt(3)/2))^2)/Pi^2");
    // the first term is 0
    check("Sum(Binomial(2*k-2,k-1)^2*x^k,{k,0,Infinity})", //
        "(2*x*EllipticK(16*x))/Pi");
    check("Sum(Binomial(3*k,k)/(2*k+1)*x^k,{k,0,Infinity})", //
        "(2*Sin(ArcSin(3/2*Sqrt(3)*Sqrt(x))/3))/(Sqrt(3)*Sqrt(x))");
    // the radius of convergence is 0
    check("Sum(k!*x^k,{k,0,Infinity})", //
        "Sum(x^k*k!,{k,0,Infinity})");
  }

  @Test
  public void testGeneratingFunctionHypergeometric() {
    check("GeneratingFunction((2*n+1)*Binomial(2*n,n),n,x)", //
        "1/(1-4*x)^(3/2)");
    check("GeneratingFunction((2*n-1)*Binomial(2*n-2,n-1),n,x)", //
        "x/(1-4*x)^(3/2)");
    check("GeneratingFunction(Binomial(2*n,n)^2,n,x)", //
        "(2*EllipticK(16*x))/Pi");
  }

  @Test
  public void testRepeatedQuadraticDenominator() {
    check("SeriesCoefficient(1/(1-x-x^2)^2,{x,0,n})", //
        "Piecewise({{1/5*(Fibonacci(n)+n*Fibonacci(n)+5*Fibonacci(1+n)+3*n*Fibonacci(1+n)),n>=\n" //
            + "0}},0)");
    check("Table(SeriesCoefficient(1/(1-x-x^2)^2,{x,0,n})/.n->k,{k,-1,7})", //
        "{0,1,2,5,10,20,38,71,130}");
    check("Table(SeriesCoefficient(x/(1-2*x-x^2)^2,{x,0,n})/.n->k,{k,0,5})//Simplify", //
        "{0,1,4,14,44,131}");
    check("Table(SeriesCoefficient((3-x)/(2-2*x+8*x^2)^2,{x,0,n})/.n->k,{k,0,4})", //
        "{3/4,5/4,-17/4,-55/4,35/4}");
    check("SeriesCoefficient((2-6*x)/(1-6*x+x^2),{x,0,n})", //
        "Piecewise({{2*ChebyshevT(n,3),n>=0}},0)");
  }

  @Test
  public void testCoefficientListCancelledQuotient() {
    check("CoefficientList((1-x^2)/(1-x),x)", //
        "{1,1}");
    check("CoefficientList((x^2+x*y)/(x+y),x)", //
        "{0,1}");
    // no polynomial
    check("CoefficientList(1/(1-x),x)", //
        "{1/(1-x)}");
  }
}
