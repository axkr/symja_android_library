package org.matheclipse.core.system;

import org.junit.jupiter.api.Test;

/**
 * <code>FindRoot</code> with a <code>WorkingPrecision</code> for functions without a symbolic derivative and
 * for long sums.
 */
public class FindRootPrecisionTest extends ExprEvaluatorTestCase {

  @Test
  public void testWithoutDerivative() {
    check("FindRoot(Re(Exp(I*t)*(2+I)), {t,1.2}, WorkingPrecision->30)", //
        "{t->1.10714871779409050301706546018}");
    check("FindRoot(Abs(t-3)==2/7, {t,3.5}, WorkingPrecision->30)", //
        "{t->3.28571428571428571428571428571}");
    check("FindRoot(Im(Log(t+2*I))==3/4, {t,1.5}, WorkingPrecision->30)", //
        "{t->2.14685229709875471748632908489}");
    check("FindRoot(Zeta(t)==3, {t,1.4}, WorkingPrecision->30)", //
        "{t->1.41784593578735729296211253832}");
    check("FindRoot(PrimeZetaP(t)==1/2, {t,1.9}, WorkingPrecision->25)", //
        "{t->1.90972674201038735080022}");
  }

  @Test
  public void testSystemWithoutDerivative() {
    check("FindRoot({Re(Exp(I*u))-2*v, u-v}, {{u,0.5},{v,0.5}}, WorkingPrecision->30)", //
        "{u->0.450183611294873573036538696763,v->0.450183611294873573036538696763}");
  }

  @Test
  public void testLongSum() {
    check("FindRoot(Sum(k*t^k/(1+t^k), {k,1,60})==1/3, {t,1/5}, WorkingPrecision->30)", //
        "{t->0.227412460297025006825227978529}");
  }
}
