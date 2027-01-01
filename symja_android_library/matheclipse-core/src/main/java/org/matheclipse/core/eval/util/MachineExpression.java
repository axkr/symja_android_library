package org.matheclipse.core.eval.util;

import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.expression.data.DelayedValueExpr;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IBuiltInSymbol;
import org.matheclipse.core.interfaces.IExpr;

/**
 * A real valued expression in machine numbers, translated once into a tree of <code>double</code>
 * operations, so that evaluating it at many points needs neither a substitution nor the evaluation
 * engine. Only the operations of elementary functions are translated: <code>Plus</code>,
 * <code>Times</code>, <code>Power</code> and functions like <code>Exp</code>, <code>Log</code>,
 * <code>Sin</code>, <code>ArcTan</code>, <code>Abs</code>, and the choices <code>If</code>,
 * <code>Piecewise</code> and <code>Boole</code> between them, whose conditions are made of
 * inequalities. A subexpression free of the variables is evaluated to a number when it is
 * translated.
 *
 * <p>
 * A value which isn't a finite real number, where the expression may be complex or infinite, is
 * returned as <code>NaN</code>: the caller then evaluates the expression symbolically at that point.
 */
public final class MachineExpression {

  /** One node of the tree. */
  private interface Node {
    double value(double[] x);
  }

  /** Numbers whose relative difference isn't greater than this are equal. */
  private static final double EQUAL = 0x1p-46;

  private final Node fRoot;

  private MachineExpression(Node root) {
    fRoot = root;
  }

  /**
   * Translate <code>expr</code>, in which <code>variables[i]</code> stands for the number
   * <code>x[i]</code> of {@link #value(double[])}. A variable is matched as a whole before its
   * parts, so a variable <code>y(t)</code> is found in an expression which also holds the variable
   * <code>t</code>.
   *
   * @return <code>null</code> if <code>expr</code> holds an operation which isn't translated
   */
  public static MachineExpression compile(IExpr expr, IExpr[] variables, EvalEngine engine) {
    Map<IExpr, Integer> indices = new HashMap<IExpr, Integer>();
    for (int i = 0; i < variables.length; i++) {
      indices.putIfAbsent(variables[i], i);
    }
    try {
      Node root = node(expr, indices, engine);
      return root == null ? null : new MachineExpression(root);
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return null;
    }
  }

  /**
   * The value at the point <code>x</code>, or <code>NaN</code> if it isn't a finite real number.
   */
  public double value(double[] x) {
    double value = fRoot.value(x);
    return Double.isFinite(value) ? value : Double.NaN;
  }

  private static Node node(IExpr expr, Map<IExpr, Integer> indices, EvalEngine engine) {
    Integer index = indices.get(expr);
    if (index != null) {
      final int i = index;
      return x -> x[i];
    }
    if (expr.isReal()) {
      final double c = expr.evalf();
      return x -> c;
    }
    if (expr.isFree(indices::containsKey, true)) {
      IExpr value = engine.evalN(expr);
      if (value.isReal()) {
        final double c = value.evalf();
        return x -> c;
      }
      return null;
    }
    if (!expr.isAST()) {
      return null;
    }
    final IAST ast = (IAST) expr;
    final int size = ast.size();
    switch (expr.headID()) {
      case ID.If:
        return size == 4
            ? choice(new Node[] {condition(ast.arg1(), indices, engine)},
                new Node[] {node(ast.arg2(), indices, engine)},
                node(ast.arg3(), indices, engine))
            : null;
      case ID.Boole:
        return size == 2 ? condition(ast.arg1(), indices, engine) : null;
      case ID.Piecewise:
        return size == 2 || size == 3 ? piecewise(ast, indices, engine) : null;
      default:
        break;
    }
    if (expr.head() instanceof IBuiltInSymbol symbol
        && symbol.getEvaluator() instanceof MachineFunction function) {
      final MachineFunction.Call call = function.machineCall(ast);
      final Node[] numbers = call == null ? null : nodes(call.numbers(), indices, engine);
      return numbers == null ? null : x -> {
        final double[] values = new double[numbers.length];
        for (int i = 0; i < values.length; i++) {
          values[i] = numbers[i].value(x);
        }
        return call.function().machineValue(values);
      };
    }
    final Node[] args = nodes(ast.stream().toList(), indices, engine);
    if (args == null) {
      return null;
    }
    if (expr.head() instanceof DelayedValueExpr delayed && args.length == 1) {
      final Node time = args[0];
      return x -> delayed.machineValue(time.value(x));
    }
    switch (expr.headID()) {
      case ID.Plus:
        if (args.length == 2) {
          final Node a = args[0];
          final Node b = args[1];
          return x -> a.value(x) + b.value(x);
        }
        return x -> {
          double sum = 0.0;
          for (Node arg : args) {
            sum += arg.value(x);
          }
          return sum;
        };
      case ID.Times:
        if (args.length == 2) {
          final Node a = args[0];
          final Node b = args[1];
          return x -> a.value(x) * b.value(x);
        }
        return x -> {
          double product = 1.0;
          for (Node arg : args) {
            product *= arg.value(x);
          }
          return product;
        };
      case ID.Power:
        return args.length == 2 ? power(ast, args[0], args[1]) : null;
      case ID.Max:
        return x -> {
          double max = Double.NEGATIVE_INFINITY;
          for (Node arg : args) {
            max = Math.max(max, arg.value(x));
          }
          return max;
        };
      case ID.Min:
        return x -> {
          double min = Double.POSITIVE_INFINITY;
          for (Node arg : args) {
            min = Math.min(min, arg.value(x));
          }
          return min;
        };
      default:
        return args.length == 1 ? unary(expr.headID(), args[0])
            : args.length == 2 ? binary(expr.headID(), args[0], args[1]) : null;
    }
  }

