package org.matheclipse.core.system;

import org.junit.jupiter.api.Tag;
import org.junit.jupiter.api.Test;

/**
 * <code>Integrate(K*(a+b*Log(u))^n, x)</code> with algebraic functions <code>K</code> and
 * <code>u</code>, where <code>K</code> has an algebraic antiderivative: integration by parts.
 */
public class IntegrateLogarithmByPartsTest extends ExprEvaluatorTestCase {

  /** The derivative of the antiderivative is the integrand at two points. */
  private void checkDerivative(String integrand) {
    check("With({f=" + integrand + "}, With({g=Integrate(f, x)}, {FreeQ(g, Integrate), " //
        + "Table(Chop(N((D(g, x)-f) /. {a->2,b->3,c->5} /. x->p), 10^-6), {p,{0.7,1.9}})}))", //
        "{True,{0,0}}");
  }

  @Test
  public void testLinearRoot() {
    check("Integrate(x*Log(4+x)/(3+x)^(3/2), x)", //
        "-4*Sqrt(3+x)-8*ArcTan(Sqrt(3+x))+(6/Sqrt(3+x)+2*Sqrt(3+x))*Log(4+x)");
    checkDerivative("x*Sqrt(3+x)*Log(2+x)");
    checkDerivative("x^3*Sqrt(3+x)*Log(2+x)");
    checkDerivative("x*Log(2+x)/Sqrt(3+x)");
  }

  @Test
  public void testDefinite() {
    check("Integrate(x*Sqrt(3+x)*Log(2+x), {x,0,1}) // N", //
        "0.937514");
  }

  @Test
  public void testNoAntiderivative() {
    // the antiderivative of Sqrt(3+x)/x has a logarithm
    check("Integrate(Sqrt(3+x)*Log(2+x)/x, x)", //
        "Integrate((Sqrt(3+x)*Log(2+x))/x,x)");
    // no algebraic function in the logarithm
    check("Integrate(x*Sqrt(3+x)*Log(Log(x)), x)", //
        "Integrate(x*Sqrt(3+x)*Log(Log(x)),x)");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testOtherAlgebraicFactors() {
    checkDerivative("x*(3+x)^(1/3)*Log(2+x)");
    checkDerivative("Log(2+x)/(1+x^2)^(3/2)");
    checkDerivative("x^3*Sqrt(4+x^2)*Log(1+3*x)");
    checkDerivative("x*Sqrt(3+Sqrt(x))*Log(2+Sqrt(x))");
    checkDerivative("(1+x+x^2)*Sqrt(3+x)*Log(2+x)");
    checkDerivative("x*Sqrt(a+b*x)*Log(c+x)");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testArgumentOfTheLogarithm() {
    checkDerivative("x*Sqrt(3+x)*Log(2+x^2)");
    checkDerivative("x*Sqrt(3+x)*Log((1+x)/(4+x))");
    checkDerivative("x*Sqrt(3+x)*(a+b*Log(c*(2+x)^3))");
  }

  @Test
  @Tag(TestTags.SLOW)
  public void testPowerOfTheLogarithm() {
    checkDerivative("x*Sqrt(3+x)*Log(2+x)^2");
    checkDerivative("x*Log(x)^2*Sqrt(3+x)");
    checkDerivative("x*Sqrt(3+x)*(1+2*Log(2+x))^2");
  }
}
