package org.matheclipse.core.system;

import static org.junit.jupiter.api.Assertions.assertArrayEquals;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.util.Arrays;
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

  /** The slopes of two time constants are so steep that a wrong solution seems to be near one. */
  @Test
  public void testSmallSolution() {
    ISymbol[] x = {F.Dummy("x"), F.Dummy("y")};
    IExpr[] equations = new IExpr[2];
    for (int i = 0; i < 2; i++) {
      IExpr time = F.num(i == 0 ? -1.0e-5 : -3.0e-5);
      equations[i] = F.Plus(F.Exp(F.Divide(time, x[0])), F.Negate(F.Exp(F.Divide(time, x[1]))),
          F.num(i == 0 ? -0.2 : -0.1));
    }
    double[] start = {1.0e-6, 1.0e-6};
    assertNull(MinimumNormNewton.solveDamped(equations, x, start, new double[] {1.0, 1.0}, true,
        EvalEngine.get()));
    double[] solution =
        MinimumNormNewton.solveDamped(equations, x, start, start, true, EvalEngine.get());
    assertEquals(0.2, Math.exp(-1.0e-5 / solution[0]) - Math.exp(-1.0e-5 / solution[1]), 1.0e-10);
    assertEquals(0.1, Math.exp(-3.0e-5 / solution[0]) - Math.exp(-3.0e-5 / solution[1]), 1.0e-10);
  }

  /** The equations have no value on one side of the solution. */
  @Test
  public void testSolutionAtEdge() {
    ISymbol[] x = {F.Dummy("x"), F.Dummy("y")};
    IExpr sum = F.Plus(x[0], x[1]);
    IExpr[] equations = {F.Times(F.num(1.0e7), F.Plus(sum, F.num(-2.1e5))),
        F.Plus(F.Times(F.num(1.0e7), F.Subtract(x[0], x[1])),
            F.Sqrt(F.Subtract(F.num(2.1e5), sum)))};
    for (boolean isNearer : new boolean[] {true, false}) {
      double[] solution = MinimumNormNewton.solveDamped(equations, x, new double[] {1.0, 1.0},
          new double[] {1.0, 1.0}, isNearer, EvalEngine.get());
      assertArrayEquals(new double[] {1.05e5, 1.05e5}, solution, 1.0e-6);
    }
  }

  /** The sum of a list times a factor, whose call only needs the numbers which change. */
  private static final class ScaledTotal extends AbstractCoreFunctionEvaluator
      implements MachineFunction {
    @Override
    public IExpr evaluate(IAST ast, EvalEngine engine) {
      return F.NIL;
    }

    @Override
    public double machineValue(double[] arguments) {
      return Double.NaN;
    }

    @Override
    public Call machineCall(IAST ast) {
      if (!ast.arg1().isList()) {
        return null;
      }
      double factor = ast.arg2().toString().equals("twice") ? 2.0 : 1.0;
      return new Call(((IAST) ast.arg1()).stream().toList(),
          numbers -> factor * Arrays.stream(numbers).sum());
    }
  }

  @Test
  public void testMachineCall() {
    ISymbol total = F.localFunction("scaledTotal", new ScaledTotal());
    IExpr[] variables = {F.x, F.y};
    MachineExpression machine = MachineExpression.compile(
        F.Plus(F.C1, F.binaryAST2(total, F.List(F.x, F.C3, F.y), F.stringx("twice"))), variables,
        EvalEngine.get());
    assertEquals(21.0, machine.value(new double[] {2.0, 5.0}), 1.0e-12);
    assertNull(MachineExpression.compile(F.binaryAST2(total, F.x, F.stringx("twice")), variables,
        EvalEngine.get()));
  }

  /** Each of many equations contains only a few of the variables. */
  @Test
  public void testManyEquations() {
    int n = 200;
    ISymbol[] x = new ISymbol[n];
    double[] start = new double[n];
    double[] size = new double[n];
    for (int i = 0; i < n; i++) {
      x[i] = F.Dummy("x" + i);
      start[i] = 0.5;
      size[i] = 1.0;
    }
    IExpr[] equations = new IExpr[n];
    double[] expected = new double[n];
    for (int i = 0; i < n; i++) {
      // the solution is 1+i/n for x(i)
      expected[i] = 1.0 + (double) i / n;
      int next = (i + 1) % n;
      double value = Math.pow(expected[i], 3) + 0.1 * (1.0 + (double) next / n);
      equations[i] = F.Plus(F.Power(x[i], F.C3), F.Times(F.num(0.1), x[next]), F.num(-value));
    }
    double[] solution =
        MinimumNormNewton.solveDamped(equations, x, start, size, false, EvalEngine.get());
    assertArrayEquals(expected, solution, 1.0e-8);
    // the last equation contradicts the first one
    equations[n - 1] = F.Plus(equations[0], F.C1);
    assertNull(MinimumNormNewton.solveDamped(equations, x, start, size, false, EvalEngine.get()));
  }

  /** One of many equations follows from the others, and one variable is free. */
  @Test
  public void testManyDependentEquations() {
    int n = 130;
    ISymbol[] x = new ISymbol[n];
    double[] start = new double[n];
    double[] size = new double[n];
    for (int i = 0; i < n; i++) {
      x[i] = F.Dummy("x" + i);
      start[i] = i + 0.1 * Math.sin(i);
      size[i] = 1.0;
    }
    for (boolean isCubic : new boolean[] {false, true}) {
      IExpr[] equations = new IExpr[n];
      for (int i = 0; i < n; i++) {
        // around the ring each value is greater by 1 than the one before
        IExpr difference = F.Subtract(x[(i + 1) % n], x[i]);
        IExpr step = i == n - 1 ? F.ZZ(1 - n) : F.C1;
        equations[i] = isCubic
            ? F.Subtract(F.Plus(difference, F.Power(difference, F.C3)),
                F.Plus(step, F.Power(step, F.C3)))
            : F.Subtract(difference, step);
      }
      for (boolean isNearer : new boolean[] {false, true}) {
        double[] solution = MinimumNormNewton.solveDamped(equations, x, start, size, isNearer,
            EvalEngine.get());
        assertEquals(1.0, solution[1] - solution[0], 1.0e-8);
        // the free variable stays near its start value
        assertEquals(start[n / 2], solution[n / 2], isCubic ? 5.0 : 0.2);
      }
    }
  }
}
