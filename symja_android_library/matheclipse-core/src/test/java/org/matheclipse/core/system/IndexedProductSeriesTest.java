package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * Series of infinite sums and products whose terms vanish (or whose factors tend to <code>1</code>)
 * to an order which grows with the index, and series of <code>Binomial</code> and
 * <code>FactorialPower</code> with an integer order.
 */
public class IndexedProductSeriesTest extends ExprEvaluatorTestCase {

  @Test
  public void testSumOfFunctionsOfIndexedPowers() {
    // E^u-1 with u == x^k/(1+x)
    check("Series(Sum(E^(x^k/(1+x))-1, {k,1,Infinity}), {x,0,4})", //
        "x+x^2/2+x^3/6+37/24*x^4+O(x)^5");
    // a function of a vanishing argument to the power k
    check("Series(Sum(Sin(3*x)^k/k!, {k,1,Infinity}), {x,0,3})", //
        "3*x+9/2*x^2+O(x)^4");
    check("Series(Sum(Log(1+2*x^k)^k, {k,1,Infinity}), {x,0,5})", //
        "2*x-2*x^2+8/3*x^3+32/5*x^5+O(x)^6");
    // the constants in the denominators depend on k
    check("Series(Sum(x^k/(k!-x^k), {k,1,Infinity}), {x,0,4})", //
        "x+3/2*x^2+7/6*x^3+31/24*x^4+O(x)^5");
    check("Series(Sum(((1-x)^k-1)^k, {k,1,Infinity}), {x,0,3})", //
        "-x+4*x^2-31*x^3+O(x)^4");
    check("SeriesCoefficient(Sum(Tanh(x^k)^2, {k,1,Infinity}), {x,0,4})", //
        "1/3");
  }

  @Test
  public void testSumWithLaterStart() {
    // E^(x^k)-1 vanishes for k >= 1 only
    check("Series(Sum(E^(x^k)-1, {k,0,Infinity}), {x,0,3})", //
        "-1+E+x+3/2*x^2+7/6*x^3+O(x)^4");
    // Binomial(3,k) vanishes for k > 3 only
    check("Series(Sum(Binomial(3+x^k,k), {k,1,Infinity}), {x,0,2})", //
        "7+x+5/2*x^2+O(x)^3");
  }

  @Test
  public void testSumWithConstantTerms() {
    // the terms don't vanish at x == 0
    check("Series(Sum(Cosh(x^k)/3^k, {k,1,Infinity}), {x,0,2})", //
        "Series(Sum(Cosh(x^k)/3^k,{k,1,Infinity}),{x,0,2})");
    // an unknown constant may be a zero of the denominator
    check("Series(Sum(x^k/(c+k+x^k), {k,1,Infinity}), {x,0,2})", //
        "Series(Sum(x^k/(c+k+x^k),{k,1,Infinity}),{x,0,2})");
  }

  @Test
  public void testInfiniteProduct() {
    check("Series(Product((1-x^k)^2/(1-3*x^k+x^(2*k)), {k,1,Infinity}), {x,0,5})", //
        "1+x+4*x^2+10*x^3+29*x^4+72*x^5+O(x)^6");
    check("Series(Product(1+x^k/k!, {k,1,Infinity}), {x,0,4})", //
        "1+x+x^2/2+2/3*x^3+5/24*x^4+O(x)^5");
    check("Series(Product((1-x^k)^(-k^2), {k,1,Infinity}), {x,0,4})", //
        "1+x+5*x^2+14*x^3+40*x^4+O(x)^5");
    check("SeriesCoefficient(Product(Cosh(x^k), {k,1,Infinity}), {x,0,4})", //
        "13/24");
    // an inner finite sum
    check("Series(Product(1+Sum(x^(j*k), {j,1,2}), {k,1,Infinity}), {x,0,5})", //
        "1+x+2*x^2+2*x^3+4*x^4+5*x^5+O(x)^6");
  }

  @Test
  public void testInfiniteProductWithPole() {
    // the first factor is 1+1/x
    check("Series(Product(1+x^(k-2), {k,1,Infinity}), {x,0,2})", //
        "2/x+4+4*x+6*x^2+O(x)^3");
  }