  /** @return <code>null</code> if one of the expressions isn't translated */
  private static Node[] nodes(List<IExpr> exprs, Map<IExpr, Integer> indices, EvalEngine engine) {
    final Node[] nodes = new Node[exprs.size()];
    for (int i = 0; i < nodes.length; i++) {
      nodes[i] = node(exprs.get(i), indices, engine);
      if (nodes[i] == null) {
        return null;
      }
    }
    return nodes;
  }

  private static Node piecewise(IAST piecewise, Map<IExpr, Integer> indices, EvalEngine engine) {
    if (!piecewise.arg1().isListOfLists()) {
      return null;
    }
    final IAST cases = (IAST) piecewise.arg1();
    final int n = cases.argSize();
    Node[] conditions = new Node[n];
    Node[] values = new Node[n];
    for (int i = 0; i < n; i++) {
      IAST branch = (IAST) cases.get(i + 1);
      if (branch.argSize() != 2) {
        return null;
      }
      values[i] = node(branch.arg1(), indices, engine);
      conditions[i] = condition(branch.arg2(), indices, engine);
    }
    return choice(conditions, values,
        piecewise.argSize() == 2 ? node(piecewise.arg2(), indices, engine) : x -> 0.0);
  }

  /** The value whose condition is the first one that holds. Only this value is evaluated. */
  private static Node choice(Node[] conditions, Node[] values, Node otherwise) {
    if (otherwise == null || Arrays.asList(conditions).contains(null)
        || Arrays.asList(values).contains(null)) {
      return null;
    }
    return x -> {
      for (int i = 0; i < conditions.length; i++) {
        final double holds = conditions[i].value(x);
        if (holds != 0.0) {
          return Double.isNaN(holds) ? holds : values[i].value(x);
        }
      }
      return otherwise.value(x);
    };
  }

  /**
   * Translate a condition into a node with the value <code>1</code> where it holds and
   * <code>0</code> where it doesn't.
   *
   * @return <code>null</code> if the condition isn't made of inequalities
   */
  private static Node condition(IExpr expr, Map<IExpr, Integer> indices, EvalEngine engine) {
    if (expr.isFree(indices::containsKey, true)) {
      IExpr value = engine.evalN(expr);
      return value.isTrue() ? x -> 1.0 : value.isFalse() ? x -> 0.0 : null;
    }
    if (!expr.isAST()) {
      return null;
    }
    final IAST ast = (IAST) expr;
    final int id = expr.headID();
    final boolean isLogical = id == ID.And || id == ID.Or || id == ID.Not;
    final boolean isEquation = (id == ID.Equal || id == ID.Unequal) && ast.argSize() == 2;
    if (!isLogical && !isEquation && id != ID.Less && id != ID.LessEqual && id != ID.Greater
        && id != ID.GreaterEqual) {
      return null;
    }
    final Node[] args = new Node[ast.argSize()];
    for (int i = 0; i < args.length; i++) {
      args[i] = isLogical ? condition(ast.get(i + 1), indices, engine)
          : node(ast.get(i + 1), indices, engine);
      if (args[i] == null) {
        return null;
      }
    }
    if (id == ID.Not) {
      return args.length == 1 ? x -> 1.0 - args[0].value(x) : null;
    }
    if (isLogical) {
      // the value which decides about the whole condition
      final double decisive = id == ID.And ? 0.0 : 1.0;
      return x -> {
        double result = 1.0 - decisive;
        for (Node arg : args) {
          final double value = arg.value(x);
          if (value == decisive) {
            return decisive;
          }
          if (Double.isNaN(value)) {
            result = value;
          }
        }
        return result;
      };
    }
    if (isEquation) {
      final double equal = id == ID.Equal ? 1.0 : 0.0;
      return x -> {
        final double left = args[0].value(x);
        final double right = args[1].value(x);
        if (Double.isNaN(left) || Double.isNaN(right)) {
          return Double.NaN;
        }
        return Math.abs(left - right) <= EQUAL * Math.max(Math.abs(left), Math.abs(right)) ? equal
            : 1.0 - equal;
      };
    }
    final boolean isLess = id == ID.Less || id == ID.LessEqual;
    final boolean isStrict = id == ID.Less || id == ID.Greater;
    return x -> {
      boolean holds = true;
      double left = args[0].value(x);
      for (int i = 1; i < args.length; i++) {
        final double right = args[i].value(x);
        if (Double.isNaN(left) || Double.isNaN(right)) {
          return Double.NaN;
        }
        holds &= left == right ? !isStrict : left < right == isLess;
        left = right;
      }
      return holds ? 1.0 : 0.0;
    };
  }

