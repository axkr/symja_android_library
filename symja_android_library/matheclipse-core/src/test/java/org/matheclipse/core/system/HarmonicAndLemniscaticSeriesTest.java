package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * Linear Euler sums, Eisenstein series at the lemniscatic point and convolutions of binomials.
 */
public class HarmonicAndLemniscaticSeriesTest extends ExprEvaluatorTestCase {

  @Test
  public void testLinearEulerSums() {
    check("Sum((-1)^(k+1)*HarmonicNumber(k)/k^2, {k,1,Infinity})", //
        "5/8*Zeta(3)");
    check("Sum((-1)^k*HarmonicNumber(k)/k, {k,1,Infinity})", //
        "-Pi^2/12+Log(2)^2/2");
    check("Sum(HarmonicNumber(k)/(k+1)^3, {k,1,Infinity})", //
        "Pi^4/360");
    check("Sum(HarmonicNumber(k-1)/k^3, {k,1,Infinity})", //
        "Pi^4/360");
    check("Sum(HarmonicNumber(k,3)/k^4, {k,1,Infinity})", //
        "-5/3*Pi^2*Zeta(5)+18*Zeta(7)");
    check("Sum(HarmonicNumber(k,4)/k^2, {k,1,Infinity})", //
        "37/11340*Pi^6-Zeta(3)^2");
    check("Sum((-1)^k*HarmonicNumber(k+1)/(k+2)^2, {k,0,Infinity})", //
        "Zeta(3)/8");
    check("Sum(PolyGamma(0,k)/k^2, {k,1,Infinity})", //
        "-1/6*EulerGamma*Pi^2+Zeta(3)");
  }

  @Test
  public void testDivergentEulerSum() {
    check("Sum(HarmonicNumber(k)/(k+1), {k,1,Infinity})", //
        "Sum(HarmonicNumber(k)/(1+k),{k,1,Infinity})");
  }

  @Test
  public void testOverFactorials() {
    check("Sum(HarmonicNumber(k)/(k+1)!, {k,1,Infinity})", //
        "EulerGamma+E*EulerGamma-ExpIntegralEi(1)+E*Gamma(0,1)");
    check("Sum(2^k/(k*k!), {k,1,Infinity})", //
        "-EulerGamma+ExpIntegralEi(2)-Log(2)");
  }

  @Test
  public void testDoubleSums() {
    check("Sum(1/(m^2*n), {m,2,Infinity}, {n,1,m-1})", //
        "Zeta(3)");
    check("Sum((-1)^(i+j)/(i*j)^2, {i,1,Infinity}, {j,1,Infinity})", //
        "Pi^4/144");
  }

  @Test
  public void testLemniscaticSeries() {
    check("Sum(n/(E^(2*Pi*n)-1), {n,1,Infinity})", //
        "1/24-1/(8*Pi)");
    check("Sum(n^7/(E^(2*Pi*n)-1), {n,1,Infinity})", //
        "-1/480+3/655360*Gamma(1/4)^16/Pi^12");
    check("Sum(n^9/(E^(2*Pi*n)-1), {n,1,Infinity})", //
        "1/264");
  }

  @Test
  public void testBinomialConvolution() {
    check("Sum(Binomial(2*k,k)*Binomial(2*(n-k),n-k), {k,0,n})", //
        "4^n");
    check("Sum(Binomial(2*k,k)*Binomial(2*n-2*k,n-k)/4^n, {k,0,n})", //
        "1");
  }
}