  @Test
  public void testTwoSidedProduct() {
    check("Series(Product(1+x^(k^2), {k,-Infinity,Infinity}), {x,0,5})", //
        "2+4*x+2*x^2+4*x^4+8*x^5+O(x)^6");
    // the poles of one half lower the order of the other one
    check("Series(Product(1+x^(k^2-2)/(k^2+3), {k,-Infinity,Infinity}), {x,0,2})", //
        "1/(48*x^4)+1/(6*x^3)+45/(112*x^2)+23/(42*x)+873/784+43/294*x+691/2352*x^2+O(x)^3");
    check("Series(Product(1+x^(k^2-2)/(k^2+3), {k,-6,6}), {x,0,2})", //
        "1/(48*x^4)+1/(6*x^3)+45/(112*x^2)+23/(42*x)+873/784+43/294*x+691/2352*x^2+O(x)^3");
  }

  /** An outer value of the index is no value of it in the factors, but it is one in the bounds. */
  @Test
  public void testProductIndexWithValue() {
    check("j=2; Product(5+j, {j,1,m})", //
        "Gamma(6+m)/120");
    check("j=2; Product(1+4/j^2, {j,1,Infinity})", //
        "(Cosh(Pi)*Sinh(Pi))/Pi");
    check("j=2; Product(7+x^j, {j,1,m})", //
        "Product(7+x^j,{j,1,m})");
    check("j=3; Product(j+1, {j,1,j})", //
        "24");
    check("j=3; {Product(j, {i,1,m}), j}", //
        "{3^m,3}");
  }

  @Test
  public void testIndexWithValue() {
    check("k=3; Series(Product(1+x^(k^2)/(k^2+2), {k,-Infinity,Infinity}), {x,0,4})", //
        "3/2+x+x^2/6+x^4/2+O(x)^5");
    check("Series(Sum(x^(k^2)/(2+x^(k^2)), {k,-Infinity,Infinity}), {x,0,3})", //
        "1/3+x-x^2/2+x^3/4+O(x)^4");
    check("j=2; Series(Sum(x^m/Product(3+x^j, {j,1,m}), {m,0,Infinity}), {x,0,3})", //
        "1+x/3+x^3/27+O(x)^4");
  }

  @Test
  public void testSumWithParameter() {
    check("Series(Sum(x^(k^2)/(b-x)^k, {k,0,Infinity}), {x,0,3})", //
        "1+x/b+x^2/b^2+x^3/b^3+O(x)^4");
    check("SeriesCoefficient(Sum((b+x)^k*g(k), {k,0,m}), {x,0,1})", //
        "Sum((k*g(k))/b^(1-k),{k,0,m})");
  }

  @Test
  public void testSumWithInnerProduct() {
    check("Series(Sum(x^k/Product(4-x^j, {j,1,k}), {k,0,Infinity}), {x,0,3})", //
        "1+x/4+x^2/8+3/64*x^3+O(x)^4");
    // the constants of the factors depend on the inner index
    check("Series(Sum(x^k/Product(j+2+x^j, {j,1,k}), {k,0,Infinity}), {x,0,2})", //
        "1+x/3-x^2/36+O(x)^3");
    // the factors vanish at x == 0 for k == 2
    check("Series(Sum(x^k/Product(k-2+x^j, {j,1,k}), {k,0,Infinity}), {x,0,2})", //
        "1/x+1-x-x^2+O(x)^3");
  }

  @Test
  public void testDenominatorWithManyTerms() {
    check("With({d=Sum(x^(i*k), {i,0,20})}, Series(Sum(x^(2*k)/d, {k,1,Infinity}), {x,0,6}))", //
        "x^2-x^3+x^4+O(x)^7");
  }

  @Test
  public void testProductWithoutLimitOne() {
    // the factors tend to 2
    check("Series(Product(2+x^k, {k,1,Infinity}), {x,0,2})", //
        "Series(Product(2+x^k,{k,1,Infinity}),{x,0,2})");
    check("Series(Product(1+1/3^k+x^k, {k,1,Infinity}), {x,0,2})", //
        "Series(Product(1+3^(-k)+x^k,{k,1,Infinity}),{x,0,2})");
  }

