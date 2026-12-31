package org.matheclipse.core.eval.util;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import org.hipparchus.special.Erf;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.DMath;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ID;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;

/**
 * All real solutions of <code>n</code> equations between elementary functions of <code>n</code>
 * variables, like <code>Sin(x)==x/10</code>.
 *
 * <p>
 * The boxes of the search region are evaluated with interval arithmetic (rounded outwards) and with
 * interval values of the partial derivatives. A box is dropped if a function has no zero there. The
 * operator of Krawczyk proves that a box contains exactly one solution, or shrinks it. Other boxes
 * are cut into halves. The answer is complete: if a box remains undecided, e.g. at a singular
 * solution of a system, or if there are too many solutions, there is no answer.
 */
public final class IntervalRoots {

  /** The most boxes which are evaluated. */
  private static final int MAX_BOXES = 400000;

  private static final int MAX_ROOTS = 10000;

  /** The answer for more solutions than can be listed, usually infinitely many. */
  public static final List<double[]> TOO_MANY = List.of();

  /** The bounds of the search region, which are tried in this order. */
  private static final double[] REGIONS = {1.0e60, 1.0e300, 1.0e15};

  /** The most boxes which are evaluated outside of the search region. */
  private static final int MAX_OUTER_BOXES = 5000;

  /** The absolute values of a variable in the last box, and the last ones which are evaluated. */
  private static final double TAIL = 1.0e300;
  private static final double TAIL_END = 1.0e305;
  private static final double LARGE_VALUE = 1.0e100;

  private static final double COUNTED_REGION = 1.0e5;

  /** The width relative to the size of the values at which a box isn't cut anymore. */
  private static final double MIN_WIDTH = 1.0e-8;

  private static final int MAX_POLISH_STEPS = 200;

  private static final int MAX_DERIVATIVES = 5;

  /** The relative width of a box which is tested for a multiple zero. */
  private static final double SINGULAR_WIDTH = 1.0e-2;

  /** An interval with the intervals of its partial derivatives. */
  private static final class Value {
    double lo;
    double hi;
    final double[] dlo;
    final double[] dhi;
    /** The function isn't defined, or isn't differentiable, in the whole box. */
    boolean partial;

    Value(int n) {
      dlo = new double[n];
      dhi = new double[n];
    }

    boolean containsZero() {
      return lo <= 0.0 && hi >= 0.0;
    }
  }

  private static final class Node {
    /** The {@link ID} of the function, or <code>0</code> for a constant, <code>-1</code> for a variable. */
    final int op;
    final Node[] args;
    int index;
    double lo;
    double hi;

    Node(int op, Node... args) {
      this.op = op;
      this.args = args;
    }
  }

  private final IAST variables;
  private final int n;
  private final EvalEngine engine;
  private Node[] functions;
  /** The function of one variable and its derivatives, calculated when they are needed. */
  private final List<Node> derivatives = new ArrayList<Node>();
  private IExpr lastDerivative = F.NIL;
  /** The functions <code>g</code> of the conditions <code>g&gt;=0</code>. */
  private Node[] conditions;
  private boolean[] strict;
  /** The ranges of the variables which follow from conditions like <code>x&gt;=1</code>. */
  private final double[] rangeLow;
  private final double[] rangeHigh;
  /** Only solutions at which every function has real values are searched. */
  private final boolean onlyReals;
  /** A function in the equations, like <code>Log</code>, isn't real for all real arguments. */
  private boolean hasDomain;
  /**
   * The proved solutions are only counted: a box without a decision, like the one at the end of the
   * domain of <code>x*Log(x)</code>, is left out.
   */
  private boolean onlyCount;
  /** The box of the last evaluation contains points at which a function isn't real. */
  private boolean leavesReals;

  private IntervalRoots(IAST variables, boolean onlyReals, EvalEngine engine) {
    this.variables = variables;
    this.n = variables.argSize();
    this.onlyReals = onlyReals;
    this.engine = engine;
    this.rangeLow = new double[n];
    this.rangeHigh = new double[n];
    Arrays.fill(rangeLow, Double.NEGATIVE_INFINITY);
    Arrays.fill(rangeHigh, Double.POSITIVE_INFINITY);
  }

  /**
   * @param equations the functions whose common zeros are searched, as many as variables
   * @param conditions the relations <code>g&gt;h, g&gt;=h, g&lt;h, g&lt;=h</code>
   * @param onlyReals <code>true</code> if a part of an equation which isn't real, like
   *        <code>Log(x)</code> in <code>Abs(Log(x))</code> for a negative <code>x</code>, excludes a
   *        solution
   * @return the solutions in ascending order, {@link #TOO_MANY}, or <code>null</code> if the functions aren't
   *         supported or the list wouldn't be complete
   */
  public static List<double[]> solve(IAST equations, IAST conditions, IAST variables,
      boolean onlyReals, EvalEngine engine) {
    final IntervalRoots roots = new IntervalRoots(variables, onlyReals, engine);
    if (equations.argSize() != roots.n) {
      return null;
    }
    roots.functions = new Node[roots.n];
    for (int i = 0; i < roots.n; i++) {
      roots.functions[i] = roots.compile(equations.get(i + 1));
      if (roots.functions[i] == null) {
        return null;
      }
    }
    final boolean hasDomain = roots.hasDomain;
    roots.derivatives.add(roots.functions[0]);
    roots.lastDerivative = equations.arg1();
    roots.conditions = new Node[conditions.argSize()];
    roots.strict = new boolean[conditions.argSize()];
    for (int i = 0; i < roots.conditions.length; i++) {
      final IExpr relation = conditions.get(i + 1);
      final IExpr head = relation.head();
      final boolean less = head == S.Less || head == S.LessEqual;
      if (!relation.isAST2() || !less && head != S.Greater && head != S.GreaterEqual) {
        return null;
      }
      roots.strict[i] = head == S.Less || head == S.Greater;
      roots.conditions[i] = roots.compile(engine.evaluate(less //
          ? F.Subtract(relation.second(), relation.first())
          : F.Subtract(relation.first(), relation.second())));
      if (roots.conditions[i] == null) {
        return null;
      }
      roots.restrictRange(less ? relation.second() : relation.first(),
          less ? relation.first() : relation.second());
    }
    roots.hasDomain = hasDomain;
    for (double bound : REGIONS) {
      final List<double[]> result = roots.search(bound);
      if (result == TOO_MANY) {
        return result;
      }
      if (result != null && roots.isEmptyOutside(bound)) {
        result.sort((a, b) -> {
          for (int i = 0; i < a.length; i++) {
            if (Math.abs(a[i] - b[i]) > MIN_WIDTH * Math.max(1.0, Math.abs(a[i]))) {
              return Double.compare(a[i], b[i]);
            }
          }
          return 0;
        });
        return result;
      }
    }
    // in a smaller region the solutions are only counted
    roots.onlyCount = true;
    return roots.n <= 2 && roots.search(COUNTED_REGION) == TOO_MANY ? TOO_MANY : null;
  }

  /** Use the condition <code>larger&gt;=smaller</code> for the range of a variable. */
  private void restrictRange(IExpr larger, IExpr smaller) {
    final int lower = variables.indexOf(larger);
    final int upper = variables.indexOf(smaller);
    final Node bound = lower > 0 ? compile(smaller) : upper > 0 ? compile(larger) : null;
    if (bound != null && bound.op == 0) {
      if (lower > 0) {
        rangeLow[lower - 1] = Math.max(rangeLow[lower - 1], bound.lo);
      } else {
        rangeHigh[upper - 1] = Math.min(rangeHigh[upper - 1], bound.hi);
      }
    }
  }

