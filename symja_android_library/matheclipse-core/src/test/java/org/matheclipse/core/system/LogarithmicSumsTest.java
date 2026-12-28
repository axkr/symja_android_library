package org.matheclipse.core.system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Infinite sums of logarithms of rational functions, and the sums over <code>Zeta(k)</code> which lead
 * to them.
 */
public class LogarithmicSumsTest extends ExprEvaluatorTestCase {

  @Test
  public void testLogarithmsOfLinearFactors() {
    check("Sum(Log(1+3/k)-3/k, {k,1,Infinity})", //
        "-3*EulerGamma-Log(2)-Log(3)");
    check("Sum(Log(1-1/(k+2)^2), {k,1,Infinity})", //
        "Log(2)-Log(3)");
    check("Sum(Log(1-4/(25*k^2)), {k,1,Infinity})", //
        "-Log(2)+Log(5)+Log(5/8+Sqrt(5)/8)/2-Log(Pi)");
    check("Sum((k+1)*Log(1+1/k)-1-1/(2*k), {k,1,Infinity})", //
        "1-EulerGamma/2-Log(2)/2-Log(Pi)/2");
    check("Sum(k^2*Log(1-1/k)+k+1/2+1/(3*k), {k,2,Infinity})", //
        "-11/6+EulerGamma/3+Log(2)/2+2*Log(Glaisher)+Log(Pi)/2");
    check("Sum(k*ArcTanh(1/(2*k))-1/2, {k,1,Infinity})", //
        "1/4-Log(2)/4");
    // the shifts 1/3 and -1/3 have no closed form for the factor k
    check("Sum(2*k*ArcTanh(1/(3*k))-2/3, {k,1,Infinity})", //
        "Sum(-2/3+2*k*ArcTanh(1/(3*k)),{k,1,Infinity})");
  }

  @Test
  public void testLogarithmsOfQuadraticFactors() {
    check("Sum(Log(1+4/k^2), {k,1,Infinity})", //
        "Log((Cosh(Pi)*Sinh(Pi))/Pi)");
    check("Sum(3*Log(1+1/(4*k^2)), {k,1,Infinity})", //
        "3*Log((2*Sinh(Pi/2))/Pi)");
    check("Sum(ArcTanh(1/(2*k^2)), {k,1,Infinity})", //
        "Log(Csc(Pi/Sqrt(2))*Sinh(Pi/Sqrt(2)))/2");
    // the first factor is negative
    check("Sum(Log(1-5/k^2), {k,1,Infinity})", //
        "Sum(Log(1-5/k^2),{k,1,Infinity})");
  }

  @Test
  public void testAlternatingLogarithms() {
    check("Sum((-1)^k*Log(1+1/(2*k)), {k,1,Infinity})", //
        "5/2*Log(2)+Log(Pi)/2-2*LogGamma(1/4)");
    check("Sum((-1)^k*Log(1-1/k), {k,2,Infinity})", //
        "Log(2)-Log(Pi)");
    // the terms don't tend to 0
    check("Sum((-1)^k*Log(2+1/k), {k,1,Infinity})", //
        "Sum((-1)^k*Log(2+1/k),{k,1,Infinity})");
  }

  @Test
  public void testDivergentLogarithms() {
    check("Sum(Log(1+2/k), {k,1,Infinity})", //
        "Sum(Log(1+2/k),{k,1,Infinity})");
    check("Sum(Log(1+1/k)-1/(2*k), {k,1,Infinity})", //
        "Sum(-1/(2*k)+Log(1+1/k),{k,1,Infinity})");
    check("Sum(k*Log(1+1/k), {k,1,Infinity})", //
        "Sum(k*Log(1+1/k),{k,1,Infinity})");
  }

  @Test
  public void testZetaMinusOneOverLinear() {
    check("Sum((Zeta(k)-1)/(k+3), {k,2,Infinity})", //
        "25/12-EulerGamma/4-Log(2)/2-3*Log(Glaisher)-Log(Pi)/2-3/4*Zeta(3)/Pi^2");
    check("Sum((-1)^k*(Zeta(k)-1)/(k+2), {k,2,Infinity})", //
        "-1/3+EulerGamma/3+Log(2)/2+2*Log(Glaisher)-Log(Pi)/2");
    check("Sum((Zeta(k)-1)/(3^k*k), {k,2,Infinity})", //
        "1/3-EulerGamma/3+Log(2)-Log(3)+LogGamma(2/3)");
    check("Sum((Zeta(2*k)-1)/(k+1), {k,1,Infinity})", //
        "3/2-Log(Pi)");
    check("Sum((Zeta(3*k)-1)/k, {k,1,Infinity})", //
        "-Log(Cosh(1/2*Sqrt(3)*Pi)/(3*Pi))");
  }

  @Test
  public void testZetaOverLinear() {
    check("Sum(Zeta(2*k)/(k*9^k), {k,1,Infinity})", //
        "Log(2)-3/2*Log(3)+Log(Pi)");
    check("Sum(Zeta(2*k)/((2*k+3)*4^k), {k,1,Infinity})", //
        "Sum(Zeta(2*k)/(4^k*(3+2*k)),{k,1,Infinity})");
    check("Sum((-1)^k*Zeta(k)/(k*4^k), {k,2,Infinity})", //
        "EulerGamma/4-2*Log(2)+LogGamma(1/4)");
    check("Sum((-1)^k*Zeta(k)*t^k/k, {k,2,Infinity})", //
        "EulerGamma*t+LogGamma(1+t)");
    // diverges
    check("Sum(Zeta(k)/(k+1), {k,2,Infinity})", //
        "Sum(Zeta(k)/(1+k),{k,2,Infinity})");
  }

  @Tag(TestTags.SLOW)
  @Test
  public void testNumericSumOfDivergentParts() {
    check("NSum(Log(1+2/k)-2/k, {k,1,Infinity}, WorkingPrecision->20)", //
        "-1.8475785103630110306");
    check("NSum(1/(k+2)-1/(k+5), {k,1,Infinity}, WorkingPrecision->20)", //
        "0.78333333333333333333");
  }

  @Test
  public void testDivergentZetaSums() {
    // the term with m==1 of the zeta function is the divergent sum of g(k)
    check("Sum((-5/3)^k*Zeta(k)/k, {k,2,Infinity})", //
        "Sum(((-5/3)^k*Zeta(k))/k,{k,2,Infinity})");
    check("Sum((-3)^k*Zeta(2*k)/k, {k,1,Infinity})", //
        "Sum(((-3)^k*Zeta(2*k))/k,{k,1,Infinity})");
    check("Sum((-1)^k*Zeta(k)*k/(k+2), {k,2,Infinity})", //
        "Sum(((-1)^k*k*Zeta(k))/(2+k),{k,2,Infinity})");
    check("Sum((-2/3)^k*Zeta(k)/k, {k,2,Infinity})", //
        "2/3*EulerGamma+Log(2)-Log(3)+LogGamma(2/3)");
  }
}
