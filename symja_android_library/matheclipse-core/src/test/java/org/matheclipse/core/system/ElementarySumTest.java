package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** Sums of trigonometric, hyperbolic, logarithmic and rational summands. */
public class ElementarySumTest extends ExprEvaluatorTestCase {
  @Test
  public void testTrigonometric() {
    check("Sum(Sinh(3*k), {k,0,n})", //
        "Csch(3/2)*Sinh(3/2*n)*Sinh(3/2*(1+n))");
    check("Sum(Sin(k*x), {k,1,n})", //
        "Csc(x/2)*Sin(1/2*n*x)*Sin(1/2*(1+n)*x)");
    check("Sum(Cos(2*k), {k,0,n})", //
        "Cos(n)*Csc(1)*Sin(1+n)");
    check("Sum(Cosh(k*y), {k,1,n})", //
        "-1+Cosh(1/2*n*y)*Csch(y/2)*Sinh(1/2*(1+n)*y)");
  }

  @Test
  public void testLogarithms() {
    check("Sum(Log(k), {k,1,n})", //
        "Log(Pochhammer(1,n))");
  }

  @Test
  public void testTelescoping() {
    check("Sum(ArcTan(k+1)-ArcTan(k), {k,1,n})", //
        "-Pi/4+ArcTan(1+n)");
    check("Sum(Sqrt(k+2)-Sqrt(k), {k,1,n})", //
        "-1-Sqrt(2)+Sqrt(1+n)+Sqrt(2+n)");
  }

  @Test
  public void testIndefinite() {
    check("Sum(1/(k+3), k)", //
        "PolyGamma(0,3+k)");
    check("Sum(1/k^2, k)", //
        "-PolyGamma(1,k)");
    check("Sum(Cos(k*t), k)", //
        "-1/2*Csc(t/2)*Sin(t/2-k*t)");
  }

  @Test
  public void testAlternating() {
    check("Sum((-1)^k/(k^2+9), {k,0,Infinity})", //
        "1/18*(1+3*Pi*Csch(3*Pi))");
    check("Sum((-1)^k/(k^2+9), {k,2,Infinity})", //
        "1/90*(4+15*Pi*Csch(3*Pi))");
    check("Sum((-1)^k/(3*k+2), {k,0,Infinity})", //
        "(2*Pi+Sqrt(3)*Log(3)-Sqrt(3)*Log(12))/(6*Sqrt(3))");
    check("Sum((-1)^k/(2*k+1), {k,3,Infinity})", //
        "1/60*(-52+15*Pi)");
  }

  @Test
  public void testPeriodicIntegrand() {
    check("Integrate(Mod(x,1/2)^2, {x,0,1})", //
        "1/12");
    check("Integrate(Mod(x,3/2), {x,0,5})", //
        "7/2");
    check("Integrate(Quotient(x,Sqrt(2)), {x,0,4})", //
        "8-3*Sqrt(2)");
    check("Integrate(x*Mod(x,Pi), {x,0,7})", //
        "343/3-49*Pi+5/2*Pi^3");
  }

  @Test
  public void testLogarithmOfQuotient() {
    check("Sum(Log((k+2)/(k+1)), {k,1,n})", //
        "-Log(2)+Log(2+n)");
    check("Sum(Log(1-1/k^2), {k,2,n})", //
        "Log((1+n)/(2*n))");
    check("Sum(Log((k-3)/k), {k,1,n})", //
        "Sum(Log((-3+k)/k),{k,1,n})");
  }

  @Test
  public void testAlternatingQuadratic() {
    check("Sum((-1)^k*(k+2)/(k^2+4*k+7), {k,1,Infinity})", //
        "1/4*(PolyGamma(0,3/2-I*1/2*Sqrt(3))-PolyGamma(0,2-I*1/2*Sqrt(3)))+1/4*(PolyGamma(\n0,3/2+I*1/2*Sqrt(3))-PolyGamma(0,2+I*1/2*Sqrt(3)))");
    check("N(Sum((-1)^k/(k^2+3*k+5), {k,0,Infinity}),20)", //
        "0.12969405993121942595");
  }
}
