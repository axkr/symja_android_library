package org.matheclipse.core.system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/** Integrals and limits of the real roots <code>Surd(u, n)</code> of radicands in a variable. */
public class RealRootIntegrationTest extends ExprEvaluatorTestCase {

  @Test
  @Tag(TestTags.SLOW)
  public void testIndefinite() {
    check("Integrate(1/(x*Surd(x^3-2,3)),x)", //
        "-ArcTan((1-2^(2/3)*Surd(-2+x^3,3))/Sqrt(3))/(2^(1/3)*Sqrt(3))-Log(2^(1/3)+Surd(-\n"
            + "2+x^3,3))/(3*2^(1/3))+Log(2^(2/3)-2^(1/3)*Surd(-2+x^3,3)+Surd(-2+x^3,3)^2)/(6*2^(\n"
            + "1/3))");
    check("Integrate(Surd(x-1,3)/x,x)", //
        "-Sqrt(3)*ArcTan((-1+2*Surd(-1+x,3))/Sqrt(3))-Log(1+Surd(-1+x,3))+Log(1-Surd(-1+x,\n"
            + "3)+Surd(-1+x,3)^2)/2+3*Surd(-1+x,3)");
    check("Integrate(1/(2+Surd(x,5)),x)", //
        "80*Log(2+Surd(x,5))-40*Surd(x,5)+10*Surd(x,5)^2-10/3*Surd(x,5)^3+5/4*Surd(x,5)^4");
  }

  /** The derivative of the answer is the integrand where the radicand is negative, too. */
  @Test
  public void testIndefiniteForNegativeRadicand() {
    check("r=Integrate(1/(x*Surd(x^3-2,3)),x);"
        + "Table(Chop(N(D(r,x)-1/(x*Surd(x^3-2,3))/.x->p)),{p,{-3/2,-1/3,1/2,5/2}})", //
        "{0,0,0,0}");
    check("Integrate(Surd(x-1,3)/x,x,Method->\"SurdRadical\")", //
        "-Sqrt(3)*ArcTan((-1+2*Surd(-1+x,3))/Sqrt(3))-Log(1+Surd(-1+x,3))+Log(1-Surd(-1+x,\n"
            + "3)+Surd(-1+x,3)^2)/2+3*Surd(-1+x,3)");
    // no real root in the integrand
    check("Integrate(1/(x*(x^3-2)^(1/3)),x,Method->\"SurdRadical\")", //
        "Integrate(1/(x*(-2+x^3)^(1/3)),x,Method->SurdRadical)");
  }

  /** The antiderivative jumps at the branch point 2, which lies between the limits. */
  @Test
  public void testDefiniteAcrossBranchPoint() {
    check("Integrate(1/Surd(x^3-8,3),{x,1,3})", //
        "-Pi/Sqrt(3)-ArcTan(1/Sqrt(3)-2/(Sqrt(3)*7^(1/3)))/Sqrt(3)+ArcTan(1/Sqrt(3)+(2*Sqrt(\n"
            + "3))/19^(1/3))/Sqrt(3)+Log(1+7^(1/3))/2-Log(3-19^(1/3))/2");
    check("N(Integrate(1/Surd(x^3-8,3),{x,1,3}),12)", //
        "-0.0880433486533");
  }

  @Test
  public void testOneSidedLimitAtBranchPoint() {
    check("Limit(x/Surd(x^3+8,3), x->-2, Direction->\"FromAbove\")", //
        "-Infinity");
    check("Limit(x/Surd(x^3+8,3), x->-2, Direction->\"FromBelow\")", //
        "Infinity");
    check("Limit((Surd(x,5)+1)/(x+1), x->-1)", //
        "1/5");
    // the real root is the negative radical -(8-x^3)^(1/3) left of 2
    check("Limit(Surd(x^3-8,3)^2/(2-x)^(2/3), x->2, Direction->\"FromBelow\")", //
        "2*2^(1/3)*3^(2/3)");
    check("Limit(Surd(x^2-4,3)/Surd(x-2,3), x->2, Direction->\"FromBelow\")", //
        "2^(2/3)");
    check("Limit((Surd(x,3)+Surd(x,5))/Surd(x,3), x->0, Direction->\"FromBelow\")", //
        "Infinity");
    check("Limit(Surd(x,3)*Log(-x), x->0, Direction->\"FromBelow\")", //
        "0");
  }

  @Test
  public void testFunctionSingularities() {
    check("FunctionSingularities(1/Surd(x^5-32,5),x)", //
        "x^5==32");
    check("FunctionSingularities(Surd(x-3,3),x)", //
        "x==3");
    // no analytic function of a complex argument
    check("FunctionSingularities(Surd(x-3,3),x,Complexes)", //
        "True");
  }

  /**
   * A product of a function and a power of the real root: the antiderivative of the radical form
   * times the ratio of the real root and the radical, which is constant on either side of 0.
   */
  @Tag(TestTags.SLOW)
  @Test
  public void testProductWithRootRatio() {
    check("r=Integrate(Cos(x)*Surd(x,5),x);"
        + "Table(Chop(N(D(r,x)-Cos(x)*Surd(x,5)/.x->p)),{p,{-5/2,-1/3,1/2,7/3}})", //
        "{0,0,0,0}");
    check("r=Integrate(E^x/Surd(x,3)^2,x);"
        + "Table(Chop(N(D(r,x)-E^x/Surd(x,3)^2/.x->p)),{p,{-5/2,-1/3,1/2,7/3}})", //
        "{0,0,0,0}");
  }

  /**
   * A binomial differential of a high index: the symbolic diff-back check of its answer runs out of
   * time, the sample points decide.
   */
  @Tag(TestTags.SLOW)
  @Test
  public void testHighIndexBinomial() {
    check("r=Integrate(1/(x*(x^12+1)^(1/12)),x);"
        + "Table(Chop(N(D(r,x)-1/(x*(x^12+1)^(1/12))/.x->p)),{p,{-13/10,2/5,17/10}})", //
        "{0,0,0}");
  }
}
