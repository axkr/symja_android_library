package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** Tests for <code>SumConvergence</code>: the growth of the term and power series. */
public class SeriesConvergenceTest extends ExprEvaluatorTestCase {

  @Test
  public void testFactorials() {
    check("SumConvergence(Binomial(3*k,k)*(1/7)^k, k)", //
        "True");
    check("SumConvergence(Binomial(3*k,k)*(1/6)^k, k)", //
        "False");
    // the ratio of two terms tends to 1
    check("SumConvergence(Binomial(2*k,k)^2/16^k, k)", //
        "False");
    check("SumConvergence(Binomial(2*k,k)^3/64^k, k)", //
        "True");
    check("SumConvergence(k^k/(k!*E^k*k), k)", //
        "True");
    check("SumConvergence(k^k/(k!*E^k), k)", //
        "False");
    check("SumConvergence((2*k)!/k^k, k)", //
        "False");
  }

  @Test
  public void testLogarithms() {
    check("SumConvergence(1/(k*Log(k)^(3/2)), k)", //
        "True");
    check("SumConvergence(1/(k*Sqrt(Log(k))), k)", //
        "False");
    check("SumConvergence(Log(k)^4/k^(5/4), k)", //
        "True");
    check("SumConvergence((-1)^k/Log(k)^2, k)", //
        "True");
    check("SumConvergence(HarmonicNumber(k)/k^3, k)", //
        "True");
  }

  @Test
  public void testSmallArguments() {
    check("SumConvergence(Tan(1/k)^2, k)", //
        "True");
    check("SumConvergence(ArcTan(3/k), k)", //
        "False");
    check("SumConvergence(Log(1+2/k^3)*k, k)", //
        "True");
    check("SumConvergence((1+3/k)^k, k)", //
        "False");
    check("SumConvergence(((k+2)/(4*k+1))^k, k)", //
        "True");
  }

  @Test
  public void testBoundedFactor() {
    check("SumConvergence(Sin(k^2)/k^(3/2), k)", //
        "True");
    check("SumConvergence(Cos(3*k)/2^k, k)", //
        "True");
    // not absolutely convergent
    check("SumConvergence(Cos(k)/k, k)", //
        "True");
  }

  @Test
  public void testSumOfTerms() {
    check("SumConvergence((3^k+2)/5^k, k)", //
        "True");
    check("SumConvergence((3^k+5^k)/(5^k*k), k)", //
        "False");
    check("SumConvergence(1/k-1/(k+3), k)", //
        "True");
  }

  @Test
  public void testPowerSeries() {
    check("SumConvergence(z^k/Sqrt(k), k)", //
        "Abs(z)<=1&&z!=1");
    check("SumConvergence(z^k/k^3, k)", //
        "Abs(z)<=1");
    check("SumConvergence(k*z^k, k)", //
        "Abs(z)<1");
    check("SumConvergence((z+3)^k/(k*4^k), k)", //
        "Abs(3+z)<=4&&z!=1");
    check("SumConvergence((-1)^k*z^k/(2*k+1), k)", //
        "Abs(z)<=1&&z!=-1");
    check("SumConvergence(z^(-k)/k, k)", //
        "Abs(z)>=1&&z!=1");
    check("SumConvergence(k!*(z+2)^k, k)", //
        "z==-2");
    check("SumConvergence(z^(2*k)/(2*k)!, k)", //
        "True");
    check("SumConvergence(Binomial(2*k,k)*z^k, k)", //
        "Abs(z)<=1/4&&z!=1/4");
  }

  @Test
  public void testSymbolicExponent() {
    check("SumConvergence((3*k+1)^(-s), k)", //
        "Re(s)>1");
    check("SumConvergence(k^s/2^k, k)", //
        "True");
  }

