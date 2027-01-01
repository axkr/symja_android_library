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
}