  // ---- expressions

  private Node compile(IExpr expr) {
    if (expr.isFree(x -> variables.contains(x), true)) {
      final double value = expr.evalfNaN();
      if (!Double.isFinite(value)) {
        return null;
      }
      final Node constant = new Node(0);
      final boolean exact = expr.isInteger() && Math.abs(value) < 9.0e15;
      constant.lo = exact ? value : down(value, 2);
      constant.hi = exact ? value : up(value, 2);
      return constant;
    }
    final int position = variables.indexOf(expr);
    if (position > 0) {
      final Node variable = new Node(-1);
      variable.index = position - 1;
      return variable;
    }
    if (!expr.isAST() || expr.argSize() < 1) {
      return null;
    }
    final IAST ast = (IAST) expr;
    if (ast.isPlus() || ast.isTimes()) {
      final Node[] args = new Node[ast.argSize()];
      for (int i = 0; i < args.length; i++) {
        args[i] = compile(ast.get(i + 1));
        if (args[i] == null) {
          return null;
        }
      }
      return new Node(ast.isPlus() ? ID.Plus : ID.Times, args);
    }
    if (ast.isPower()) {
      final IExpr exponent = ast.exponent();
      if (ast.base() == S.E) {
        return unary(ID.Exp, exponent);
      }
      final int k = exponent.toIntDefault();
      if (k != Integer.MIN_VALUE) {
        final Node base = unary(ID.Power, ast.base());
        if (base != null) {
          base.index = k;
        }
        return base;
      }
      if (!ast.base().isFree(x -> variables.contains(x), true)
          && !exponent.isFree(x -> variables.contains(x), true)) {
        // real for a negative base and an integer exponent, too
        return null;
      }
      if (ast.base().isFree(x -> variables.contains(x), true)
          && !ast.base().isPositiveResult()) {
        // real at integers for a negative base
        return null;
      }
      if (exponent.isFraction() && exponent.isPositive()) {
        // continuous at 0
        final Node base = unary(ID.Surd, ast.base());
        if (base != null) {
          base.lo = exponent.evalf();
        }
        return base;
      }
      // b^e == E^(e*Log(b))
      final Node base = unary(ID.Log, ast.base());
      final Node factor = compile(exponent);
      return base == null || factor == null ? null
          : new Node(ID.Exp, new Node(ID.Times, factor, base));
    }
    if (ast.isAST(S.BesselJ, 3)) {
      final int order = ast.arg1().toIntDefault();
      if (order == Integer.MIN_VALUE || Math.abs(order) > MAX_BESSEL_ORDER) {
        return null;
      }
      final Node bessel = unary(ID.BesselJ, ast.arg2());
      if (bessel != null) {
        bessel.index = order;
      }
      return bessel;
    }
    if (!ast.isAST1()) {
      return null;
    }
    switch (ast.headID()) {
      case ID.Sin:
      case ID.Cos:
      case ID.Sinh:
      case ID.Cosh:
      case ID.Tanh:
      case ID.Log:
      case ID.ArcTan:
      case ID.ArcSin:
      case ID.ArcCos:
      case ID.ArcSinh:
      case ID.Abs:
      case ID.Erf:
        return unary(ast.headID(), ast.arg1());
      case ID.Erfc:
        return compile(F.Subtract(F.C1, F.Erf(ast.arg1())));
      case ID.Tan:
        return quotient(ast.arg1(), ID.Sin, ID.Cos);
      case ID.Cot:
        return quotient(ast.arg1(), ID.Cos, ID.Sin);
      case ID.Sec:
        return quotient(ast.arg1(), 0, ID.Cos);
      case ID.Csc:
        return quotient(ast.arg1(), 0, ID.Sin);
      case ID.Coth:
        return quotient(ast.arg1(), ID.Cosh, ID.Sinh);
      case ID.Sech:
        return quotient(ast.arg1(), 0, ID.Cosh);
      case ID.Csch:
        return quotient(ast.arg1(), 0, ID.Sinh);
      default:
        return null;
    }
  }

  private Node unary(int op, IExpr argument) {
    hasDomain |= op == ID.Log || op == ID.Surd || op == ID.ArcSin || op == ID.ArcCos;
    final Node arg = compile(argument);
    return arg == null ? null : new Node(op, arg);
  }

  private Node quotient(IExpr argument, int numerator, int denominator) {
    final Node arg = compile(argument);
    if (arg == null) {
      return null;
    }
    final Node reciprocal = new Node(ID.Power, new Node(denominator, arg));
    reciprocal.index = -1;
    return numerator == 0 ? reciprocal
        : new Node(ID.Times, new Node(numerator, arg), reciprocal);
  }

  // ---- interval arithmetic

  private static double down(double x, int ulps) {
    for (int i = 0; i < ulps; i++) {
      x = Math.nextDown(x);
    }
    return x;
  }

  private static double up(double x, int ulps) {
    for (int i = 0; i < ulps; i++) {
      x = Math.nextUp(x);
    }
    return x;
  }

  /** The product with <code>0*Infinity == 0</code>. */
  private static double mul(double a, double b) {
    return a == 0.0 || b == 0.0 ? 0.0 : a * b;
  }

  private static double productLow(double a, double b, double c, double d) {
    final double p = Math.min(Math.min(mul(a, c), mul(a, d)), Math.min(mul(b, c), mul(b, d)));
    return p == 0.0 ? 0.0 : Math.nextDown(p);
  }

  private static double productHigh(double a, double b, double c, double d) {
    final double p = Math.max(Math.max(mul(a, c), mul(a, d)), Math.max(mul(b, c), mul(b, d)));
    return p == 0.0 ? 0.0 : Math.nextUp(p);
  }

  /**
   * An upper bound of <code>Log(Abs(f))</code> in the box, for a function whose values are beyond
   * the range of the machine numbers.
   */
  private static double logMagnitude(Node node, double[] lo, double[] hi) {
    switch (node.op) {
      case 0:
        return Math.log(Math.max(Math.abs(node.lo), Math.abs(node.hi)));
      case -1:
        return Math.log(Math.max(Math.abs(lo[node.index]), Math.abs(hi[node.index])));
      case ID.Plus: {
        double max = Double.NEGATIVE_INFINITY;
        for (Node arg : node.args) {
          max = Math.max(max, logMagnitude(arg, lo, hi));
        }
        return up(max + Math.log(node.args.length), 4);
      }
      case ID.Times: {
        double sum = 0.0;
        for (Node arg : node.args) {
          // a factor near 0 isn't used for a smaller bound
          sum = up(sum + Math.max(0.0, logMagnitude(arg, lo, hi)), 4);
        }
        return sum;
      }
      case ID.Power:
        return node.index > 0
            ? up(node.index * Math.max(0.0, logMagnitude(node.args[0], lo, hi)), 4)
            : Double.POSITIVE_INFINITY;
      case ID.Abs:
        return logMagnitude(node.args[0], lo, hi);
      case ID.Sin:
      case ID.Cos:
      case ID.Tanh:
      case ID.Erf:
      case ID.BesselJ:
        return 0.0;
      default:
        return Double.POSITIVE_INFINITY;
    }
  }

