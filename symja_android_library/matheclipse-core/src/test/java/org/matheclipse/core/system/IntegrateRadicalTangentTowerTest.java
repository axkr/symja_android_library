package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * A square root of a polynomial beside <code>Tan</code> or <code>Tanh</code>: the parallel
 * integration over the radical tower, with <code>Tanh(u)</code> a generator with
 * <code>D(t) == (1-t^2)*D(u)</code>, answers before the rules split the integrand into terms which
 * aren't elementary on their own.
 */
public class IntegrateRadicalTangentTowerTest extends ExprEvaluatorTestCase {

  @Test
  public void testTanhBesideARoot() {
    check("Integrate(D(Sqrt(1+3*x)*Tanh(x)^2,x),x)", //
        "Sqrt(1+3*x)*Tanh(x)^2");
    check("Integrate(D(x^(3/2)*Coth(x),x),x)", //
        "x^(3/2)*Coth(x)");
    check("Integrate(D(Sqrt(1+x^2)/(2+Tanh(x)^2),x),x)", //
        "Sqrt(1+x^2)/(2+Tanh(x)^2)");
  }

  @Test
  public void testTanAndTanhBesideARoot() {
    check("Integrate(D(Sqrt(2+x)*Tanh(3*x)*Tan(x),x),x)", //
        "Sqrt(2+x)*Tan(x)*Tanh(3*x)");
    check("Integrate(D(Sqrt(x)/(1+Tan(x)^2),x),x)", //
        "Sqrt(x)/(1+Tan(x)^2)");
  }

  @Test
  public void testNotElementary() {
    // Sqrt(x)*Tanh(x) has no elementary antiderivative
    check("Integrate(Sqrt(x)*Tanh(x),x)", //
        "Integrate(Sqrt(x)*Tanh(x),x)");
  }
}
