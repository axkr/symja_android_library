package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * Sums whose terms diverge one by one, series of nested infinite sums and products, and
 * coefficients of a symbolic order.
 */
public class NestedSeriesAndSumTermsTest extends ExprEvaluatorTestCase {

  @Test
  public void testSumOfCancellingConstants() {
    // the expanded summand has the terms 1 and -1, whose sums are Infinity and -Infinity
    check("Sum((1+5^(-k))^2-1, {k,1,Infinity})", //
        "13/24");
    check("Sum((1+4^(-k))*(1+7^(-k))-1, {k,1,Infinity})", //
        "29/54");
    check("Sum((1+c/3^k)^2-1, {k,1,Infinity})", //
        "c+c^2/8");
    check("Sum((3^k+1)^2/9^k-1, {k,1,Infinity})", //
        "9/8");
    check("Sum((k+2)*(k+5)/k^2-1-7/k, {k,1,Infinity})", //
        "5/3*Pi^2");
  }

  @Test
  public void testSumOfRationalTerms() {
    // 1/k and 1/(k+4) diverge, their difference doesn't
    check("Sum(1/k-1/(k+4)+5^(-k), {k,1,Infinity})", //
        "7/3");
    check("Sum(1/(6*k-5)-1/(6*k-1), {k,1,Infinity})", //
        "Pi/(2*Sqrt(3))");
    check("Sum(1/k^2-1/k+1/(k+2), {k,1,Infinity})", //
        "1/6*(-9+Pi^2)");
  }

  @Test
  public void testDivergenceMessage() {
    check("Check(Sum(1/k-1/(k+4)+5^(-k), {k,1,Infinity}), failed)", //
        "7/3");
    check("Check(Sum(1/k+5^(-k), {k,1,Infinity}), failed)", //
        "failed");
    // the series converges, but has no closed form
    check("Check(Head(Sum(Cosh(1/k)-1, {k,1,Infinity})), failed)", //
        "Sum");
  }

  @Test
  public void testSeriesOfNestedSums() {
    check("Series(Product(Sum((2*j)!*x^(k*j), {j,0,Infinity}), {k,1,Infinity}), {x,0,4})", //
        "1+2*x+26*x^2+726*x^3+40398*x^4+O(x)^5");
    check("Series(Product(Sum(x^(k*j^2), {j,0,Infinity}), {k,1,Infinity}), {x,0,7})", //
        "1+x+x^2+2*x^3+3*x^4+3*x^5+5*x^6+6*x^7+O(x)^8");
    check("Series(Sum(Sum(x^(k*j+j^2), {j,1,Infinity})^2, {k,1,Infinity}), {x,0,9})", //
        "x^4+x^6+3*x^8+O(x)^10");
    // the inner sum has no power series for k==1
    check("Head(Series(Sum(Sum(x^((k-3)*j), {j,1,Infinity}), {k,1,Infinity}), {x,0,5}))", //
        "Series");
  }

  @Test
  public void testSeriesOfNestedProducts() {
    check("Series(Sum(Product(1+x^(k*(k+2*d)), {k,1,Infinity})-1, {d,1,Infinity}), {x,0,12})", //
        "x^3+x^5+x^7+x^8+x^9+2*x^11+x^12+O(x)^13");
    check("Series(Product(Product(1+x^(k*j), {j,1,Infinity}), {k,1,Infinity}), {x,0,6})", //
        "1+x+2*x^2+4*x^3+6*x^4+10*x^5+17*x^6+O(x)^7");
    check("Series(Sum(1-Product(1-x^(2*k+j), {j,0,Infinity}), {k,1,Infinity}), {x,0,6})", //
        "x^2+x^3+2*x^4+x^5+2*x^6+O(x)^7");
  }

  @Test
  public void testSymbolicOrderOfScaledFunctions() {
    check("SeriesCoefficient(7*E^(4*x), {x,0,n})", //
        "Piecewise({{(7*4^n)/n!,n>=0}},0)");
    check("SeriesCoefficient(E^(6*x)-3*E^(2*x), {x,0,n})", //
        "Piecewise({{(-3*2^n+6^n)/n!,n>=0}},0)");
    check("SeriesCoefficient(Sin(3*x), {x,2,n})", //
        "Piecewise({{(3^n*Sin(6+1/2*n*Pi))/n!,n>=0}},0)");
    check("SeriesCoefficient(E^(1-3*x), {x,1,n})", //
        "Piecewise({{(-3)^n/(E^2*n!),n>=0}},0)");
    check("SeriesCoefficient(2*g(x), {x,0,n})", //
        "SeriesCoefficient(2*g(x),{x,0,n})");
  }

