package org.matheclipse.core.eval.util;

import java.util.ArrayList;
import java.util.List;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;

/**
 * All real solutions of <code>n</code> equations between elementary functions of <code>n</code>
 * variables, by {@link IntervalRoots} after the system is made smaller.
 *
 * <p>
 * An equation whose function is a product is one equation for every factor, and a variable which
 * occurs linearly in an equation is eliminated from the other ones. The remaining equation of one
 * variable may have multiple zeros, whereas the search with two or more variables doesn't decide
 * singular solutions, like the point <code>(1,0)</code> at which the curves
 * <code>x*E^y==1</code> and <code>x+y==1</code> touch each other.
 */
public final class RealSystemRoots {

  private static final int MAX_DEPTH = 12;

  /** The most equations which are tried for the elimination of a variable. */
  private static final int MAX_CANDIDATES = 2;

  /** The most real solutions which are merged from several factors. */
  private static final int MAX_MERGED = 2000;

  /** The relative distance of two solutions which are the same one. */
  private static final double SAME = 1.0e-9;

  private final EvalEngine engine;

  private RealSystemRoots(EvalEngine engine) {
    this.engine = engine;
  }

  /**
   * @param functions the functions whose common zeros are searched, as many as variables
   * @param conditions the relations <code>g&gt;h, g&gt;=h, g&lt;h, g&lt;=h</code>
   * @return the solutions at which every part of the functions is real in ascending order,
   *         {@link IntervalRoots#TOO_MANY}, or <code>null</code> if the system isn't made smaller
   *         or the list wouldn't be complete
   */
  public static List<double[]> solve(IAST functions, IAST conditions, IAST variables,
      EvalEngine engine) {
    final RealSystemRoots system = new RealSystemRoots(engine);
    final List<double[]> result = system.split(functions, conditions, variables, 0);
    if (result != null && result != IntervalRoots.TOO_MANY) {
      result.sort((a, b) -> {
        for (int i = 0; i < a.length; i++) {
          if (Math.abs(a[i] - b[i]) > SAME * Math.max(1.0, Math.abs(a[i]))) {
            return Double.compare(a[i], b[i]);
          }
        }
        return 0;
      });
    }
    return result;
  }

  private List<double[]> split(IAST functions, IAST conditions, IAST variables, int depth) {
    engine.checkTimeLimit();
    if (depth > MAX_DEPTH) {
      return null;
    }
    for (int i = 1; i < functions.size(); i++) {
      final IExpr f = functions.get(i);
      if (f.isFree(x -> variables.contains(x), true)) {
        // 0==0 leaves infinitely many solutions, or the others are contradictory
        return f.isNumericFunction(true) && !f.isPossibleZero(false) ? new ArrayList<double[]>()
            : null;
      }
      final IAST factors = factors(f, variables);
      if (factors.isList1() && factors.first().equals(f)) {
        continue;
      }
      final List<double[]> result = new ArrayList<double[]>();
      boolean isUnknown = false;
      for (IExpr factor : factors) {
        final List<double[]> part =
            split(functions.setAtCopy(i, factor), conditions, variables, depth + 1);
        if (part == IntervalRoots.TOO_MANY) {
          return part;
        }
        isUnknown |= part == null;
        if (!isUnknown) {
          for (double[] root : part) {
            if (Double.isFinite(valueAt(f, variables, root))) {
              addSolution(root, result);
            }
          }
        }
      }
      return isUnknown || result.size() > MAX_MERGED ? null : result;
    }
    if (variables.argSize() > 1) {
      final List<double[]> result = eliminateLinear(functions, conditions, variables, depth);
      if (result != null) {
        return result;
      }
    }
    List<double[]> result = IntervalRoots.solve(functions, conditions, variables, true, engine);
    if (result == null && variables.isList1()) {
      // E^x-2*x*E^x is the difference of two large values for a large x
      final IExpr f = functions.arg1();
      final IExpr collected =
          engine.evalQuiet(F.Collect(F.Expand(f), F.Exp(variables.arg1())));
      if (!collected.equals(f)) {
        result =
            IntervalRoots.solve(F.list(collected), conditions, variables, true, engine);
      }
    }
    if (result == null && variables.argSize() == 2) {
      result = eliminateQuadratic(functions, conditions, variables, depth);
    }
    return result;
  }

