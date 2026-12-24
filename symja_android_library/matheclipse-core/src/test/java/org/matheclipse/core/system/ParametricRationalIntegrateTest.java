package org.matheclipse.core.system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * Rational functions with parameters, algebraic or complex coefficients, whose denominator has a
 * factor without roots in plain radicals.
 */
public class ParametricRationalIntegrateTest extends ExprEvaluatorTestCase {

  /** The largest error of the derivative of the antiderivative at three points. */
  private void checkAntiderivative(String integrand) {
    check("f = " + integrand + "; r = Integrate(f, x); "
        + "{FreeQ(r, Integrate), Max(Table(Abs(N((D(r,x)-f) /. {a->13/10, b->7/10, x->p})), "
        + "{p,{3/7,21/10,47/10}})) < 10^(-8)}", //
        "{True,True}");
  }

  @Test
  public void testParameter() {
    check("Integrate(1/(x^3+a*x-2),x)", //
        "RootSum(-2+a*#1+#1^3&,Log(x-#1)/(a+3*#1^2)&)");
    check("Integrate(1/(x^5+a*x+3),x)", //
        "RootSum(3+a*#1+#1^5&,Log(x-#1)/(a+5*#1^4)&)");
    check("Integrate(x/(x^3+2*x+a),x)", //
        "RootSum(a+2*#1+#1^3&,(Log(x-#1)*#1)/(2+3*#1^2)&)");
    check("Integrate(1/(x^4+Log(a)*x+1),x)", //
        "RootSum(1+Log(a)*#1+#1^4&,Log(x-#1)/(Log(a)+4*#1^3)&)");
  }

  @Test
  public void testNumbers() {
    check("Integrate(1/(x^5+x+E),x)", //
        "RootSum(E+#1+#1^5&,Log(x-#1)/(1+5*#1^4)&)");
    check("Integrate(1/(x^5+Sqrt(3)*x+1),x)", //
        "RootSum(1+Sqrt(3)*#1+#1^5&,Log(x-#1)/(Sqrt(3)+5*#1^4)&)");
    check("Integrate(1/(x^3+2*I*x+3),x)", //
        "RootSum(3+I*2*#1+#1^3&,Log(x-#1)/(I*2+3*#1^2)&)");
  }

