package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** Series whose terms are double factorials, Fibonacci numbers or large powers. */
public class SeriesOfSequencesTest extends ExprEvaluatorTestCase {

  @Test
  public void testDoubleFactorialSeries() {
    check("Sum((-1)^k/((2*k-1)!!*(2*k+1)!!),{k,1,Infinity})", //
        "-1/2*Pi*StruveH(1,1)");
    check("Sum(k*(2*k-1)!!/(2*k)!!/4^k,{k,0,Infinity})", //
        "1/(3*Sqrt(3))");
  }

  @Test
  public void testDoubleFactorialOfOddSlope() {
    check("Sum(1/(3^k*k!!),{k,0,Infinity})", //
        "E^(1/18)+E^(1/18)*Sqrt(Pi/2)*Erf(1/(3*Sqrt(2)))");
    check("Sum(k!!,{k,0,Infinity})", //
        "Sum(k!!,{k,0,Infinity})");
  }

  @Test
  public void testDoubleFactorialWithSquares() {
    // Erf is odd: no Sqrt(x^2)
    check("Sum((2*x)^k/k!!,{k,0,Infinity})", //
        "E^(2*x^2)+E^(2*x^2)*Sqrt(Pi/2)*Erf(Sqrt(2)*x)");
    check("Sum((x*y)^(2*k+1)/(2*k+1)!!,{k,0,Infinity})", //
        "E^(1/2*x^2*y^2)*Sqrt(Pi/2)*Erf((x*y)/Sqrt(2))");
  }

  @Test
  public void testFibonacciOverFactorial() {
    check("Sum(Fibonacci(k)/(k!*3^k),{k,0,Infinity})", //
        "(-E^(1/6*(1-Sqrt(5)))+E^(1/6*(1+Sqrt(5))))/Sqrt(5)");
    check("Sum(LucasL(2*k)*x^k/k!,{k,0,Infinity})", //
        "E^(1/2*(3-Sqrt(5))*x)+E^(1/2*(3+Sqrt(5))*x)");
  }

  @Test
  public void testFactoredExponent() {
    check("Sum(y^(3*(k+2))/k!,{k,0,Infinity})", //
        "E^y^3*y^6");
    check("Sum(1/(5^(2*(k+1))*(2*k+1)!),{k,0,Infinity})", //
        "Sinh(1/5)/5");
  }

  @Test
  public void testFractionsWithLargePowers() {
    check("Log2(Denominator(Sum(1/2^k!,{k,0,8})))", //
        "40320");
    check("With({s=1/6^3000+1/6^2999}, {Numerator(s), Denominator(s)==6^3000})", //
        "{7,True}");
    check("With({s=1/6^3000+5/6^3000}, {Numerator(s), Denominator(s)==6^2999})", //
        "{1,True}");
    check("5/2^9000-10/2^9001", //
        "0");
    check("(7^2000/2^9000)*(2^8999/7^2001)", //
        "1/14");
  }
}