  @Test
  public void testBinomialSeries() {
    check("Series(Binomial(x,8), {x,0,2})", //
        "-x/8+363/1120*x^2+O(x)^3");
    check("Series(Binomial(x^2,6), {x,0,4})", //
        "-x^2/6+137/360*x^4+O(x)^5");
    check("Series(Sum(Binomial(x^n,n), {n,0,7}), {x,0,7})", //
        "1+x-x^2/2+x^3/3+x^4/4+x^5/5-2/3*x^6+x^7/7+O(x)^8");
    check("Series(Binomial(x,-2), {x,0,2})", //
        "O(x)^3");
  }

  @Test
  public void testFactorialPowerSeries() {
    check("Series(FactorialPower(x^3,3), {x,0,9})", //
        "2*x^3-3*x^6+x^9+O(x)^10");
    check("Series(FactorialPower(x,3,2), {x,0,3})", //
        "8*x-6*x^2+x^3+O(x)^4");
    check("Series(FactorialPower(x,-2), {x,0,2})", //
        "1/2-3/4*x+7/8*x^2+O(x)^3");
  }

  @Test
  public void testFactorialPowerDerivative() {
    check("D(FactorialPower(x,n), x)", //
        "FactorialPower(x,n)*(PolyGamma(0,1+x)-PolyGamma(0,1-n+x))");
    check("D(FactorialPower(x,n), n)", //
        "FactorialPower(x,n)*PolyGamma(0,1-n+x)");
    // the derivative of a polynomial at its zeros
    check("D(FactorialPower(x,4), x) /. {{x->0},{x->1},{x->3},{x->5}}", //
        "{-6,2,6,154}");
    check("Expand(D(FactorialPower(x,3,h), x))", //
        "2*h^2-6*h*x+3*x^2");
    check("D(FactorialPower(x,n,h), x)", //
        "(FactorialPower(x,n,h)*(PolyGamma(0,1+x/h)-PolyGamma(0,1-n+x/h)))/h");
    check("Expand(D(FactorialPower(x,3), {x,2}))", //
        "-6+6*x");
    // the function vanishes at the integers n > x
    check("Derivative(0,1)[FactorialPower][4,5]", //
        "-24");
    check("Derivative(0,1)[FactorialPower][4,7]", //
        "-48");
    check("Derivative(0,2)[FactorialPower][4,7]", //
        "Derivative(0,2)[FactorialPower][4,7]");
  }

  @Test
  public void testFactorialPowerInTheOrder() {
    check("Limit(FactorialPower(4,n)/(n-5), n->5)", //
        "-24");
    check("Series(FactorialPower(4,n), {n,6,1})", //
        "24*(-6+n)+O(-6+n)^2");
    check("Limit(Binomial(2,n)/(n-3), n->3)", //
        "-1/3");
  }

  @Test
  public void testFactorialPowerSeriesCoefficient() {
    check("SeriesCoefficient(FactorialPower(x,4), {x,3,1})", //
        "6");
    check("SeriesCoefficient(FactorialPower(x,5), {x,0,1})", //
        "24");
    check("SeriesCoefficient(Binomial(x,6), {x,5,1})", //
        "1/6");
    check("SeriesCoefficient(FactorialPower(4,n), {n,5,1})", //
        "-24");
  }

  @Test
  public void testPolyGammaAtZero() {
    check("{PolyGamma(0), PolyGamma(0,0), PolyGamma(3,0)}", //
        "{ComplexInfinity,ComplexInfinity,ComplexInfinity}");
  }

  @Test
  public void testFactorialPowerLimit() {
    check("Limit(Binomial(x,8)/x, x->0)", //
        "-1/8");
    check("Limit(FactorialPower(x,4)/x, x->0)", //
        "-6");
    check("Limit(Binomial(x,10)/x^10, x->Infinity)", //
        "1/3628800");
    // a removable singularity and a pole of the argument
    check("Limit((x+2)*FactorialPower(x,-3), x->-2)", //
        "-1");
    check("Limit(x^7*Binomial(1/x,7), x->0)", //
        "1/5040");
    check("Limit(Binomial(x,9), x->-Infinity)", //
        "-Infinity");
  }