  @Test
  public void testLogarithmicDerivative() {
    check("Integrate((3*x^2+a)/(x^3+a*x-2),x)", //
        "Log(-2+a*x+x^3)");
    check("Integrate((3*x^2+a)/(x^3+a*x-2)^2,x)", //
        "-1/(-2+a*x+x^3)");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testRepeatedAndSeveralFactors() {
    checkAntiderivative("1/(x^3+a*x-2)^2");
    checkAntiderivative("(x+b)/(x^3+a*x+2)^3");
    checkAntiderivative("1/((x^2+b)*(x^3+a*x+2))");
    checkAntiderivative("1/((x-a)*(x^5+x-1))");
    checkAntiderivative("(x^6+b)/(b*x^3+a*x+2)");
    checkAntiderivative("1/(x^4+Sqrt(3)*x^3+x+1)^2");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testPlainRadicalsStay() {
    check("FreeQ(Integrate(1/((x+a)^3+b),x), RootSum)", //
        "True");
    check("FreeQ(Integrate(1/(x^4+a*x^2+b),x), RootSum|Integrate)", //
        "True");
  }

  @Test
  public void testExtendedGCDOverNumberField() {
    check("PolynomialExtendedGCD(x^3+Sqrt(3)*x+1, x^2-Sqrt(3), x)", //
        "{1,{-1/431-12/431*Sqrt(3)+(72/431+2/431*Sqrt(3))*x,-12/431-144/431*Sqrt(3)+(1/\n"
            + "431+12/431*Sqrt(3))*x+(-72/431-2/431*Sqrt(3))*x^2}}");
    check("p = x^4+Sqrt(3)*x^3+x+1; q = D(p,x); {g,{s,t}} = PolynomialExtendedGCD(p,q,x); "
        + "{g, Expand(s*p+t*q), LeafCount({s,t}) < 150}", //
        "{1,1,True}");
  }

  @Test
  public void testPoleBetweenTheLimits() {
    // the denominators have a root near 0.33 and near 1.4
    check("Integrate(1/(x^3-Pi*x+1),{x,0,1})", //
        "Integrate(1/(1-Pi*x+x^3),{x,0,1})");
    check("Integrate(1/(x^3-Pi*x+1),{x,1,0})", //
        "Integrate(1/(1-Pi*x+x^3),{x,1,0})");
    check("Integrate(1/(x^3-3*x+1),{x,1,0})", //
        "Integrate(1/(1-3*x+x^3),{x,1,0})");
    check("Integrate(1/(x^5-Pi*x-1),{x,1,2})", //
        "Integrate(1/(-1-Pi*x+x^5),{x,1,2})");
    // the root 2 of a denominator with complex coefficients
    check("FreeQ(Integrate(1/Expand((x-2)*(x^2+I*x+3)),{x,0,3}), Integrate)", //
        "False");
  }

  @Test
  public void testNoPoleBetweenTheLimits() {
    check("r = Integrate(1/(x^3-Pi*x+1),{x,2,3}); "
        + "{FreeQ(r,Integrate), Abs(N(r)-NIntegrate(1/(x^3-Pi*x+1),{x,2,3})) < 10^(-9)}", //
        "{True,True}");
  }

  @Test
  public void testConditionOfTheParameter() {
    // x^5+a*x+2 has a root between 0 and 1 for a <= -3
    check("r = Integrate(1/(x^5+a*x+2),{x,0,1}); "
        + "{Head(r), r /. a->-4, Abs(N(r /. a->3)-NIntegrate(1/(x^5+3*x+2),{x,0,1})) < 10^(-9)}", //
        "{ConditionalExpression,Undefined,True}");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testDefiniteWithRepeatedFactor() {
    check("r = AbsoluteTiming(Integrate(1/(x^3-Pi*x+1)^2,{x,2,3})); "
        + "{FreeQ(r,Integrate), Abs(N(r[[2]])-NIntegrate(1/(x^3-Pi*x+1)^2,{x,2,3})) < 10^(-9), "
        + "r[[1]] < 40}", //
        "{True,True,True}");
  }

  @Test
  public void testComplexCoefficientsNumerically() {
    check("r = Integrate(1/(x^3-4*I*x+2),{x,-2,2}); "
        + "Abs(N(r)-NIntegrate(1/(x^3-4*I*x+2),{x,-2,2})) < 10^(-9)", //
        "True");
    check("s = RootSum(#^3+Sqrt(2)*#+I&, Log(4-#)&); Abs(N(s)-N(s,20)) < 10^(-12)", //
        "True");
  }

  @Test
  public void testDerivativeByTheParameter() {
    check("r = D(Integrate(1/(x^3+a*x+4),x),a); v = r /. a->3/2; "
        + "Abs(N((v/.x->2)-(v/.x->1))-NIntegrate(-x/(x^3+3/2*x+4)^2,{x,1,2})) < 10^(-9)", //
        "True");
    check("D(RootSum(#^3+a*#+4&, Sin(#)&),a)", //
        "RootSum(#1^3+a*#1+4&,(-#1*Cos(#1))/(a+3*#1^2)&)");
    // the sum of the squares of the roots is -2*a
    check("D(RootSum(#^3+a*#+4&, #^2&),a)", //
        "-2");
    // Product(x-r) == x^3+x
    check("D(RootSum(#^3+x&, Log(x-#)&),x)", //
        "(1+3*x^2)/(x+x^3)");
  }

  /** A cubic with three real roots, which the cubic formula writes with complex numbers. */
  @Test
  public void testConditionOfACubic() {
    // x^3+a*x+1 has a root between 0 and 1 for a <= -2; 1-4*x+x^3 has three real roots
    check("r = Integrate(1/(x^3+a*x+1),{x,0,1}); "
        + "{r /. a->-4, r /. a->-2.25, Abs(N(r /. a->3/2)-NIntegrate(1/(x^3+3/2*x+1),{x,0,1})) < 10^(-9)}", //
        "{Undefined,Undefined,True}");
    check("r = Integrate(1/(a*x^3+x+2),{x,0,1}); {r /. a->-5, r /. a->0}", //
        "{Undefined,-Log(2)+Log(3)}");
  }

  @Test
  public void testSymbolicLimit() {
    // the denominator has the real root 1.37...
    check("r = Integrate(1/(x^5-Sqrt(3)*x-5/2),{x,0,b}); "
        + "{r /. b->2, Abs(N(r /. b->1)-NIntegrate(1/(x^5-Sqrt(3)*x-5/2),{x,0,1})) < 10^(-9)}", //
        "{Undefined,True}");
    check("r = Integrate(1/(x^5-2*x-7),{x,1,t}); {r /. t->3, FreeQ(r /. t->-2, RootSum)}", //
        "{Undefined,False}");
    // a root between 0 and b for a parameter and a limit
    check("r = Integrate(1/(x^3+a*x+2),{x,0,b}); {r /. {a->-4,b->1}, "
        + "Abs(N(r /. {a->-4,b->1/3})-NIntegrate(1/(x^3-4*x+2),{x,0,1/3})) < 10^(-9)}", //
        "{Undefined,True}");
    check("r = Integrate(1/(x^5+a*x+3),{x,0,b}); {r /. {a->-6,b->1}, "
        + "Abs(N(r /. {a->-6,b->1/3})-NIntegrate(1/(x^5-6*x+3),{x,0,1/3})) < 10^(-9)}", //
        "{Undefined,True}");
  }

  /** The slot of an enclosing pure function is no root of the polynomial. */
  @Test
  public void testSlotAsParameter() {
    check("f = Function(Evaluate(Integrate(1/(x^5+#*x+3),x))); "
        + "Abs(N((D(f(2),x) - 1/(x^5+2*x+3)) /. x->7/5)) < 10^(-10)", //
        "True");
    check("g = Derivative(1)[RootSum(Function(z,z^3+#*z+3),Function(z,Log(4-z)))&]; "
        + "g(2) - (D(RootSum(Function(z,z^3+q*z+3),Function(z,Log(4-z))),q) /. q->2)", //
        "0");
  }
}