  @Test
  public void testTerminatingTerm() {
    check("SumConvergence(Pochhammer(-4,k),k)", //
        "True");
    check("SumConvergence(Pochhammer(-3,k)*5^k/k!,k)", //
        "True");
    check("SumConvergence(Pochhammer(-1,k)*z^k/k!,k)", //
        "True");
    check("SumConvergence(Binomial(7,k)*4^k,k)", //
        "True");
  }

  @Test
  public void testSymbolicLeadingCoefficient() {
    check("SumConvergence(1/(c*k^3+2),k)", //
        "c!=0");
    // with c==0 the terms don't tend to 0
    check("SumConvergence((-1)^k/(c*k+3),k)", //
        "c!=0");
    check("SumConvergence(c*k/(d*k^2+1),k)", //
        "c==0");
  }

  /** Waves with an amplitude which decreases to 0. */
  @Test
  public void testDampedWave() {
    check("SumConvergence(Sin(2*k)/k^(1/3),k)", //
        "True");
    check("SumConvergence((-1)^k*Cos(k)/Sqrt(k),k)", //
        "True");
    check("SumConvergence(Cos(4*Pi*k)/k,k)", //
        "SumConvergence(Cos(4*k*Pi)/k,k)");
    check("SumConvergence(Cos(5*k),k)", //
        "SumConvergence(Cos(5*k),k)");
  }

  /** Several parameters, symbolic exponents and factors. */
  @Test
  public void testParameters() {
    check("SumConvergence(k^p*x^k,k)", //
        "Abs(x)<1||(Abs(x)==1&&Boole(x==1)+Re(p)<0)");
    check("SumConvergence(x^k*y^k/k^2,k)", //
        "Abs(x*y)<=1");
    check("SumConvergence(b/Sqrt(k),k)", //
        "b==0");
    check("SumConvergence(b/k^3,k)", //
        "True");
    check("SumConvergence(E^(-k*z)/k^2,k)", //
        "E^(-Re(z))<=1");
  }

  /** Iterated logarithms, and terms which do not tend to 0. */
  @Test
  public void testIteratedLogarithm() {
    check("SumConvergence(1/(k*Log(k)*Log(Log(k))^3),k)", //
        "True");
    check("SumConvergence(1/(k*Log(k)*Sqrt(Log(Log(k)))),k)", //
        "False");
    check("SumConvergence((-1)^k+1/k^2,k)", //
        "False");
  }

  /** A divisor with a symbolic leading coefficient needs a condition only if the rest diverges. */
  @Test
  public void testParametricDivisor() {
    check("SumConvergence(1/(b*k^4+7),k)", //
        "b!=0");
    check("SumConvergence(1/(b*k^4+k^2),k)", //
        "True");
    check("SumConvergence(1/(b*k^4+d*k^3+5),k)", //
        "b!=0||d!=0");
    check("SumConvergence(k!/(b*k+1)/(2*k)!,k)", //
        "True");
  }

  /** A divergent series converges only for a constant factor 0, which 1/b and E^b never are. */
  @Test
  public void testFactorWhichIsNeverZero() {
    check("SumConvergence(1/(b*k),k)", //
        "False");
    check("SumConvergence(E^b/Sqrt(k),k)", //
        "False");
    check("SumConvergence((b+3)/(d*k),k)", //
        "3+b==0");
    check("SumConvergence(1/(E^b*k^2+5),k)", //
        "True");
  }

  /** The leading coefficient of a divisor together with another condition. */
  @Test
  public void testParametricDivisorWithCondition() {
    check("SumConvergence(z^k/(b*k+7),k)", //
        "(b!=0&&Abs(z)<=1&&z!=1)||Abs(z)<1");
    check("SumConvergence(z^k/(b*k^4+k^2),k)", //
        "Abs(z)<=1");
    check("SumConvergence(k^(-s)/(b*k+7),k)", //
        "(b!=0&&Re(s)>0)||Re(s)>1");
    check("SumConvergence(1/(b*k^2+7)+3^(-k),k)", //
        "b!=0");
  }
}
