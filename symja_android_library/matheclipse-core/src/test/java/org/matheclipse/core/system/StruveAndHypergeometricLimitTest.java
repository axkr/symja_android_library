package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/** Limits of <code>HypergeometricPFQ</code> and <code>StruveH</code> at <code>Infinity</code>. */
public class StruveAndHypergeometricLimitTest extends ExprEvaluatorTestCase {
  @Test
  public void testLeadingTerm() {
    check("Limit(HypergeometricPFQ({1/2},{1,3/2},-5*x),x->Infinity)", //
        "0");
    check("Limit(x*HypergeometricPFQ({1/2},{1,3/2},-9*x^2),x->Infinity)", //
        "1/6");
    check("Limit(x^(1/4)*HypergeometricPFQ({1/4},{3/4,2},-x),x->Infinity)", //
        "Gamma(3/4)/(Sqrt(Pi)*Gamma(7/4))");
    check("Limit(x^(1/3)*HypergeometricPFQ({1/3,5/6},{4/3,2},-x),x->Infinity)", //
        "(Sqrt(Pi)*Gamma(4/3))/(Gamma(5/6)*Gamma(5/3))");
  }

  @Test
  public void testOscillatingPartIsLarger() {
    check("Limit(x*HypergeometricPFQ({1},{4/3,5/4},-x),x->Infinity)", //
        "Limit(x*HypergeometricPFQ({1},{5/4,4/3},-x),x->Infinity)");
  }

  @Test
  public void testStruveOfNegativeArgument() {
    check("HypergeometricPFQ({1},{3/2,7/3},-x)", //
        "(Sqrt(Pi)*Gamma(7/3)*StruveH(5/6,2*Sqrt(x)))/(2*x^(11/12))");
    check("HypergeometricPFQ({1},{1/2,7/3},-x)", //
        "1+(-Sqrt(Pi)*Gamma(7/3)*StruveH(11/6,2*Sqrt(x)))/x^(5/12)");
    check("HypergeometricPFQ({1},{3/2,7/2},-9*k^2)", //
        "5/144*(Pi*StruveH(2,6*k))/k^3");
    check("HypergeometricPFQ({1},{3/2,7/3},x)", //
        "(Sqrt(Pi)*Gamma(7/3)*StruveL(5/6,2*Sqrt(x)))/(2*x^(11/12))");
    check("Chop(N(HypergeometricPFQ({1},{3/2,7/3},-x)/.x->3)-HypergeometricPFQ({1},{3/2,7/3},-3.0),10^(-12))", //
        "0");
    check("Limit(x*HypergeometricPFQ({1},{3/2,5/2},-x),x->Infinity)", //
        "3/4");
  }

  @Test
  public void testStruveHAtInfinity() {
    check("Table(StruveH(n,Infinity),{n,{-2,0,1/3,1,2,5}})", //
        "{0,0,0,2/Pi,Infinity,Infinity}");
    check("Table(StruveH(n,-Infinity),{n,{-1,0,1,2,3}})", //
        "{0,0,2/Pi,-Infinity,Infinity}");
    check("Limit(StruveH(1,x),x->Infinity)", //
        "2/Pi");
    check("Limit(StruveH(3,x),x->-Infinity)", //
        "Infinity");
    check("Limit(x*(1-StruveH(1,x)),x->Infinity)", //
        "Infinity");
  }

  @Test
  public void testTerminatingSeries() {
    check("Limit(HypergeometricPFQ({-3/2,-1},{1/2,1/3},-x),x->Infinity)", //
        "-Infinity");
    check("Limit(HypergeometricPFQ({-3/2,-1},{1/2,1/3},-x)/x,x->Infinity)", //
        "-9");
    check("Limit(HypergeometricPFQ({-5/2,-2},{1/2,1/3,1/4},-x)/x^2,x->Infinity)", //
        "36");
  }
}