  /** @return <code>null</code> if the function has no real value in the box */
  private Value evaluate(Node node, double[] lo, double[] hi) {
    final Value v = new Value(n);
    switch (node.op) {
      case 0:
        v.lo = node.lo;
        v.hi = node.hi;
        return v;
      case -1:
        v.lo = lo[node.index];
        v.hi = hi[node.index];
        v.dlo[node.index] = 1.0;
        v.dhi[node.index] = 1.0;
        return v;
      case ID.Plus:
        for (Node arg : node.args) {
          final Value a = evaluate(arg, lo, hi);
          if (a == null) {
            return null;
          }
          v.partial |= a.partial;
          v.lo = lowSum(v.lo, a.lo);
          v.hi = highSum(v.hi, a.hi);
          for (int i = 0; i < n; i++) {
            v.dlo[i] = lowSum(v.dlo[i], a.dlo[i]);
            v.dhi[i] = highSum(v.dhi[i], a.dhi[i]);
          }
        }
        return v;
      case ID.Times: {
        Value p = evaluate(node.args[0], lo, hi);
        for (int k = 1; p != null && k < node.args.length; k++) {
          final Value a = evaluate(node.args[k], lo, hi);
          if (a == null) {
            return null;
          }
          final Value q = new Value(n);
          q.partial = p.partial || a.partial;
          q.lo = productLow(p.lo, p.hi, a.lo, a.hi);
          q.hi = productHigh(p.lo, p.hi, a.lo, a.hi);
          for (int i = 0; i < n; i++) {
            q.dlo[i] = lowSum(productLow(p.dlo[i], p.dhi[i], a.lo, a.hi),
                productLow(p.lo, p.hi, a.dlo[i], a.dhi[i]));
            q.dhi[i] = highSum(productHigh(p.dlo[i], p.dhi[i], a.lo, a.hi),
                productHigh(p.lo, p.hi, a.dlo[i], a.dhi[i]));
          }
          p = q;
        }
        return p;
      }
      default:
        break;
    }
    final Value a = evaluate(node.args[0], lo, hi);
    if (a == null) {
      return null;
    }
    v.partial = a.partial;
    double x0 = a.lo;
    double x1 = a.hi;
    // the interval of the derivative of the outer function
    double d0;
    double d1;
    switch (node.op) {
      case ID.Exp:
        v.lo = Math.max(0.0, down(Math.exp(x0), 2));
        v.hi = up(Math.exp(x1), 2);
        d0 = v.lo;
        d1 = v.hi;
        break;
      case ID.Log:
        leavesReals |= x0 < 0.0;
        if (x1 <= 0.0) {
          return null;
        }
        if (x0 <= 0.0) {
          v.partial = true;
          x0 = 0.0;
        }
        v.lo = down(Math.log(x0), 2);
        v.hi = up(Double.isInfinite(x1) ? logMagnitude(node.args[0], lo, hi) : Math.log(x1), 2);
        d0 = Math.max(0.0, Math.nextDown(1.0 / x1));
        d1 = Math.nextUp(1.0 / x0);
        break;
      case ID.Surd: {
        // x^r for a positive fraction r
        final double r = node.lo;
        leavesReals |= x0 < 0.0;
        if (x1 < 0.0) {
          return null;
        }
        if (x0 <= 0.0) {
          v.partial = true;
          x0 = 0.0;
        }
        v.lo = Math.max(0.0, down(Math.pow(x0, r), 2));
        v.hi = up(Math.pow(x1, r), 2);
        final double p0 = r * Math.pow(x0, r - 1.0);
        final double p1 = r * Math.pow(x1, r - 1.0);
        d0 = Math.max(0.0, down(Math.min(p0, p1), 4));
        d1 = up(Math.max(p0, p1), 4);
        break;
      }
      case ID.Power: {
        final int k = node.index;
        if (k < 0 && x0 <= 0.0 && x1 >= 0.0) {
          if (x0 == 0.0 && x1 == 0.0) {
            return null;
          }
          v.partial = true;
          final double p0 = Math.pow(x0, k);
          final double p1 = Math.pow(x1, k);
          if ((k & 1) == 0) {
            v.lo = Math.max(0.0, down(Math.min(p0, p1), 2));
            v.hi = Double.POSITIVE_INFINITY;
          } else {
            v.lo = x0 == 0.0 ? down(p1, 2) : Double.NEGATIVE_INFINITY;
            v.hi = x1 == 0.0 ? up(p0, 2) : Double.POSITIVE_INFINITY;
          }
          d0 = Double.NEGATIVE_INFINITY;
          d1 = Double.POSITIVE_INFINITY;
          break;
        }
        setPower(v, x0, x1, k);
        final Value d = new Value(0);
        setPower(d, x0, x1, k - 1);
        d0 = productLow(d.lo, d.hi, k, k);
        d1 = productHigh(d.lo, d.hi, k, k);
        break;
      }
      case ID.Sin:
        v.lo = sinLow(x0, x1, 0.0);
        v.hi = -sinLow(x0, x1, Math.PI);
        d0 = sinLow(x0, x1, Math.PI / 2);
        d1 = -sinLow(x0, x1, -Math.PI / 2);
        break;
      case ID.Cos:
        v.lo = sinLow(x0, x1, Math.PI / 2);
        v.hi = -sinLow(x0, x1, -Math.PI / 2);
        d0 = sinLow(x0, x1, Math.PI);
        d1 = -sinLow(x0, x1, 0.0);
        break;
      case ID.Sinh:
        v.lo = down(Math.sinh(x0), 4);
        v.hi = up(Math.sinh(x1), 4);
        d0 = coshLow(x0, x1);
        d1 = up(Math.max(Math.cosh(x0), Math.cosh(x1)), 4);
        break;
      case ID.Cosh:
        v.lo = coshLow(x0, x1);
        v.hi = up(Math.max(Math.cosh(x0), Math.cosh(x1)), 4);
        d0 = down(Math.sinh(x0), 4);
        d1 = up(Math.sinh(x1), 4);
        break;
      case ID.Tanh: {
        v.lo = Math.max(-1.0, down(Math.tanh(x0), 4));
        v.hi = Math.min(1.0, up(Math.tanh(x1), 4));
        final double large = up(Math.max(Math.cosh(x0), Math.cosh(x1)), 4);
        final double small = coshLow(x0, x1);
        d0 = Math.max(0.0, down(1.0 / large / large, 4));
        d1 = up(1.0 / small / small, 4);
        break;
      }
      case ID.Erf: {
        v.lo = Math.max(-1.0, widened(erf(x0), -ERF_ERROR));
        v.hi = Math.min(1.0, widened(erf(x1), ERF_ERROR));
        final double large = Math.max(Math.abs(x0), Math.abs(x1));
        final double small = x0 <= 0.0 && x1 >= 0.0 ? 0.0 : Math.min(Math.abs(x0), Math.abs(x1));
        d0 = Math.max(0.0, widened(erfSlope(large), -10.0 * ERF_ERROR));
        d1 = up(widened(erfSlope(small), 10.0 * ERF_ERROR), 1);
        break;
      }
      case ID.BesselJ: {
        final double small = x0 <= 0.0 && x1 >= 0.0 ? 0.0 : Math.min(Math.abs(x0), Math.abs(x1));
        final double bound = besselBound(node.index, small);
        final double slopeBound = up((besselBound(node.index - 1, small)
            + besselBound(node.index + 1, small)) / 2.0, 2);
        v.lo = -bound;
        v.hi = bound;
        d0 = -slopeBound;
        d1 = slopeBound;
        final double radius = up((x1 - x0) / 2.0, 1);
        if (radius < 2.0) {
          // all derivatives have absolute values up to 1, by the integral of Bessel
          final double middle = x0 + (x1 - x0) / 2.0;
          final double distance = up(Math.max(middle - x0, x1 - middle), 1);
          final double value = DMath.besselJ(node.index, middle);
          final double slope = (DMath.besselJ(node.index - 1, middle)
              - DMath.besselJ(node.index + 1, middle)) / 2.0;
          final double change = up(BESSEL_ERROR + distance
              * Math.min(1.0, Math.abs(slope) + BESSEL_ERROR + distance / 2.0), 4);
          v.lo = Math.max(v.lo, down(value - change, 1));
          v.hi = Math.min(v.hi, up(value + change, 1));
          d0 = Math.max(d0, down(slope - distance - BESSEL_ERROR, 2));
          d1 = Math.min(d1, up(slope + distance + BESSEL_ERROR, 2));
        }
        break;
      }
      case ID.ArcTan: {
        v.lo = down(Math.atan(x0), 2);
        v.hi = up(Math.atan(x1), 2);
        final double large = Math.max(Math.abs(x0), Math.abs(x1));
        final double small = x0 <= 0.0 && x1 >= 0.0 ? 0.0 : Math.min(Math.abs(x0), Math.abs(x1));
        d0 = Math.max(0.0, down(1.0 / (1.0 + large * large), 4));
        d1 = up(1.0 / (1.0 + small * small), 4);
        break;
      }
      case ID.ArcSinh: {
        v.lo = down(arcSinh(x0), 6);
        v.hi = up(arcSinh(x1), 6);
        final double large = Math.max(Math.abs(x0), Math.abs(x1));
        final double small = x0 <= 0.0 && x1 >= 0.0 ? 0.0 : Math.min(Math.abs(x0), Math.abs(x1));
        d0 = Math.max(0.0, down(1.0 / Math.hypot(1.0, large), 4));
        d1 = up(1.0 / Math.hypot(1.0, small), 4);
        break;
      }
      case ID.ArcSin:
      case ID.ArcCos: {
        leavesReals |= x0 < -1.0 || x1 > 1.0;
        if (x1 < -1.0 || x0 > 1.0) {
          return null;
        }
        if (x0 <= -1.0 || x1 >= 1.0) {
          v.partial = true;
          x0 = Math.max(-1.0, x0);
          x1 = Math.min(1.0, x1);
        }
        final double large = Math.max(Math.abs(x0), Math.abs(x1));
        final double small = x0 <= 0.0 && x1 >= 0.0 ? 0.0 : Math.min(Math.abs(x0), Math.abs(x1));
        d0 = down(1.0 / Math.sqrt((1.0 - small) * (1.0 + small)), 4);
        d1 = up(1.0 / Math.sqrt((1.0 - large) * (1.0 + large)), 4);
        if (node.op == ID.ArcSin) {
          v.lo = down(Math.asin(x0), 2);
          v.hi = up(Math.asin(x1), 2);
        } else {
          v.lo = down(Math.acos(x1), 2);
          v.hi = up(Math.acos(x0), 2);
          final double swap = d0;
          d0 = -d1;
          d1 = -swap;
        }
        break;
      }
      case ID.Abs:
        if (x0 >= 0.0) {
          return a;
        }
        if (x1 <= 0.0) {
          v.lo = -x1;
          v.hi = -x0;
          d0 = -1.0;
          d1 = -1.0;
        } else {
          v.lo = 0.0;
          v.hi = Math.max(-x0, x1);
          d0 = -1.0;
          d1 = 1.0;
          // the mean value form holds with the derivatives of both sides
        }
        break;
      default:
        throw new IllegalStateException();
    }
    for (int i = 0; i < n; i++) {
      v.dlo[i] = productLow(a.dlo[i], a.dhi[i], d0, d1);
      v.dhi[i] = productHigh(a.dlo[i], a.dhi[i], d0, d1);
    }
    return v;
  }