  @Test
  public void testSymbolicOrderOfExpandedProducts() {
    check("SeriesCoefficient((E^x-3)*E^(2*x), {x,0,n})", //
        "Piecewise({{(-3*2^n+3^n)/n!,n>=0}},0)");
    // the closed form of the whole quotient comes before the ones of its terms
    check("SeriesCoefficient((1-b*x)/(1-2*b*x+x^2), {x,0,n})", //
        "Piecewise({{ChebyshevT(n,b),n>=0}},0)");
    check("SeriesCoefficient(Cot(5*x), {x,0,n})/.n->-1", //
        "1/5");
  }

  @Test
  public void testDivergenceByComparison() {
    check("SumConvergence(k-Sqrt(k^2-3), k)", //
        "False");
    check("SumConvergence(1/k-1/k^(1/3), k)", //
        "False");
    check("Check(Sum(Sqrt(k^2+5)-k, {k,1,Infinity}), failed)", //
        "failed");
    // the sum of the constant term alone is Infinity
    check("Check(Sum(3+y^k, {k,1,Infinity}), failed)", //
        "failed");
    check("Sum(3+y^k, {k,1,Infinity})", //
        "Sum(3+y^k,{k,1,Infinity})");
    check("Sum(3+2^(-k), {k,1,Infinity})", //
        "Infinity");
  }

  @Test
  public void testCombinedOrders() {
    check("SeriesCoefficient((2+x)*E^(3*x), {x,0,n})", //
        "Piecewise({{2,n==0},{1/(3^(1-n)*(-1+n)!)+(2*3^n)/n!,n>=1}},0)");
    // the value is 0 for n==0
    check("SeriesCoefficient((E^(2*x)-1)^2, {x,0,n})", //
        "Piecewise({{(-2^(1+n)+4^n)/n!,n>=1}},0)");
    check("SeriesCoefficient(E^(4*x)+5*x^2, {x,0,n})", //
        "Piecewise({{13,n==2},{4^n/n!,n>=0}},0)");
  }

  @Test
  public void testNegativeOrder() {
    check("{SeriesCoefficient(Sin(x/5), {x,0,-3}), SeriesCoefficient(h(x), {x,2,-1})}", //
        "{0,0}");
    check("{SeriesCoefficient(E^(3/x), {x,0,-2}), SeriesCoefficient(E^(3/x), {x,0,1})}", //
        "{9/2,0}");
    check("SeriesCoefficient(Cos(2/(x-1)), {x,1,-2})", //
        "-2");
    check("SeriesCoefficient(Log(1+3/x), {x,0,-1})", //
        "SeriesCoefficient(Log(1+3/x),{x,0,-1})");
  }

  @Test
  public void testSymbolicOrderAgreesWithExplicitOrders() {
    check("f=(2-x)*E^(3*x)-(E^x-2)^2+Cot(3*x)/4+Log(3-5*x)+Cosh(2*x)-5*Tan(x/3);" //
        + "c=SeriesCoefficient(f, {x,0,n});" //
        + "{FreeQ(c,SeriesCoefficient), Simplify(Table((c/.n->i)-SeriesCoefficient(f,{x,0,i}), {i,0,6}))}", //
        "{True,{0,0,0,0,0,0,0}}");
  }

  @Test
  public void testScaledExponentialIntegrals() {
    check("Series(Gamma(0,3*x)*E^(3*x), {x,Infinity,3})", //
        "1/(3*x)-1/(9*x^2)+2/(27*x^3)+O(1/x)^4");
    check("Series(ExpIntegralE(2,5/x)*E^(5/x), {x,0,3})", //
        "x/5-2/25*x^2+6/125*x^3+O(x)^4");
    check("Series(ExpIntegralEi(1/x^2)*E^(-1/x^2), {x,0,7})", //
        "x^2+x^4+2*x^6+O(x)^8");
    // the exponential factors don't cancel
    check("Head(Series(Gamma(0,x)*E^(2*x), {x,Infinity,3}))", //
        "Series");
    check("Abs(N(Normal(Series(Gamma(-1,-2/x)*E^(-2/x), {x,0,12}))/.x->1/40)" //
        + "/N(Gamma(-1,-80)*E^(-80))-1)<10^(-9)", //
        "True");
  }