  @Test
  public void testLimitWithParameter() {
    check("Limit(Binomial(x,7)/x^b, x->Infinity)", //
        "ConditionalExpression(Infinity,b<7)");
    check("Limit(x^b*FactorialPower(x,4), x->Infinity)", //
        "ConditionalExpression(Infinity,b>-4)");
    check("Limit(Binomial(2*x+1,4)*Sin(1/x^4), x->-Infinity)", //
        "2/3");
    check("Limit(Binomial(x,5)/b^x, x->Infinity)", //
        "ConditionalExpression(Infinity,Log(b)<0)");
    // the coefficient is part of the value
    check("Limit(-3*x^(2-b), x->Infinity)", //
        "ConditionalExpression(-Infinity,b<2)");
  }

  @Test
  public void testSeriesAtBranchPoint() {
    // ArcCos(1-x^5) starts with Sqrt(2)*x^(5/2)
    check("Series(x+ArcCos(1-x^5), {x,0,2})", //
        "x+O(x)^(5/2)");
    check("Series(ArcSin(1-x^7), {x,0,3})", //
        "Pi/2+O(x)^(7/2)");
    // the product ends as the one of Sqrt(x^7)*x^4
    check("Series(ArcCos(1-x^7)*x^4, {x,0,7})", //
        "(Sqrt(2)*Sqrt(x^7)*x^(15/2))/x^(7/2)+O(x)^8");
    check("Series(ProductLog(-1/E+x^7), {x,0,3})", //
        "-1+O(x)^(7/2)");
    check("Limit((Pi/2-ArcSin(1-x^20))^2/x^20, x->0)", //
        "2");
  }

  @Test
  public void testSeriesOfVanishingTerm() {
    // Log(3+8*x^8) is constant up to the order 6
    check("Series(Log(3+8*x^8)+x^6, {x,0,6})", //
        "Log(3)+x^6+O(x)^7");
    check("Series(Exp(x^9), {x,0,4})", //
        "1+O(x)^5");
  }

  @Test
  public void testIntegerCoefficientOfRationalSeries() {
    // the constant term 1 of the argument is the branch value of the logarithm
    check("Series(Log((1+3*x)/(1-2*x)), {x,0,3})", //
        "5*x-5/2*x^2+35/3*x^3+O(x)^4");
    check("SeriesData(x,0,{1,5},0,2,1)===Series((1+3*x)/(1-2*x), {x,0,1})", //
        "True");
  }

  @Test
  public void testLimitWithVariableStep() {
    // the step of the factorial power depends on the limit variable
    check("Limit(FactorialPower(x,3,x)/x^2, x->Infinity)", //
        "0");
    check("Limit(FactorialPower(x,3,3*x)/x^3, x->Infinity)", //
        "10");
    check("Limit(FactorialPower(x,5,h)/x^5, x->Infinity)", //
        "1");
  }

  @Test
  public void testLimitWithConditionalQuotient() {
    // Infinity*0 isn't the value of a ConditionalExpression
    check("Limit(5*x^b/(2+x^b), x->Infinity)", //
        "Limit((5*x^b)/(2+x^b),x->Infinity)");
    check("Limit(5*b^x/(2+b^x), x->Infinity)", //
        "Limit((5*b^x)/(2+b^x),x->Infinity)");
    check("Limit(5*x^b, x->Infinity)", //
        "ConditionalExpression(Infinity,b>0)");
  }

  @Test
  public void testLimitAtSymbolicPoint() {
    check("Limit(Binomial(x,500), x->a)", //
        "Binomial(a,500)");
    check("Limit(FactorialPower(x,4), x->a)", //
        "FactorialPower(a,4)");
    // a zero of 1/Gamma(1+a-n)
    check("Limit(FactorialPower(a,n)/(n-a-1), n->a+1)", //
        "-Gamma(1+a)");
    check("Limit(Binomial(x,8)/(x-3), x->3)", //
        "1/280");
  }

  @Test
  public void testSteppedFactorialPowerDerivativeAtZero() {
    check("Derivative(1,0,0)[FactorialPower][3/2,7/2,1]", //
        "Derivative(1,0,0)[FactorialPower][3/2,7/2,1]");
    check("Derivative(2,0,0)[FactorialPower][4,40,1]", //
        "Derivative(2,0,0)[FactorialPower][4,40,1]");
    check("Derivative(1,0,0)[FactorialPower][4,3,2]", //
        "8");
  }