  /** A bound of the relative error of the machine number <code>Erf(x)</code>. */
  private static final double ERF_ERROR = 2.0e-14;

  /** The largest order for which the machine numbers have {@link #BESSEL_ERROR}. */
  private static final int MAX_BESSEL_ORDER = 16;

  /** A bound of the absolute error of the machine number <code>BesselJ(n,x)</code>. */
  private static final double BESSEL_ERROR = 2.0e-13;

  /**
   * An upper bound of <code>Abs(BesselJ(n,t))</code> for <code>Abs(t)&gt;=x</code>. The product of
   * <code>Sqrt(t^2-n^2)</code> and the square of the modulus of the functions <code>J</code> and
   * <code>Y</code> increases to <code>2/Pi</code>.
   */
  private static double besselBound(int n, double x) {
    if (!(x > Math.abs(n))) {
      return 1.0;
    }
    final double root = Math.sqrt(x - Math.abs(n)) * Math.sqrt(x + Math.abs(n));
    return Math.min(1.0, up(Math.sqrt(2.0 / Math.PI / root), 8));
  }

  private static double widened(double value, double relativeError) {
    return value + relativeError * Math.abs(value);
  }

  private static double erf(double x) {
    // the square of a small number underflows
    return Math.abs(x) < 1.0e-8 ? 2.0 / Math.sqrt(Math.PI) * x : Erf.erf(x);
  }

  /** The derivative of <code>Erf(x)</code>. */
  private static double erfSlope(double x) {
    return 2.0 / Math.sqrt(Math.PI) * Math.exp(-x * x);
  }

  private static double lowSum(double a, double b) {
    if (a == 0.0) {
      return b;
    }
    if (b == 0.0) {
      return a;
    }
    final double sum = a + b;
    return Double.isNaN(sum) ? Double.NEGATIVE_INFINITY : Math.nextDown(sum);
  }

  private static double highSum(double a, double b) {
    if (a == 0.0) {
      return b;
    }
    if (b == 0.0) {
      return a;
    }
    final double sum = a + b;
    return Double.isNaN(sum) ? Double.POSITIVE_INFINITY : Math.nextUp(sum);
  }

  /** <code>x^k</code> on an interval which doesn't contain a pole. */
  private static void setPower(Value v, double x0, double x1, int k) {
    if (k == 0) {
      v.lo = 1.0;
      v.hi = 1.0;
      return;
    }
    final double p0 = Math.pow(x0, k);
    final double p1 = Math.pow(x1, k);
    final int ulps = k == 1 ? 0 : 2;
    v.lo = down(Math.min(p0, p1), ulps);
    v.hi = up(Math.max(p0, p1), ulps);
    if ((k & 1) == 0) {
      v.lo = x0 <= 0.0 && x1 >= 0.0 ? 0.0 : Math.max(0.0, v.lo);
    }
  }

  private static double coshLow(double x0, double x1) {
    return x0 <= 0.0 && x1 >= 0.0 ? 1.0
        : Math.max(1.0, down(Math.min(Math.cosh(x0), Math.cosh(x1)), 4));
  }

