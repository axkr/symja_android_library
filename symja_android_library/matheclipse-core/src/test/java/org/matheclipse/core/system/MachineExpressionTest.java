package org.matheclipse.core.system;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.junit.jupiter.api.Test;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractCoreFunctionEvaluator;
import org.matheclipse.core.eval.util.MachineExpression;
import org.matheclipse.core.eval.util.MachineFunction;
import org.matheclipse.core.eval.util.MinimumNormNewton;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

/** Expressions which are evaluated in machine numbers without the evaluation engine. */
public class MachineExpressionTest extends ExprEvaluatorTestCase {

  /** The hypotenuse of two numbers, which has no value for a negative first one. */
  private static final class Hypotenuse extends AbstractCoreFunctionEvaluator
      implements MachineFunction {
    @Override
    public IExpr evaluate(IAST ast, EvalEngine engine) {
      return F.num(machineValue(new double[] {ast.arg1().evalf(), ast.arg2().evalf()}));
    }

    @Override
    public double machineValue(double[] arguments) {
      return arguments[0] < 0.0 ? Double.NaN : Math.hypot(arguments[0], arguments[1]);
    }
  }

  @Test
  public void testMachineFunction() {
    ISymbol hypotenuse = F.localFunction("hypotenuse", new Hypotenuse());
    IExpr expr = F.Plus(F.binaryAST2(hypotenuse, F.x, F.Times(F.C2, F.y)), F.C1);
    MachineExpression machine =
        MachineExpression.compile(expr, new IExpr[] {F.x, F.y}, EvalEngine.get());
    assertEquals(6.0, machine.value(new double[] {3.0, 2.0}), 1.0e-12);
    assertTrue(Double.isNaN(machine.value(new double[] {-3.0, 2.0})));
  }

  /** The variables may be function values, and a part without them is a constant. */
  @Test
  public void testConstantParts() {
    IExpr x = F.unaryAST1(F.x, F.y);
    MachineExpression machine =
        MachineExpression.compile(F.Plus(x, F.Sqrt(F.C4)), new IExpr[] {x}, EvalEngine.get());
    assertEquals(5.0, machine.value(new double[] {3.0}), 1.0e-12);
    assertNull(MachineExpression.compile(F.Plus(x, F.z), new IExpr[] {x}, EvalEngine.get()));
  }

  /** An equation between large numbers counts as much as one between small numbers. */
  @Test
  public void testScaledEquations() {
    IExpr[] equations = {F.Times(F.num(1.0e12), F.Plus(F.x, F.Negate(F.y))),
        F.Plus(F.Power(F.x, F.C2), F.Power(F.y, F.C2), F.CN2)};
    double[] solution = MinimumNormNewton.solve(equations, new ISymbol[] {F.x, F.y},
        new double[] {2.0, 0.5}, EvalEngine.get());
    assertArrayEquals(new double[] {1.0, 1.0}, solution, 1.0e-8);
    // the equations contradict each other
    assertNull(MinimumNormNewton.solve(
        new IExpr[] {F.Plus(F.x, F.y), F.Plus(F.x, F.y, F.CN1), F.Times(F.num(1.0e12), F.x)},
        new ISymbol[] {F.x, F.y}, new double[] {1.0, 1.0}, EvalEngine.get()));
  }

  /** The pressure and the density of a gas, whose sizes are very different, from its energy. */
  @Test
  public void testDampedSteps() {
    ISymbol p = F.Dummy("p");
    ISymbol d = F.Dummy("d");
    IExpr[] equations = {F.Subtract(p, F.Times(F.num(287.0), F.num(400.0), d)),
        F.Subtract(F.Times(p, F.Power(d, F.CN1)), F.num(114800.0)),
        F.Subtract(F.Times(p, d), F.num(114800.0 * 4.0))};
    for (boolean isNearer : new boolean[] {false, true}) {
      double[] solution = MinimumNormNewton.solveDamped(equations, new ISymbol[] {p, d},
          new double[] {1.0e5, 1.0}, new double[] {1.0e5, 1.0}, isNearer, EvalEngine.get());
      assertArrayEquals(new double[] {229600.0, 2.0}, solution, 1.0e-4);
    }
  }

  /** The first step leads to a point where the logarithm has no real value. */
  @Test
  public void testDampedStepWithoutValue() {
    ISymbol[] x = {F.Dummy("x")};
    double[] solution = MinimumNormNewton.solveDamped(new IExpr[] {F.Log(x[0])}, x,
        new double[] {10.0}, new double[] {1.0}, true, EvalEngine.get());
    assertArrayEquals(new double[] {1.0}, solution, 1.0e-8);
    // the nearest point isn't a solution
    assertNull(MinimumNormNewton.solveDamped(new IExpr[] {F.Plus(F.C1, F.Sqr(x[0]))}, x,
        new double[] {3.0}, new double[] {1.0}, true, EvalEngine.get()));
  }
}