  @Test
  public void testInverseHaversineAtBranchPoint() {
    // InverseHaversine(1-u) == Pi-2*Sqrt(u)+...
    check("Series(InverseHaversine(1-x^7), {x,0,3})", //
        "Pi+O(x)^(7/2)");
    check("Series(x+InverseHaversine(x^3), {x,0,1})", //
        "x+O(x)^(3/2)");
    check("Series(ArcSinh(I+x^7), {x,0,3})", //
        "I*1/2*Pi+O(x)^(7/2)");
  }

  @Test
  public void testSumWithInnerInfiniteSum() {
    check("Series(Sum(x^n*Sum((n+k)^k*x^k, {k,0,Infinity}), {n,1,Infinity}), {x,0,3})", //
        "x+3*x^2+13*x^3+O(x)^4");
    check("Series(Sum(Sum((n+k)^k*x^k/k!, {k,1,Infinity})^n/n!, {n,1,Infinity}), {x,0,3})", //
        "2*x+9*x^2+136/3*x^3+O(x)^4");
    check("Series(Product(1+x^n*Sum((n+k)^k*x^k, {k,0,Infinity}), {n,1,Infinity}), {x,0,4})", //
        "1+x+3*x^2+14*x^3+91*x^4+O(x)^5");
    check("Series(Sum(x^n/Sum((n+k)^k*x^k/k!, {k,0,Infinity}), {n,1,Infinity}), {x,0,3})", //
        "x-x^2-5/2*x^3+O(x)^4");
    // the first terms of the inner sum have a pole
    check("Series(Sum(x^n*Sum((n+k)^k*x^(k^2-3*k), {k,0,Infinity}), {n,1,Infinity}), {x,0,3})", //
        "11/x+19+94*x+167*x^2+272*x^3+O(x)^4");
    // the inner index has a value
    check("k=3;Series(Sum(x^n*Sum((n+k)^k*x^k, {k,1,Infinity}), {n,1,Infinity}), {x,0,3})", //
        "2*x^2+12*x^3+O(x)^4");
    // the terms of the inner sum don't vanish
    check("Series(Sum(x^n*Sum(Cos((n+k)*x^k), {k,0,Infinity}), {n,1,Infinity}), {x,0,3})", //
        "Series(Sum(x^n*Sum(Cos((k+n)*x^k),{k,0,Infinity}),{n,1,Infinity}),{x,0,3})");
  }

  @Test
  public void testFunctionOfInfiniteSum() {
    check("Series(Log(Sum((2+k)^k*x^k, {k,0,Infinity}))^2, {x,0,3})", //
        "9*x^2+69*x^3+O(x)^4");
    check("Series(Sum(Log(Sum((n+k)^k*x^k, {k,0,Infinity}))^n, {n,1,Infinity}), {x,0,3})", //
        "2*x+16*x^2+545/3*x^3+O(x)^4");
    check("Series(Sum((Exp(Sum((n+k)^k*x^k, {k,1,Infinity}))-1)^n, {n,1,Infinity}), {x,0,3})", //
        "2*x+20*x^2+811/3*x^3+O(x)^4");
  }

  @Test
  public void testExponentialOrder() {
    check("Series(Sum(x^(3^k)/5^k, {k,0,Infinity}), {x,0,12})", //
        "x+x^3/5+x^9/25+O(x)^13");
    check("Series(Product(1-x^(2^k), {k,0,Infinity}), {x,0,8})", //
        "1-x-x^2+x^3-x^4+x^5+x^6-x^7-x^8+O(x)^9");
    check("Series(Sum(x^(2^k-1)/(1+x^(2^k)), {k,0,Infinity}), {x,0,9})", //
        "1+x^2-x^3+x^4+x^6-2*x^7+x^8+O(x)^10");
    // the exponent falls first
    check("Series(Sum(x^(2^k-3*k), {k,0,Infinity}), {x,0,12})", //
        "1/x^2+2/x+x+x^4+O(x)^13");
    // no term of a fixed order is the last one
    check("Series(Sum(x^(5*k-2^k), {k,0,Infinity}), {x,0,4})", //
        "Series(Sum(x^(-2^k+5*k),{k,0,Infinity}),{x,0,4})");
  }