  /**
   * The factors which have a real zero, each of them once.
   *
   * @return a list with <code>f</code> if it isn't a product
   */
  private IAST factors(IExpr f, IAST variables) {
    IExpr product = f;
    if (f.isPlus()) {
      product = productOfCircular((IAST) f);
      if (product.isNIL()) {
        product = engine.evalQuiet(F.Factor(f));
      }
    }
    if (!product.isTimes() && !product.isPower()) {
      return F.list(f);
    }
    final IASTAppendable result = F.ListAlloc();
    appendFactors(product, variables, result);
    // the expanded form of one factor has wider enclosures
    return result.isList1() && f.isPlus() && !product.has(x -> x.isPower()
        && x.exponent().isInteger() && x.base().equals(result.arg1()), false) ? F.list(f)
            : result;
  }

  private static void appendFactors(IExpr product, IAST variables, IASTAppendable result) {
    if (product.isTimes()) {
      ((IAST) product).forEach(x -> appendFactors(x, variables, result));
    } else if (product.isFree(x -> variables.contains(x), true) || product.isExp()) {
      return;
    } else if (product.isPower() && product.exponent().isPositive()) {
      appendFactors(product.base(), variables, result);
    } else if (product.isPower() && (product.exponent().isNegative()
        || product.base().isPositiveResult())) {
      return;
    } else if (!result.contains(product)) {
      result.append(product);
    }
  }

  /**
   * <code>Sin(a)-Sin(b)</code> as a product, also for <code>Cos</code> and other signs and with a
   * common number as factor.
   */
  private IExpr productOfCircular(IAST sum) {
    if (sum.argSize() != 2) {
      return F.NIL;
    }
    final IExpr[] angle = new IExpr[2];
    final IExpr[] factor = new IExpr[2];
    for (int i = 0; i < 2; i++) {
      IExpr term = sum.get(i + 1);
      factor[i] = F.C1;
      if (term.isTimes2() && term.first().isNumber()) {
        factor[i] = term.first();
        term = term.second();
      }
      if (term.isSin()) {
        angle[i] = term.first();
      } else if (term.isCos()) {
        // Cos(b) == Sin(Pi/2-b)
        angle[i] = F.Subtract(F.CPiHalf, term.first());
      } else {
        return F.NIL;
      }
    }
    final boolean isSum = factor[0].equals(factor[1]);
    if (!isSum && !factor[0].equals(factor[1].negate())) {
      return F.NIL;
    }
    final IExpr half = engine.evaluate(F.Expand(F.Times(F.C1D2, F.Plus(angle[0], angle[1]))));
    final IExpr difference =
        engine.evaluate(F.Expand(F.Times(F.C1D2, F.Subtract(angle[0], angle[1]))));
    return engine.evaluate(isSum ? F.Times(F.Sin(half), F.Cos(difference))
        : F.Times(F.Cos(half), F.Sin(difference)));
  }

  /** An equation which is solved for a variable. */
  private record Solved(int equation, int variable, IExpr value, long size) {
  }

  /** Solve an equation for a variable which has a constant coefficient. */
  private List<double[]> eliminateLinear(IAST functions, IAST conditions, IAST variables,
      int depth) {
    final List<Solved> candidates = new ArrayList<Solved>();
    for (int i = 1; i < functions.size(); i++) {
      final IExpr f = functions.get(i);
      for (int j = 1; j < variables.size(); j++) {
        final IExpr v = variables.get(j);
        if (f.isFree(v, true)) {
          continue;
        }
        final IExpr[] linear = f.linear(v);
        if (linear == null || !linear[0].isFree(v, true) || !linear[1].isNumericFunction(true)
            || linear[1].isPossibleZero(false)) {
          continue;
        }
        final IExpr value =
            engine.evaluate(F.Expand(F.Divide(F.Negate(linear[0]), linear[1])));
        candidates.add(new Solved(i, j, value, value.leafCount()));
      }
    }
    candidates.sort((a, b) -> Long.compare(a.size, b.size));
    for (int i = 0; i < candidates.size() && i < MAX_CANDIDATES; i++) {
      final Solved s = candidates.get(i);
      final List<double[]> result = substituted(functions, conditions, variables, s.equation,
          s.variable, s.value, depth);
      if (result != null) {
        return result;
      }
    }
    return null;
  }

