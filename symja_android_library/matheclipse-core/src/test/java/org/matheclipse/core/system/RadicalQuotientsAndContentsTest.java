package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * Sums of quotients and radicals without variables, contents of polynomials with rational
 * coefficients, division modulo a prime with parameters, limits of products with a saturated sum,
 * and exact results from inexact input.
 */
public class RadicalQuotientsAndContentsTest extends ExprEvaluatorTestCase {

  @Test
  public void testTogetherSameNumericDenominator() {
    check("Together(1/(1/3+Sqrt(5))+1/(1+3*Sqrt(5)))", //
        "4/(1+3*Sqrt(5))");
    check("Together(2/(2+7*Sqrt(3)+Sqrt(11))+7*Sqrt(3)/(2+7*Sqrt(3)+Sqrt(11))"
        + "+Sqrt(11)/(2+7*Sqrt(3)+Sqrt(11)))", //
        "1");
    check("Simplify((1/(1+2*Sqrt(7)+3/5*Sqrt(13))+10*Sqrt(7)/(5+10*Sqrt(7)+3*Sqrt(13))"
        + "+3*Sqrt(13)/(5+10*Sqrt(7)+3*Sqrt(13)))^(1/3))", //
        "1");
  }

  @Test
  public void testSimplifyMultiplesOfOneRadical() {
    check("Together(Pi*Sqrt(5/7)-Pi*Sqrt(7/5))", //
        "(-2*Pi)/Sqrt(35)");
    // Sqrt(330) times 1/110, -1/66 and 1/165
    check("Simplify(Sqrt(3/110)-Sqrt(5/66)+Sqrt(2/165))", //
        "0");
    check("Simplify(3*Sqrt(3/110)-Sqrt(5/66)-2*Sqrt(2/165))", //
        "0");
  }

  @Test
  public void testFactorTermsListRationalContent() {
    // a term without a number has the coefficient 1
    check("FactorTermsList(x^3+2/5*x*y-4/5*y)", //
        "{1/5,5*x^3-4*y+2*x*y}");
    check("FactorTermsList(1/2+a*b)", //
        "{1/2,1+2*a*b}");
    check("FactorTermsList(1/5*(10*a*b+15*a))", //
        "{1,3*a+2*a*b}");
  }

  @Test
  public void testPolynomialDivisionModulusWithParameter() {
    check("PolynomialQuotientRemainder(x^2+a,x-3,x,Modulus->11)", //
        "{3+x,9+a}");
    check("PolynomialRemainder(x^3+a*x+b,2*x-1,x,Modulus->5)", //
        "2+3*a+b");
    check("PolynomialQuotient(x^2+a*x,x+a,x,Modulus->3)", //
        "x");
    // the divisor is 0 modulo 3
    check("PolynomialRemainder(x^2+a,3*x+6*a,x,Modulus->3)", //
        "PolynomialRemainder(a+x^2,6*a+3*x,x,Modulus->3)");
  }

  @Test
  public void testLimitOfProductWithSaturatedSum() {
    check("Limit((Tanh(x)+E^(-x))*(Sqrt(x^2+6*x)-x),x->Infinity)", //
        "3");
    check("Limit((3*Tanh(2*x)+E^(-x))*x*Sin(5/x),x->Infinity)", //
        "15");
    check("Limit((Sqrt(x^2+6*x)-x)/(Coth(x)+E^(-x)),x->Infinity)", //
        "3");
    // the limit of the sum is 0
    check("Limit(E^(2*x)*(Tanh(x)-1),x->Infinity)", //
        "-2");
  }

  @Test
  public void testSubsetsLimitAboveCount() {
    check("Subsets({a,b},{1},5)", //
        "{{a},{b}}");
    check("Subsets({},{0},3)", //
        "{{}}");
    check("Subsets({a,b,c},{2},{2,9})", //
        "{{a,c},{b,c}}");
    check("Subsets({a,b,c},{2},{9,1,-2})", //
        "{{b,c},{a,b}}");
    check("Subsets({a,b,c},{2},-9)", //
        "{{a,b},{a,c},{b,c}}");
    check("Subsets({a,b,c},{2},{7})", //
        "{}");
  }

  @Test
  public void testProjectionOfOrthogonalWithFunction() {
    check("Projection({0,0},{2,5},Total({1,3}*#1*#2)&)", //
        "{0,0}");
    check("Projection({3,-1},{1,1},Total({1,3}*#1*#2)&)", //
        "{0,0}");
  }

  @Test
  public void testSumOfRoundedNumbersIsExact() {
    check("Sum(Floor(0.7*k),{k,1,6})", //
        "12");
    check("Product(Ceiling(1.2*k),{k,1,3})", //
        "24");
    check("Sum(0.5*k,{k,1,4})", //
        "5.0");
  }

  @Test
  public void testVarianceOfExactColumn() {
    check("Variance({{1.5,2},{1.5,5}})", //
        "{0.0,9/2}");
    check("StandardDeviation({{1.5,2},{1.5,4}})", //
        "{0.0,Sqrt(2)}");
  }
}