  @Test
  public void testLogarithmOfInfiniteSumAtItsZero() {
    // the sum starts with a power of x: the value of the logarithm is no constant term
    check("Series(Log(Sum((k+1)!*x^k, {k,1,Infinity})), {x,0,2})", //
        "Log(2)+Log(x)+3*x+15/2*x^2+O(x)^3");
    check("Series(Log(Sum(k!*3^k*x^k, {k,1,Infinity}))*x^2+x, {x,0,2})", //
        "x+(Log(3)+Log(x))*x^2+O(x)^3");
    check("Series(ArcTanh(Sum(k!*2^k*x^k, {k,0,Infinity})), {x,0,2})", //
        "Log(2)/2-Log(-2*x)/2-3/2*x-25/4*x^2+O(x)^3");
  }

  @Test
  public void testDivergentInnerSum() {
    check("Series(Sum(x^n*Sum(1/(2*j+n), {j,1,Infinity}), {n,1,Infinity}), {x,0,2})", //
        "Series(Sum(x^n*Sum(1/(2*j+n),{j,1,Infinity}),{n,1,Infinity}),{x,0,2})");
    check("Series(Sum(x^n*Sum(1/(j+n)^2, {j,1,Infinity}), {n,1,Infinity}), {x,0,2})", //
        "(-1+Pi^2/6)*x+(-5/4+Pi^2/6)*x^2+O(x)^3");
  }

  @Test
  public void testExponentialOrderUsesFewTerms() {
    check("TimeConstrained(SeriesCoefficient(Sum(Sin(x^(3^k)), {k,4,Infinity}), {x,0,729}), 10)", //
        "302401/362880");
    check("TimeConstrained(SeriesCoefficient(Product(1/(1-x^(2^k)), {k,0,Infinity}), {x,0,600}), 5)", //
        "77694142");
    check("Series(Sum(x^(k*3^k), {k,0,Infinity}), {x,0,90})", //
        "1+x^3+x^18+x^81+O(x)^91");
    check("Series(Sum(x^(2^k-5*k), {k,0,Infinity}), {x,0,9})", //
        "1/x^7+1/x^6+1/x^4+1/x^3+x+x^7+O(x)^10");
  }

  @Test
  public void testNonAnalyticFunctionOfInfiniteSum() {
    // the infinite sum is expanded inside of a function without a power series
    check("Series(Abs(Sum((k+1)!*x^k,{k,1,Infinity})),{x,0,2})", //
        "Abs(2*x+6*x^2+O(x)^3)");
    check("Series(Conjugate(Sum((k+1)!*x^k,{k,1,Infinity})),{x,0,2})", //
        "Conjugate(2*x+6*x^2+O(x)^3)");
    check("Series(Cos(Sum((k+1)!*x^k,{k,1,Infinity})),{x,0,3})", //
        "1-2*x^2-12*x^3+O(x)^4");
  }

  /** The exponents are functions of the index which increase with every step. */
  @Test
  public void testIncreasingExponents() {
    check("Series(Product(1+x^Fibonacci(2*k),{k,1,Infinity}),{x,0,12})", //
        "1+x+x^3+x^4+x^8+x^9+x^11+x^12+O(x)^13");
    check("Normal(Series(Product(1/(1-x^Fibonacci(k+1)),{k,1,Infinity}),{x,0,30}))"
        + "-Normal(Series(Product(1/(1-x^Fibonacci(k+1)),{k,1,8}),{x,0,30}))", //
        "0");
    check("SeriesCoefficient(Product(1/(1-x^Prime(k)),{k,1,Infinity}),{x,0,25})"
        + "==Length(IntegerPartitions(25,All,Prime(Range(9))))", //
        "True");
    check("Series(Sum(x^(k!+k),{k,1,Infinity}),{x,0,30})", //
        "x^2+x^4+x^9+x^28+O(x)^31");
    check("Series(Sum((-1)^k*x^LucasL(k),{k,0,Infinity}),{x,0,20})", //
        "-x+x^2+x^3-x^4+x^7-x^11+x^18+O(x)^21");
    check("Series(Sum(x^CatalanNumber(k),{k,2,Infinity}),{x,0,45})", //
        "x^2+x^5+x^14+x^42+O(x)^46");
    // the exponent stays bounded
    check("Series(Sum(x^Mod(k,3),{k,1,Infinity}),{x,0,5})", //
        "Series(Sum(x^Mod(k,3),{k,1,Infinity}),{x,0,5})");
  }
}