  /** A lower bound of <code>Sin(x+shift)</code> for <code>x0&lt;=x&lt;=x1</code>. */
  private static double sinLow(double x0, double x1, double shift) {
    if (!(x1 - x0 < 6.2) || Math.max(Math.abs(x0), Math.abs(x1)) > 1.0e15) {
      return -1.0;
    }
    // the minimum is at x == -Pi/2-shift+2*Pi*m
    final double position = (x0 + Math.PI / 2 + shift) / (2 * Math.PI);
    final double end = (x1 + Math.PI / 2 + shift) / (2 * Math.PI);
    final double error = 1.0e-15 * Math.max(1.0, Math.max(Math.abs(position), Math.abs(end)));
    if (Math.floor(end + error) >= Math.ceil(position - error)) {
      return -1.0;
    }
    final double s0 = shifted(x0, shift);
    final double s1 = shifted(x1, shift);
    return Math.max(-1.0, down(Math.min(s0, s1), 2));
  }

  private static double shifted(double x, double shift) {
    if (shift == 0.0) {
      return Math.sin(x);
    }
    if (shift == Math.PI) {
      return -Math.sin(x);
    }
    return shift > 0.0 ? Math.cos(x) : -Math.cos(x);
  }

  private static double arcSinh(double x) {
    final double a = Math.abs(x);
    final double y = a > 1.0e8 ? Math.log(a) + Math.log(2.0)
        : Math.log1p(a + a * a / (1.0 + Math.sqrt(1.0 + a * a)));
    return x < 0.0 ? -y : y;
  }

  // ---- branch and prune

  private List<double[]> search(double bound) {
    final ArrayDeque<double[][]> stack = new ArrayDeque<double[][]>();
    final double[] low = new double[n];
    final double[] high = new double[n];
    for (int i = 0; i < n; i++) {
      // a box in which a function isn't real must not contain points which the conditions exclude
      final boolean restricted = !onlyReals && hasDomain;
      low[i] = restricted ? Math.max(-bound, rangeLow[i]) : -bound;
      high[i] = restricted ? Math.min(bound, rangeHigh[i]) : bound;
      if (low[i] > high[i]) {
        return new ArrayList<double[]>();
      }
    }
    stack.push(new double[][] {low, high});
    final List<double[]> roots = new ArrayList<double[]>();
    // the regions of the proved multiple zeros
    final List<double[]> singular = new ArrayList<double[]>();
    int boxes = 0;
    while (!stack.isEmpty()) {
      if ((++boxes & 0xFF) == 0) {
        engine.checkTimeLimit();
      }
      if (roots.size() > MAX_ROOTS) {
        return TOO_MANY;
      }
      if (boxes > MAX_BOXES) {
        return null;
      }
      final double[][] box = stack.pop();
      final Value[] values = new Value[n];
      leavesReals = false;
      if (!mayContainSolution(box, values)) {
        if (onlyReals || !leavesReals) {
          continue;
        }
        // the solutions at which a function isn't real aren't found
        final int widest = widest(box);
        if (widest < 0 || Arrays.stream(values).anyMatch(v -> v == null) && isAllowed(box)) {
          if (onlyCount) {
            continue;
          }
          return null;
        }
        pushHalves(box, widest, middle(box[0][widest], box[1][widest]), stack);
        continue;
      }
      double[][] rest = box;
      if (isRegular(values)) {
        final double[][] image = krawczyk(box, values);
        if (image != null) {
          boolean inside = true;
          boolean smaller = false;
          rest = new double[2][n];
          for (int i = 0; i < n && rest != null; i++) {
            inside &= image[0][i] > box[0][i] && image[1][i] < box[1][i];
            rest[0][i] = Math.max(image[0][i], box[0][i]);
            rest[1][i] = Math.min(image[1][i], box[1][i]);
            if (rest[0][i] > rest[1][i]) {
              rest = null;
            } else {
              smaller |= rest[1][i] - rest[0][i] < 0.5 * (box[1][i] - box[0][i]);
            }
          }
          if (rest == null) {
            continue;
          }
          if (inside) {
            final double[] solution = polish(rest);
            if (solution == null || addRoot(solution, roots) == null) {
              return null;
            }
            continue;
          }
          final double[] root = rootOnBoundary(rest);
          if (root != null) {
            if (addRoot(root, roots) == null) {
              return null;
            }
            continue;
          }
          if (smaller) {
            stack.push(rest);
            continue;
          }
        }
      }
      if (n == 1) {
        final double size = Math.max(1.0, Math.abs(rest[0][0]));
        final double width = rest[1][0] - rest[0][0];
        if (width < SINGULAR_WIDTH * size) {
          if (singular.stream().anyMatch(s -> box[0][0] >= s[0] && box[1][0] <= s[1])) {
            continue;
          }
          final double margin = Math.max(width, 0.1 * SINGULAR_WIDTH * size);
          final double[] region = {rest[0][0] - margin, rest[1][0] + margin};
          final double root = singularRoot(region[0], region[1]);
          if (!Double.isNaN(root)) {
            singular.add(region);
            if (addRoot(new double[] {root}, roots) == null) {
              return null;
            }
            continue;
          }
        }
      }
      final int widest = widest(rest);
      if (widest < 0) {
        if (onlyCount) {
          continue;
        }
        if (n != 1) {
          return null;
        }
        final double root = rootAtEndOfDomain(rest[0][0], rest[1][0]);
        if (Double.isNaN(root) || addRoot(new double[] {root}, roots) == null) {
          return null;
        }
        continue;
      }
      pushHalves(rest, widest, middle(rest[0][widest], rest[1][widest]), stack);
    }
    return roots;
  }

  /** Cut the box at the value <code>middle</code> of the variable <code>i</code>. */
  private static void pushHalves(double[][] box, int i, double middle,
      ArrayDeque<double[][]> stack) {
    final double[][] left = {box[0].clone(), box[1].clone()};
    final double[][] right = {box[0].clone(), box[1].clone()};
    left[1][i] = middle;
    right[0][i] = middle;
    stack.push(right);
    stack.push(left);
  }

  /** Test if all points of the box satisfy the conditions. */
  private boolean isAllowed(double[][] box) {
    for (Node condition : conditions) {
      final Value v = evaluate(condition, box[0], box[1]);
      if (v == null || v.partial || !(v.lo > 0.0)) {
        return false;
      }
    }
    return true;
  }

  /** Test if there is no solution with a variable whose absolute value is above the bound. */
  private boolean isEmptyOutside(double bound) {
    final ArrayDeque<double[][]> stack = new ArrayDeque<double[][]>();
    for (int i = 0; i < n; i++) {
      for (int side = 0; side < 2; side++) {
        final double[][] box = {rangeLow.clone(), rangeHigh.clone()};
        box[side][i] = side == 0 ? Math.max(bound, box[0][i]) : Math.min(-bound, box[1][i]);
        if (box[0][i] <= box[1][i]) {
          stack.push(box);
        }
      }
    }
    int boxes = 0;
    while (!stack.isEmpty()) {
      final double[][] box = stack.pop();
      leavesReals = false;
      final boolean excluded = isExcluded(box);
      if (excluded && (onlyReals || !leavesReals) ||
          n == 1 && !leavesReals && isMonotone(box)
          || isExcludedTail(box)) {
        continue;
      }
      int widest = -1;
      double width = 1.0e-3;
      double cut = Double.NaN;
      for (int i = 0; i < n; i++) {
        final double a = box[0][i];
        final double b = box[1][i];
        if (Double.isInfinite(a) || Double.isInfinite(b)) {
          // the tails aren't cut
          final double end = Double.isInfinite(a) ? -TAIL : TAIL;
          if (a < end && b > end) {
            widest = i;
            cut = end;
            break;
          }
        } else if (arcSinh(b) - arcSinh(a) > width) {
          width = arcSinh(b) - arcSinh(a);
          widest = i;
        }
      }
      if (widest < 0 || ++boxes > MAX_OUTER_BOXES) {
        return false;
      }
      pushHalves(box, widest,
          Double.isNaN(cut) ? middle(box[0][widest], box[1][widest]) : cut, stack);
    }
    return true;
  }