  private static Node power(IAST power, Node base, Node exponent) {
    if (power.base() == S.E) {
      return x -> Math.exp(exponent.value(x));
    }
    IExpr e = power.exponent();
    if (e.isInteger()) {
      final int n = e.toIntDefault();
      switch (n) {
        case -1:
          return x -> 1.0 / base.value(x);
        case 2:
          return x -> {
            double b = base.value(x);
            return b * b;
          };
        case 3:
          return x -> {
            double b = base.value(x);
            return b * b * b;
          };
        case 4:
          return x -> {
            double b = base.value(x);
            b *= b;
            return b * b;
          };
        default:
          if (n != Integer.MIN_VALUE) {
            return x -> Math.pow(base.value(x), n);
          }
          return null;
      }
    }
    if (e.equals(F.C1D2)) {
      return x -> Math.sqrt(base.value(x));
    }
    if (e.equals(F.CN1D2)) {
      return x -> 1.0 / Math.sqrt(base.value(x));
    }
    // a negative base gives NaN, where the symbolic power is complex
    return x -> Math.pow(base.value(x), exponent.value(x));
  }

  private static Node unary(int id, Node a) {
    switch (id) {
      case ID.Exp:
        return x -> Math.exp(a.value(x));
      case ID.Log:
        // NaN for a negative argument, where the logarithm is complex
        return x -> Math.log(a.value(x));
      case ID.Sqrt:
        return x -> Math.sqrt(a.value(x));
      case ID.Sin:
        return x -> Math.sin(a.value(x));
      case ID.Cos:
        return x -> Math.cos(a.value(x));
      case ID.Tan:
        return x -> Math.tan(a.value(x));
      case ID.Cot:
        return x -> 1.0 / Math.tan(a.value(x));
      case ID.Sec:
        return x -> 1.0 / Math.cos(a.value(x));
      case ID.Csc:
        return x -> 1.0 / Math.sin(a.value(x));
      case ID.Sinh:
        return x -> Math.sinh(a.value(x));
      case ID.Cosh:
        return x -> Math.cosh(a.value(x));
      case ID.Tanh:
        return x -> Math.tanh(a.value(x));
      case ID.Sech:
        return x -> 1.0 / Math.cosh(a.value(x));
      case ID.ArcSin:
        return x -> Math.asin(a.value(x));
      case ID.ArcCos:
        return x -> Math.acos(a.value(x));
      case ID.ArcTan:
        return x -> Math.atan(a.value(x));
      case ID.Abs:
        return x -> Math.abs(a.value(x));
      case ID.Sign:
        return x -> Math.signum(a.value(x));
      case ID.UnitStep:
        return x -> {
          final double value = a.value(x);
          return Double.isNaN(value) ? value : value >= 0.0 ? 1.0 : 0.0;
        };
      case ID.Floor:
        return x -> Math.floor(a.value(x));
      case ID.Ceiling:
        return x -> Math.ceil(a.value(x));
      case ID.Round:
        return x -> Math.rint(a.value(x));
      case ID.IntegerPart:
        return x -> {
          final double value = a.value(x);
          return value < 0.0 ? Math.ceil(value) : Math.floor(value);
        };
      default:
        return null;
    }
  }

  private static Node binary(int id, Node a, Node b) {
    switch (id) {
      case ID.ArcTan:
        // ArcTan(x, y) is the argument of x + I*y
        return x -> {
          double re = a.value(x);
          double im = b.value(x);
          return re == 0.0 && im == 0.0 ? Double.NaN : Math.atan2(im, re);
        };
      case ID.Log:
        // Log(b, z)
        return x -> Math.log(b.value(x)) / Math.log(a.value(x));
      case ID.Mod:
        return x -> {
          final double m = a.value(x);
          final double n = b.value(x);
          return m - n * Math.floor(m / n);
        };
      default:
        return null;
    }
  }
}
