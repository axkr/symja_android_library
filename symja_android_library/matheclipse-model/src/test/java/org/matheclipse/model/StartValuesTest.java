package org.matheclipse.model;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.interfaces.IExpr;

/** The search for the values at the start of a simulation. */
public class StartValuesTest extends ModelicaTestCase {

  private final IExpr[] variables = {F.x, F.y, F.z};

  /** The second and the third equation need each other; the last one says nothing new. */
  @Test
  public void testBlocks() {
    IExpr[] equations = {F.Plus(F.x, F.CN2), F.Plus(F.Power(F.y, F.C3), F.z, F.Negate(F.x)),
        F.Plus(F.y, F.Negate(F.z)), F.Plus(F.Times(F.C2, F.y), F.Times(F.CN2, F.z))};
    double[] values = {0.0, 3.0, 0.0};
    assertTrue(StartValues.solve(equations, variables, values, new boolean[] {false, true, false},
        EvalEngine.get()));
    assertArrayEquals(new double[] {2.0, 1.0, 1.0}, values, 1.0e-8);
  }

  @Test
  public void testNoSolution() {
    IExpr[] equations = {F.Plus(F.x, F.CN2), F.Plus(F.Sqr(F.y), F.x), F.Plus(F.z, F.CN1)};
    assertFalse(StartValues.solve(equations, variables, new double[] {0.0, 3.0, 0.0},
        new boolean[3], EvalEngine.get()));
  }

  /**
   * Two time constants of an impulse, which are much smaller than 1. For equal or very great ones
   * the impulse is zero, which solves the equations up to rounding errors, too.
   */
  @Test
  public void testSmallStartValues() {
    load("""
        model Impulse
          parameter Real rise = 1e-5, decay = 1e-4;
          parameter Real m0 = decay*rise/(decay - rise)*log(decay/rise);
          parameter Real a(fixed = false, start = decay), b(fixed = false, start = rise);
          parameter Real s(fixed = false, start = 0.01*m0), m(fixed = false, start = m0);
          parameter Real top(fixed = false, start = 1);
          Real x(start = 1, fixed = true);
        initial equation
          exp(-m/a)/a = exp(-m/b)/b; top = exp(-m/a) - exp(-m/b);
          0.1*top = exp(-s/a) - exp(-s/b);
          0.9*top = exp(-(s + 0.8*rise)/a) - exp(-(s + 0.8*rise)/b);
          0.5*top = exp(-(s - 0.1*rise + decay)/a) - exp(-(s - 0.1*rise + decay)/b);
        equation
          der(x) = -x;
        end Impulse;
        model Slow extends Impulse(rise = 1, decay = 10); end Slow;
        """);
    checkValues("Slow", "a,b,m,top", "1", "11.27041, 0.497567, 1.62422, 0.827567");
    check("sol=SystemModelSimulate(\"Impulse\", 1); "
        + "Round(10^5*sol({\"a\",\"b\",\"m\",\"top\"}, 1)*{10^5,10^5,10^5,1})",
        "{1127041,49757,162422,82757}");
  }
}