  /**
   * Test if an equation has large values of one sign for all machine numbers of a box with a tail.
   * On the unbounded interval the difference of <code>x</code> and <code>Log(x)</code> isn't
   * decided. A function with smaller values, like <code>Log(x)-1000</code>, may have a zero beyond
   * the range of the machine numbers.
   */
  private boolean isExcludedTail(double[][] box) {
    final double[] low = box[0].clone();
    final double[] high = box[1].clone();
    boolean tail = false;
    for (int i = 0; i < n; i++) {
      if (low[i] == Double.NEGATIVE_INFINITY && high[i] <= -TAIL) {
        low[i] = -TAIL_END;
        tail = true;
      } else if (high[i] == Double.POSITIVE_INFINITY && low[i] >= TAIL) {
        high[i] = TAIL_END;
        tail = true;
      }
    }
    if (!tail) {
      return false;
    }
    leavesReals = false;
    boolean excluded = false;
    for (Node function : functions) {
      final Value v = evaluate(function, low, high);
      excluded |= v != null
          && (v.lo > LARGE_VALUE || v.hi < -LARGE_VALUE || isConstantTail(function, box, v));
    }
    return excluded && (onlyReals || !leavesReals);
  }

  /**
   * Test if the function of one variable is a nonzero constant and terms like <code>x^2*E^x</code>
   * on the side where they tend to <code>0</code>: such a term has its largest absolute value at the
   * finite end of the tail.
   */
  private boolean isConstantTail(Node function, double[][] box, Value values) {
    if (n != 1 || function.op != ID.Plus || !(values.lo > 0.0 || values.hi < 0.0)) {
      return false;
    }
    boolean hasConstant = false;
    for (Node term : function.args) {
      if (term.op == 0) {
        hasConstant = true;
      } else if (!isVanishing(term, box[1][0] == Double.POSITIVE_INFINITY)) {
        return false;
      }
    }
    return hasConstant;
  }

  /**
   * Test for <code>p(x)*E^(a*x+b)</code> with a polynomial <code>p</code> and the sign of
   * <code>a</code> for which it tends to <code>0</code>.
   */
  private static boolean isVanishing(Node term, boolean right) {
    boolean vanishing = false;
    for (Node factor : term.op == ID.Times ? term.args : new Node[] {term}) {
      if (factor.op == ID.Exp) {
        final double slope = slope(factor.args[0]);
        if (!(right ? slope < -1.0e-3 : slope > 1.0e-3)) {
          return false;
        }
        vanishing = true;
      } else if (!isModeratePolynomial(factor)) {
        return false;
      }
    }
    return vanishing;
  }

  /** The coefficient <code>a</code> of <code>a*x+b</code>, or <code>NaN</code>. */
  private static double slope(Node node) {
    switch (node.op) {
      case 0:
        return Math.abs(node.lo) < LARGE_VALUE ? 0.0 : Double.NaN;
      case -1:
        return 1.0;
      case ID.Plus: {
        double sum = 0.0;
        for (Node arg : node.args) {
          sum += slope(arg);
        }
        return sum;
      }
      case ID.Times:
        return node.args.length == 2 && node.args[0].op == 0
            ? node.args[0].lo * slope(node.args[1])
            : Double.NaN;
      default:
        return Double.NaN;
    }
  }

  private static boolean isModeratePolynomial(Node node) {
    switch (node.op) {
      case 0:
        return Math.abs(node.lo) < LARGE_VALUE;
      case -1:
        return true;
      case ID.Power:
        return node.index > 0 && node.index < 1000 && isModeratePolynomial(node.args[0]);
      case ID.Plus:
      case ID.Times:
        for (Node arg : node.args) {
          if (!isModeratePolynomial(arg)) {
            return false;
          }
        }
        return true;
      default:
        return false;
    }
  }

  /** Test if a condition isn't satisfied, or an equation has no zero in the box. */
  private boolean isExcluded(double[][] box) {
    for (Node condition : conditions) {
      final Value v = evaluate(condition, box[0], box[1]);
      if (v == null || v.hi < 0.0) {
        leavesReals = false;
        return true;
      }
    }
    leavesReals = false;
    boolean excluded = false;
    for (Node function : functions) {
      final Value v = evaluate(function, box[0], box[1]);
      excluded |= v == null || v.lo > 0.0 || v.hi < 0.0;
    }
    return excluded;
  }

  /**
   * Test if the function of one variable has no zero in an unbounded interval, because a derivative
   * doesn't change its sign there, and the function and the lower derivatives have such signs at the
   * end point that they go away from <code>0</code>.
   */
  private boolean isMonotone(double[][] box) {
    final boolean right = Double.isInfinite(box[1][0]);
    final double[] end = right ? box[0] : box[1];
    if (Double.isInfinite(end[0])) {
      return false;
    }
    for (int m = 1; m <= MAX_DERIVATIVES; m++) {
      final Node node = derivative(m);
      final Value v = node == null ? null : evaluate(node, box[0], box[1]);
      final Value lower = evaluate(derivative(m - 1), box[0], box[1]);
      if (v == null || v.partial || lower == null || lower.partial) {
        return false;
      }
      if (v.lo > 0.0 || v.hi < 0.0) {
        boolean positive = v.lo > 0.0;
        for (int i = m - 1; i >= 0; i--) {
          positive = right ? positive : !positive;
          final Value w = evaluate(derivative(i), end, end);
          if (w == null || !(positive ? w.lo > 0.0 : w.hi < 0.0)) {
            return false;
          }
        }
        return true;
      }
    }
    return false;
  }

  /**
   * The solution in a box which is a little larger, if there is exactly one: a solution on the
   * boundary, like <code>0</code>, isn't inside of any of the boxes.
   */
  private double[] rootOnBoundary(double[][] box) {
    final double[][] larger = new double[2][n];
    for (int i = 0; i < n; i++) {
      final double a = box[0][i];
      final double b = box[1][i];
      final double margin =
          0.1 * (b - a) + 1.0e-15 * Math.max(1.0e-10, Math.max(Math.abs(a), Math.abs(b)));
      larger[0][i] = a - margin;
      larger[1][i] = b + margin;
    }
    final Value[] values = new Value[n];
    for (int i = 0; i < n; i++) {
      values[i] = evaluate(functions[i], larger[0], larger[1]);
      if (values[i] == null) {
        return null;
      }
    }
    final double[][] image = isRegular(values) ? krawczyk(larger, values) : null;
    if (image == null) {
      return null;
    }
    for (int i = 0; i < n; i++) {
      if (!(image[0][i] > larger[0][i] && image[1][i] < larger[1][i])) {
        return null;
      }
    }
    return polish(larger);
  }