  /** Solve an equation for a variable whose square has a constant coefficient. */
  private List<double[]> eliminateQuadratic(IAST functions, IAST conditions, IAST variables,
      int depth) {
    for (int i = 1; i < functions.size(); i++) {
      final IExpr f = functions.get(i);
      for (int j = 1; j < variables.size(); j++) {
        final IExpr v = variables.get(j);
        if (f.isFree(v, true) || !f.isPolynomial(v) || !f.isPolynomialOfMaxDegree(v, 2)) {
          continue;
        }
        final IExpr a = engine.evaluate(F.Coefficient(f, v, F.C2));
        if (!a.isNumericFunction(true) || a.isPossibleZero(false)) {
          continue;
        }
        final IExpr p =
            engine.evaluate(F.Divide(F.Coefficient(f, v, F.C1), F.Times(F.CN2, a)));
        final IExpr q = engine.evaluate(
            F.Expand(F.Subtract(F.Sqr(p), F.Divide(F.Coefficient(f, v, F.C0), a))));
        final List<double[]> result = new ArrayList<double[]>();
        for (int sign = -1; sign <= 1; sign += 2) {
          final IExpr value =
              engine.evaluate(F.Plus(p, F.Times(F.ZZ(sign), F.Sqrt(q))));
          final List<double[]> part =
              substituted(functions, conditions, variables, i, j, value, depth);
          if (part == null || part == IntervalRoots.TOO_MANY) {
            return part;
          }
          part.forEach(root -> addSolution(root, result));
        }
        return result;
      }
    }
    return null;
  }

  private List<double[]> substituted(IAST functions, IAST conditions, IAST variables, int equation,
      int variable, IExpr value, int depth) {
    final IExpr v = variables.get(variable);
    final IAST others = functions.removeAtCopy(equation);
    final IAST rest = variables.removeAtCopy(variable);
    final IExpr system = engine.evalQuiet(F.subst(others, v, value));
    final IExpr relations = F.subst(conditions, v, value);
    if (!system.isList() || system.argSize() != rest.argSize()) {
      return null;
    }
    final IASTAppendable remaining = F.ListAlloc(relations.argSize());
    for (IExpr relation : (IAST) relations) {
      if (relation.isFree(x -> rest.contains(x), true)) {
        final IExpr truth = engine.evalQuiet(relation);
        if (truth.isFalse()) {
          return new ArrayList<double[]>();
        }
        if (!truth.isTrue()) {
          return null;
        }
      } else {
        remaining.append(relation);
      }
    }
    final List<double[]> part = split((IAST) system, remaining, rest, depth + 1);
    if (part == null || part == IntervalRoots.TOO_MANY) {
      return part;
    }
    final List<double[]> result = new ArrayList<double[]>(part.size());
    for (double[] root : part) {
      final double x = valueAt(value, rest, root);
      if (Double.isNaN(x)) {
        // not real, like Log(x) for x==-1
        continue;
      }
      if (Double.isInfinite(x)) {
        return null;
      }
      final double[] solution = new double[root.length + 1];
      System.arraycopy(root, 0, solution, 0, variable - 1);
      solution[variable - 1] = x;
      System.arraycopy(root, variable - 1, solution, variable, root.length - variable + 1);
      result.add(solution);
    }
    return result;
  }

  /** @return <code>NaN</code> if the value or a part of it isn't real */
  private static double valueAt(IExpr function, IAST variables, double[] point) {
    return F.subst(function, e -> {
      final int position = variables.indexOf(e);
      return position > 0 ? F.num(point[position - 1]) : F.NIL;
    }).evalfNaN();
  }

  private static void addSolution(double[] root, List<double[]> solutions) {
    for (double[] other : solutions) {
      boolean same = true;
      for (int i = 0; i < root.length; i++) {
        same &= Math.abs(other[i] - root[i]) <= SAME * Math.max(1.0, Math.abs(root[i]));
      }
      if (same) {
        return;
      }
    }
    solutions.add(root);
  }
}
