package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * The convergence of series whose terms are compared with <code>1/n, 1/(n*Log(n)),...</code>, of series
 * over all integers, and of series with a parameter in a factorial or in an exponent.
 */
public class SumConvergenceGrowthTest extends ExprEvaluatorTestCase {

  @Test
  public void testParametersOfFactorials() {
    check("SumConvergence(Pochhammer(b,k)/k!,k)", //
        "Re(b)<0||b==0");
    check("SumConvergence(Pochhammer(b,k)*y^k/k!,k,Assumptions->Element(b,Integers)&&b<=0)", //
        "True");
    check("SumConvergence(Product((3*j-1)/(3*j),{j,1,k})^p,k,Assumptions->Element(p,Reals))", //
        "p>3");
    check("SumConvergence(Binomial(b,k),k)", //
        "Re(b)>-1");
    check("SumConvergence((Binomial(2*k,k)/4^k)^p,k)", //
        "Re(p)>2");
  }

  @Test
  public void testParametersInExponents() {
    check("SumConvergence(Cos(y)^k,k,Assumptions->Element(y,Reals))", //
        "Abs(Cos(y))<1");
    check("SumConvergence(E^(-2*k^r),k,Assumptions->Element(r,Reals))", //
        "r>0");
    check("SumConvergence(Sin(2/k^p),k,Assumptions->p>0)", //
        "p>1");
    check("SumConvergence(E^(-b*k^2)/k,k,Assumptions->Element(b,Reals))", //
        "b>0");
  }

  @Test
  public void testAllIntegers() {
    check("SumConvergence(1/((k-b)^2),{k,-Infinity,Infinity})", //
        "b∉Integers");
    check("SumConvergence(1/(k^2+5),{k,-Infinity,Infinity})", //
        "True");
    check("SumConvergence(1/k,{k,-Infinity,Infinity})", //
        "False");
    check("SumConvergence(E^(-b*k^2),{k,-Infinity,Infinity})", //
        "Re(b)>0");
  }

  @Test
  public void testPolesOnTheRange() {
    check("SumConvergence(1/(k^2-b^2),{k,1,Infinity})", //
        "(b∉Integers||b<1)&&(-b∉Integers||b>-1)");
  }

  @Test
  public void testLogarithmicTest() {
    check("SumConvergence(1/Log(k)^(2*k),k)", //
        "True");
    check("SumConvergence(k^(-2*Log(k)),k)", //
        "True");
    check("SumConvergence(1/Log(k)^Log(Log(k)),k)", //
        "False");
    check("SumConvergence(k^Log(k)/3^k,k)", //
        "True");
    check("SumConvergence((1-2/k)^(k^(3/2)),k)", //
        "True");
    check("SumConvergence(Sin(2/k)^k,k)", //
        "True");
    check("SumConvergence(1/k^(1+2/Sqrt(Log(k))),k)", //
        "True");
    check("SumConvergence(1/k^(1+2/Log(Log(k))),k)", //
        "True");
    check("SumConvergence(1/(k*Log(k)*Log(Log(k))*Log(Log(Log(k)))^3),k)", //
        "True");
    check("SumConvergence(1/(k*Log(k)*Log(Log(k))*Log(Log(Log(k)))),k)", //
        "False");
    check("SumConvergence(1/Ceiling(k^(4/3)),k)", //
        "True");
  }

  @Test
  public void testFastPhases() {
    // the terms near a stationary phase add up
    check("SumConvergence(E^(I*k^(4/3))/k^(1/4),k)", //
        "False");
    check("SumConvergence(E^(I*k^(4/3))/k^(1/3),k)", //
        "False");
    check("SumConvergence(E^(I*k^(4/3))/k,k)", //
        "True");
  }

  @Test
  public void testMethods() {
    check("SumConvergence(y^k/k^3,k,Method->\"RaabeTest\",Assumptions->y>0)", //
        "y<=1");
    check("SumConvergence(E^(-k/Log(k)),k,Method->\"IntegralTest\")", //
        "True");
  }

  @Test
  public void testReciprocalGammaAtPoles() {
    // the terms with a negative index are 0
    check("SumConvergence(3^k/Gamma(k),{k,-Infinity,Infinity})", //
        "True");
    check("SumConvergence(1/(k+2)!,{k,-Infinity,Infinity})", //
        "True");
    check("SumConvergence(1/Gamma(2-k),k)", //
        "True");
    check("SumConvergence(1/Gamma(k+1/3),{k,-Infinity,Infinity})", //
        "False");
  }

  @Test
  public void testFiniteBinomialSum() {
    check("SumConvergence(Binomial(m,k)*3^k,k,Assumptions->Element(m,Integers)&&m>=0)", //
        "True");
    check("SumConvergence((-1)^k*k*Binomial(m,k),k,Assumptions->Element(m,Integers)&&m>=0)", //
        "True");
    check("SumConvergence((-1)^k*Binomial(m,k),k)", //
        "Re(m)>0||m==0");
    check("SumConvergence(Binomial(m,k)*3^k,k)", //
        "False");
  }

  @Test
  public void testRangeFromNegativeInfinity() {
    check("SumConvergence(1/k^4,{k,-Infinity,-1})", //
        "True");
    check("SumConvergence(1/k,{k,-Infinity,-2})", //
        "False");
    check("SumConvergence(1/k^4,{k,-Infinity,3})", //
        "False");
  }
}