  private boolean mayContainSolution(double[][] box, Value[] values) {
    for (int i = 0; i < conditions.length; i++) {
      final Value v = evaluate(conditions[i], box[0], box[1]);
      if (v == null || v.hi < 0.0 || strict[i] && v.hi <= 0.0) {
        leavesReals = false;
        return false;
      }
    }
    leavesReals = false;
    for (int i = 0; i < n; i++) {
      values[i] = evaluate(functions[i], box[0], box[1]);
      if (values[i] == null || !values[i].containsZero()) {
        return false;
      }
    }
    return true;
  }

  private boolean isRegular(Value[] values) {
    for (Value v : values) {
      if (v.partial) {
        return false;
      }
      for (int i = 0; i < n; i++) {
        if (Double.isInfinite(v.dlo[i]) || Double.isInfinite(v.dhi[i])) {
          return false;
        }
      }
    }
    return true;
  }

  /**
   * <code>m - Y*f(m) + (1-Y*J)*(X-m)</code> for the middle <code>m</code> of the box <code>X</code>,
   * the derivatives <code>J</code> in the box and an approximate inverse <code>Y</code> of their
   * middle. It contains all solutions of the box, and if it is inside the box there is exactly one.
   */
  private double[][] krawczyk(double[][] box, Value[] values) {
    final double[] m = new double[n];
    final double[][] middle = new double[n][n];
    for (int i = 0; i < n; i++) {
      m[i] = middle(box[0][i], box[1][i]);
      for (int j = 0; j < n; j++) {
        middle[i][j] = 0.5 * values[i].dlo[j] + 0.5 * values[i].dhi[j];
      }
    }
    final double[][] y = inverse(middle);
    if (y == null) {
      return null;
    }
    final Value[] f = new Value[n];
    for (int i = 0; i < n; i++) {
      f[i] = evaluate(functions[i], m, m);
      if (f[i] == null || f[i].partial) {
        return null;
      }
    }
    final double[][] result = new double[2][n];
    for (int i = 0; i < n; i++) {
      double lo = 0.0;
      double hi = 0.0;
      for (int k = 0; k < n; k++) {
        lo = lowSum(lo, productLow(-y[i][k], -y[i][k], f[k].lo, f[k].hi));
        hi = highSum(hi, productHigh(-y[i][k], -y[i][k], f[k].lo, f[k].hi));
      }
      for (int j = 0; j < n; j++) {
        double r0 = i == j ? 1.0 : 0.0;
        double r1 = r0;
        for (int k = 0; k < n; k++) {
          r0 = lowSum(r0, productLow(-y[i][k], -y[i][k], values[k].dlo[j], values[k].dhi[j]));
          r1 = highSum(r1, productHigh(-y[i][k], -y[i][k], values[k].dlo[j], values[k].dhi[j]));
        }
        final double w0 = Math.nextDown(box[0][j] - m[j]);
        final double w1 = Math.nextUp(box[1][j] - m[j]);
        lo = lowSum(lo, productLow(r0, r1, w0, w1));
        hi = highSum(hi, productHigh(r0, r1, w0, w1));
      }
      result[0][i] = lowSum(m[i], lo);
      result[1][i] = highSum(m[i], hi);
      if (Double.isNaN(result[0][i]) || Double.isNaN(result[1][i])) {
        return null;
      }
    }
    return result;
  }

  private static double[][] inverse(double[][] matrix) {
    final int n = matrix.length;
    final double[][] a = new double[n][2 * n];
    for (int i = 0; i < n; i++) {
      System.arraycopy(matrix[i], 0, a[i], 0, n);
      a[i][n + i] = 1.0;
    }
    for (int column = 0; column < n; column++) {
      int pivot = column;
      for (int row = column + 1; row < n; row++) {
        if (Math.abs(a[row][column]) > Math.abs(a[pivot][column])) {
          pivot = row;
        }
      }
      final double p = a[pivot][column];
      if (p == 0.0 || !Double.isFinite(p) || !Double.isFinite(1.0 / p)) {
        return null;
      }
      final double[] swap = a[pivot];
      a[pivot] = a[column];
      a[column] = swap;
      for (int j = 0; j < 2 * n; j++) {
        swap[j] /= p;
      }
      for (int row = 0; row < n; row++) {
        final double factor = a[row][column];
        if (row != column && factor != 0.0) {
          for (int j = 0; j < 2 * n; j++) {
            a[row][j] -= factor * swap[j];
          }
        }
      }
    }
    final double[][] result = new double[n][];
    for (int i = 0; i < n; i++) {
      result[i] = Arrays.copyOfRange(a[i], n, 2 * n);
    }
    return result;
  }

  /**
   * The solution in a box which contains exactly one, by further steps of the operator.
   *
   * @return <code>null</code> if the enclosure stays too wide for a machine number
   */
  private double[] polish(double[][] box) {
    double[][] rest = box;
    for (int step = 0; step < MAX_POLISH_STEPS; step++) {
      final double[][] next = contracted(rest);
      if (next != null && next[0][0] <= next[1][0] && isSmaller(next, rest)) {
        rest = next;
        continue;
      }
      if (isNarrow(rest, 1.0e-15)) {
        break;
      }
      final double[][] part = partWithSolution(rest);
      if (part == null) {
        break;
      }
      rest = part;
    }
    if (!isNarrow(rest, 1.0e-10)) {
      return null;
    }
    final double[] root = new double[n];
    for (int i = 0; i < n; i++) {
      // a short number, like 0 or an integer, if the enclosure contains it
      final double nearest = Math.rint(rest[0][i] * 0.5 + rest[1][i] * 0.5);
      root[i] = nearest >= rest[0][i] && nearest <= rest[1][i] ? nearest + 0.0
          : rest[0][i] * 0.5 + rest[1][i] * 0.5;
    }
    return root;
  }

  /** Whether the width of every side is small compared with the variable, or with 1. */
  private boolean isNarrow(double[][] box, double error) {
    for (int i = 0; i < n; i++) {
      final double size = Math.max(1.0, Math.max(Math.abs(box[0][i]), Math.abs(box[1][i])));
      if (!(box[1][i] - box[0][i] <= error * size)) {
        return false;
      }
    }
    return true;
  }

  private boolean isSmaller(double[][] part, double[][] box) {
    for (int i = 0; i < n; i++) {
      if (part[1][i] - part[0][i] < 0.9 * (box[1][i] - box[0][i])) {
        return true;
      }
    }
    return false;
  }

  /**
   * The part of the box which contains all of its solutions, by one step of the operator.
   *
   * @return <code>null</code> if the operator isn't defined; a side with
   *         <code>low &gt; high</code> if there is no solution
   */
  private double[][] contracted(double[][] box) {
    final Value[] values = new Value[n];
    for (int i = 0; i < n; i++) {
      values[i] = evaluate(functions[i], box[0], box[1]);
      if (values[i] == null) {
        return null;
      }
    }
    final double[][] image = isRegular(values) ? krawczyk(box, values) : null;
    if (image == null) {
      return null;
    }
    for (int i = 0; i < n; i++) {
      image[0][i] = Math.max(image[0][i], box[0][i]);
      image[1][i] = Math.min(image[1][i], box[1][i]);
      if (image[0][i] > image[1][i]) {
        // rounding errors at the end of the enclosure, or no solution
        return new double[][] {box[1].clone(), box[0].clone()};
      }
    }
    return image;
  }