  @Test
  public void testPaddingWithMargin() {
    // the cycle runs on under the list: p,q,r meets the end of the list for PadLeft
    check("{PadLeft({a,b}, 8, {p,q,r}, 1), PadLeft({a,b}, 8, {p,q,r}, 3)}", //
        "{{r,p,q,r,p,a,b,p},{q,r,p,a,b,p,q,r}}");
    // and its start for PadRight
    check("{PadRight({a,b}, 8, {p,q,r}, 1), PadRight({a,b}, 8, {p,q,r}, 3)}", //
        "{{r,a,b,r,p,q,r,p},{p,q,r,a,b,r,p,q}}");
    check("PadRight({a,b}, 5, {p,q,r}, 1)==Reverse(PadLeft({b,a}, 5, {r,q,p}, 1))", //
        "True");
    // the list is cut off by the margin
    check("PadLeft({a,b,c}, 4, {p,q}, 2)", //
        "{b,c,p,q}");
  }

  @Test
  public void testUndefinedTerm() {
    // the term for k==4 is 1/0-1/0, the pole cancels only over the common denominator
    check("Check(Sum(1/((k-4)*k)-1/(4*(k-4))+1/(4*k)+3^(-k), {k,1,Infinity}), failed)", //
        "failed");
    check("Check(Sum(1/((k-4)*k)-1/(4*(k-4))+1/(4*k)+3^(-k), {k,4,Infinity}), failed)", //
        "failed");
    // the pole is before the range or between the indices
    check("Sum(1/((k-4)*k)-1/(4*(k-4))+1/(4*k)+3^(-k), {k,5,Infinity})", //
        "1/162");
    check("Sum(1/(k-9/2)-1/(k-7/2)+3^(-k), {k,1,Infinity})", //
        "3/14");
    check("Check(Sum(1/(k-9/2)-1/(k-7/2)+3^(-k), {k,1/2,Infinity}), failed)", //
        "failed");
  }

  @Test
  public void testDivergenceMessageWithParameters() {
    check("Check(Sum(p-q, {k,1,Infinity}), failed)", //
        "failed");
    check("Check(Sum(3^k+y^k, {k,0,Infinity}), failed)", //
        "failed");
    check("Check(Sum(1/k-1/k^s, {k,1,Infinity}), failed)", //
        "failed");
    // nothing is known about h
    check("Check(Sum(1/k+h(k), {k,1,Infinity}), failed)", //
        "Sum(1/k+h(k),{k,1,Infinity})");
    // the logarithm cancels the divergence of 1/k
    check("Check(Sum(1/k-Log(1+1/k), {k,1,Infinity}), failed)", //
        "EulerGamma");
  }

  @Test
  public void testSymbolicOrderAtSingularity() {
    check("SeriesCoefficient(3*Log(x), {x,0,n})", //
        "SeriesCoefficient(3*Log(x),{x,0,n})");
    check("SeriesCoefficient(Log(x), {x,0,n})", //
        "SeriesCoefficient(Log(x),{x,0,n})");
    check("SeriesCoefficient(4*ArcTanh(x), {x,1,n})", //
        "SeriesCoefficient(4*ArcTanh(x),{x,1,n})");
    check("SeriesCoefficient(3*Log(x), {x,5,n})", //
        "Piecewise({{(3*(-1)^(1+n))/(5^n*n),n>=1},{3*Log(5),n==0}},0)");
  }

  @Test
  public void testLargeOrders() {
    check("SeriesCoefficient(E^(2/x), {x,0,-4000})", //
        "SeriesCoefficient(E^(2/x),{x,0,-4000})");
    check("SeriesCoefficient(E^(1/x^3), {x,0,-3*10^12})", //
        "SeriesCoefficient(E^(1/x^3),{x,0,-3000000000000})");
    check("{SeriesCoefficient(E^(1/x), {x,0,-30})==1/30!, SeriesCoefficient(E^(1/x), {x,0,10^12})}", //
        "{True,0}");
    // too many terms to expand
    check("SeriesCoefficient((2+x+E^x+Cos(x))^40, {x,0,n})", //
        "SeriesCoefficient((2+E^x+x+Cos(x))^40,{x,0,n})");
    check("FreeQ(SeriesCoefficient((E^x-1)^20, {x,0,n}), SeriesCoefficient)", //
        "True");
  }
}
