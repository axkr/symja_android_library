package org.matheclipse.core.system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Bilateral series, theta functions, sums over the upper index of a binomial and the options of <code>Sum</code>.
 */
public class SumThetaAndBinomialFormsTest extends ExprEvaluatorTestCase {

  @Test
  @Tag(TestTags.SLOW)
  public void testThetaFunctions() {
    check("Sum(3^(-j^2)*2^j,{j,-Infinity,Infinity})", //
        "EllipticTheta(3,-I*1/2*Log(2),1/3)");
    check("N(Sum(3^(-j^2)*2^j,{j,-Infinity,Infinity}))", //
        "1.88622");
    check("Sum(3.0^(-j^2)*2.0^j,{j,-30,30})", //
        "1.88622");
    check("Sum(p^(j^2)*w^j,{j,-Infinity,Infinity})", //
        "EllipticTheta(3,-I*1/2*Log(w),p)");
    check("Sum((-1)^j*p^(j^2)*w^j,{j,-Infinity,Infinity})", //
        "EllipticTheta(4,-I*1/2*Log(w),p)");
    check("Sum(p^(j^2)*Cos(2*j*u),{j,1,Infinity})", //
        "1/2*(-1+EllipticTheta(3,u,p))");
    check("Sum(Exp(-0.7*j^2),{j,-Infinity,Infinity})", //
        "2.11849");
  }

  @Test
  public void testAlternatingBilateralSeries() {
    check("Sum((-1)^j/(j+b)^2,{j,-Infinity,Infinity})", //
        "Pi^2*Cot(b*Pi)*Csc(b*Pi)");
    check("Sum((-1)^j/(j+b),{j,-Infinity,Infinity})", //
        "Pi*Csc(b*Pi)");
    check("Sum((-1)^j/(4*j+1),{j,-Infinity,Infinity})", //
        "Pi/(2*Sqrt(2))");
  }

  @Test
  public void testUpperIndexOfBinomial() {
    check("Sum(Binomial(j,p),{j,0,n})", //
        "-Binomial(0,1+p)+Binomial(1+n,1+p)");
    check("Sum(Binomial(j+2,p),{j,1,n})", //
        "-Binomial(3,1+p)+Binomial(3+n,1+p)");
    check("Sum(Binomial(j,p),{j,p,n})", //
        "Binomial(1+n,1+p)");
    check("Sum(Binomial(j,p),j)", //
        "Binomial(j,1+p)");
    check("Sum(Binomial(j,3),{j,3,9})", //
        "210");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testOptions() {
    check("Sum(j^2,{j,1,6},Method->\"Foo\")", //
        "91");
    check("Sum(j^2,{j,1,6},\"Method\"->\"Gosper\")", //
        "91");
    check("Sum(j^2,{j,1,n},{Method->Automatic,GenerateConditions->False})", //
        "1/6*n*(1+n)*(1+2*n)");
    check("Sum(1/(j+b)^2,{j,-Infinity,Infinity},GenerateConditions->True)", //
        "ConditionalExpression(Pi^2*Csc(b*Pi)^2,b∉Integers)");
    check("Sum(p^j,{j,0,Infinity},GenerateConditions->True)", //
        "ConditionalExpression(1/(1-p),Abs(p)<1)");
    check("Options(Sum)", //
        "{Assumptions:>$Assumptions,GenerateConditions->False,GeneratedParameters->None,Method->Automatic,Regularization->None,VerifyConvergence->True}");
    check("Block({$Assumptions=t>1},Sum(t^j,{j,0,Infinity}))", //
        "Sum(t^j,{j,0,Infinity})");
  }
}