  /**
   * The half of the widest side which contains the only solution of the box, or the middle part if
   * the solution is near to the cut.
   *
   * @return <code>null</code> if that isn't decided
   */
  private double[][] partWithSolution(double[][] box) {
    int side = 0;
    for (int i = 1; i < n; i++) {
      if (box[1][i] - box[0][i] > box[1][side] - box[0][side]) {
        side = i;
      }
    }
    final double a = box[0][side];
    final double b = box[1][side];
    final double middle = 0.5 * a + 0.5 * b;
    if (!(middle > a && middle < b)) {
      return null;
    }
    final double[][] left = {box[0].clone(), box[1].clone()};
    final double[][] right = {box[0].clone(), box[1].clone()};
    left[1][side] = middle;
    right[0][side] = middle;
    final boolean noneLeft = isWithoutSolution(left);
    final boolean noneRight = isWithoutSolution(right);
    if (noneLeft != noneRight) {
      return noneLeft ? right : left;
    }
    final double[][] inner = {box[0].clone(), box[1].clone()};
    inner[0][side] = 0.5 * a + 0.5 * middle;
    inner[1][side] = 0.5 * middle + 0.5 * b;
    final Value[] values = new Value[n];
    for (int i = 0; i < n; i++) {
      values[i] = evaluate(functions[i], inner[0], inner[1]);
      if (values[i] == null) {
        return null;
      }
    }
    final double[][] image = isRegular(values) ? krawczyk(inner, values) : null;
    if (image == null) {
      return null;
    }
    for (int i = 0; i < n; i++) {
      if (!(image[0][i] > inner[0][i] && image[1][i] < inner[1][i])) {
        return null;
      }
    }
    return inner;
  }

  private boolean isWithoutSolution(double[][] box) {
    for (Node function : functions) {
      final Value v = evaluate(function, box[0], box[1]);
      if (v == null || !v.containsZero()) {
        return true;
      }
    }
    final double[][] part = contracted(box);
    return part != null && part[0][0] > part[1][0];
  }

  /**
   * Add the solution if it satisfies the conditions.
   *
   * @return <code>null</code> if that isn't decided
   */
  private Boolean addRoot(double[] root, List<double[]> roots) {
    for (int i = 0; i < conditions.length; i++) {
      final double[] low = new double[n];
      final double[] high = new double[n];
      for (int j = 0; j < n; j++) {
        final double error = 1.0e-13 * Math.max(1.0e-3, Math.abs(root[j]));
        low[j] = root[j] - error;
        high[j] = root[j] + error;
      }
      final Value v = evaluate(conditions[i], low, high);
      if (v == null || v.hi < 0.0) {
        return Boolean.FALSE;
      }
      if (v.lo <= 0.0) {
        final Value exact = evaluate(conditions[i], root, root);
        if (exact == null || exact.lo != 0.0 || exact.hi != 0.0) {
          return null;
        }
        if (strict[i]) {
          return Boolean.FALSE;
        }
      }
    }
    // a solution on the common side of two boxes is found twice; for one variable the boxes are
    // searched from the left to the right
    for (int i = roots.size() - 1; i >= (n == 1 ? Math.max(0, roots.size() - 3) : 0); i--) {
      final double[] other = roots.get(i);
      boolean same = true;
      for (int j = 0; j < n; j++) {
        same &= Math.abs(other[j] - root[j]) <= 1.0e-13 * Math.max(1.0, Math.abs(root[j]));
      }
      if (same) {
        return Boolean.TRUE;
      }
    }
    roots.add(root);
    return Boolean.TRUE;
  }

  private int widest(double[][] box) {
    int widest = -1;
    double width = 0.0;
    for (int i = 0; i < n; i++) {
      final double a = box[0][i];
      final double b = box[1][i];
      if (b - a <= Math.max(MIN_WIDTH * Math.max(Math.abs(a), Math.abs(b)), 1.0e-13)) {
        continue;
      }
      final double w = arcSinh(b) - arcSinh(a);
      if (w > width) {
        width = w;
        widest = i;
      }
    }
    return widest;
  }

  /** The middle on the scale of <code>ArcSinh</code> for wide intervals. */
  private static double middle(double a, double b) {
    if (b - a > 4.0) {
      final double middle = Math.sinh(0.5 * (arcSinh(a) + arcSinh(b)));
      if (middle > a && middle < b) {
        return middle;
      }
    }
    return 0.5 * a + 0.5 * b;
  }

  // ---- multiple zeros of a function of one variable

  /**
   * The derivative of the order <code>m</code>, or <code>null</code> if it isn't supported.
   */
  private Node derivative(int m) {
    while (derivatives.size() <= m) {
      if (lastDerivative.isPresent()) {
        lastDerivative = engine.evalQuiet(F.D(lastDerivative, variables.arg1()));
      }
      final Node node = lastDerivative.isPresent() ? compile(lastDerivative) : null;
      if (node == null) {
        lastDerivative = F.NIL;
      }
      derivatives.add(node);
    }
    return derivatives.get(m);
  }

  /**
   * The multiple zero between <code>a</code> and <code>b</code>: the derivative of an order
   * <code>m</code> has exactly one zero there, a simple one, at which the function and the
   * derivatives of lower orders vanish, too. Then the function has no other zero in this region.
   *
   * @return <code>NaN</code> if there is no such zero
   */
  private double singularRoot(double a, double b) {
    final double[] low = {a};
    final double[] high = {b};
    for (int m = 1; m <= MAX_DERIVATIVES; m++) {
      final Node node = derivative(m);
      final Value v = node == null ? null : evaluate(node, low, high);
      if (v == null || v.partial || !v.containsZero()) {
        return Double.NaN;
      }
      if (v.dlo[0] > 0.0 || v.dhi[0] < 0.0) {
        final Value left = evaluate(node, low, low);
        final Value right = evaluate(node, high, high);
        if (!(left.hi < 0.0 && right.lo > 0.0 || left.lo > 0.0 && right.hi < 0.0)) {
          return Double.NaN;
        }
        final Node[] original = functions;
        final double[] solution;
        try {
          functions = new Node[] {node};
          solution = polish(new double[][] {low, high});
        } finally {
          functions = original;
        }
        if (solution == null) {
          return Double.NaN;
        }
        final double root = solution[0];
        final double error = 4.0 * Math.max(Math.ulp(1.0), Math.ulp(root));
        final double[] from = {root - error};
        final double[] to = {root + error};
        for (int i = 0; i < m; i++) {
          final Value zero = evaluate(derivative(i), from, to);
          if (zero == null || !zero.containsZero() || zero.hi - zero.lo > 1.0e-10) {
            return Double.NaN;
          }
        }
        return root;
      }
    }
    return Double.NaN;
  }

  /**
   * The integer between <code>a</code> and <code>b</code> which is a zero at the end of the domain
   * of the function, like <code>0</code> for <code>Sqrt(x)==Sin(x)</code>.
   *
   * @return <code>NaN</code> if there is no such zero
   */
  private double rootAtEndOfDomain(double a, double b) {
    final double nearest = Math.rint(0.5 * a + 0.5 * b);
    if (nearest >= a && nearest <= b) {
      final Value box = evaluate(functions[0], new double[] {a}, new double[] {b});
      final Value value = evaluate(functions[0], new double[] {nearest}, new double[] {nearest});
      if (box != null && box.partial && value != null && value.containsZero()
          && value.hi - value.lo < 1.0e-13) {
        return nearest + 0.0;
      }
    }
    return Double.NaN;
  }
}
