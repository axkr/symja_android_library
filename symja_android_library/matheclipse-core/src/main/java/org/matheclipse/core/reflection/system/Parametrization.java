package org.matheclipse.core.reflection.system;

import java.util.ArrayList;
import java.util.List;
import org.matheclipse.core.builtin.LinearAlgebra;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;

/**
 * Proves that the map of a <code>ParametricRegion</code> takes different parameters to different
 * points, up to a set of measure zero. Only then the integral over the parameters is the one over
 * the region: <code>{Cos(t),Sin(t)}</code> for <code>0<=t<=4*Pi</code> covers the circle twice.
 *
 * <p>
 * The parameters are determined from the point one after the other: by a coordinate, or the sum of
 * the squares of two or three of them, which is monotone in one remaining parameter, by a cosine
 * and a sine of the same angle, or all of the remaining ones by linear equations.
 */
final class Parametrization {

  private final IAST parameters;

  /** The ranges <code>{u, from, to}</code> of the parameters. */
  private final IExpr[] ranges;

  private final EvalEngine engine;

  /** The parameters which aren't determined yet. */
  private final List<IExpr> open = new ArrayList<>();

  /** Functions of the parameters whose values are determined by the point. */
  private final List<IExpr> known = new ArrayList<>();

  private Parametrization(IAST parameters, IExpr[] ranges, EvalEngine engine) {
    this.parameters = parameters;
    this.ranges = ranges;
    this.engine = engine;
    for (IExpr u : parameters) {
      open.add(u);
    }
  }

  /**
   * Whether the map is proved to be one-to-one inside of the ranges of the parameters.
   *
   * @param ranges the lists <code>{u, from, to}</code> in the order of the parameters
   */
  static boolean isOneToOne(IAST map, IAST parameters, IExpr[] ranges, EvalEngine engine) {
    return new Parametrization(parameters, ranges, engine).determines(map);
  }

  private boolean determines(IAST map) {
    final List<IExpr> shifted = new ArrayList<>();
    for (IExpr coordinate : map) {
      final IExpr function = withoutConstants(coordinate);
      if (!isDetermined(function)) {
        shifted.add(function);
      }
    }
    known.addAll(shifted);
    final int n = shifted.size();
    for (int i = 0; i < n; i++) {
      for (int j = i + 1; j < n; j++) {
        addRadius(F.Plus(F.Sqr(shifted.get(i)), F.Sqr(shifted.get(j))));
        for (int k = j + 1; k < n; k++) {
          addRadius(F.Plus(F.Sqr(shifted.get(i)), F.Sqr(shifted.get(j)), F.Sqr(shifted.get(k))));
        }
      }
    }
    while (!open.isEmpty()) {
      engine.checkTimeLimit();
      if (!byMonotony() && !byAngle()) {
        return isLinear();
      }
    }
    return true;
  }

  private boolean isDetermined(IExpr expr) {
    return expr.isFree(open::contains, true);
  }

  /** The function without the summands and factors which are free of the parameters. */
  private IExpr withoutConstants(IExpr coordinate) {
    IExpr function = engine.evaluate(coordinate);
    if (function.isPlus()) {
      function = ((IAST) function).select(x -> !isDetermined(x)).oneIdentity0();
    }
    return function.isTimes() ? ((IAST) function).select(x -> !isDetermined(x)).oneIdentity1()
        : function;
  }

  /** The sum of squares, and its root if this is a function without zeros between the bounds. */
  private void addRadius(IExpr sumOfSquares) {
    final IExpr square = engine.evaluate(F.Simplify(sumOfSquares));
    known.add(square);
    final IExpr root = engine.evaluate(F.PowerExpand(F.Sqrt(square)));
    if (root.isFree(x -> x.isSqrt(), false) && isNever(F.Less(root, F.C0))) {
      known.add(root);
    }
  }

  /** Whether the relation is wrong for all parameters in their ranges. */
  private boolean isNever(IExpr relation) {
    final IASTAppendable conditions = F.And();
    final IASTAppendable used = F.ListAlloc(parameters.argSize());
    conditions.append(relation);
    for (int i = 1; i < parameters.size(); i++) {
      if (!relation.isFree(parameters.get(i))) {
        used.append(parameters.get(i));
        conditions.append(F.Less(ranges[i - 1].second(), parameters.get(i)));
        conditions.append(F.Less(parameters.get(i), ranges[i - 1].getAt(3)));
      }
    }
    return used.isEmpty() ? engine.evaluate(relation).isFalse()
        : engine.evalQuiet(F.Reduce(conditions, used, S.Reals)).isFalse();
  }

  /** A known function of only one open parameter which is monotone in it. */
  private boolean byMonotony() {
    for (IExpr function : known) {
      IExpr parameter = null;
      int count = 0;
      for (IExpr u : open) {
        if (!function.isFree(u)) {
          parameter = u;
          count++;
        }
      }
      if (count == 1 && isMonotone(function, parameter)) {
        open.remove(parameter);
        return true;
      }
    }
    return false;
  }

  private boolean isMonotone(IExpr function, IExpr u) {
    final IExpr slope = engine.evaluate(F.Factor(F.D(function, u)));
    if (slope.isZero()) {
      return false;
    }
    // the factors which are free of u don't change their sign with u
    for (IExpr factor : slope.isTimes() ? (IAST) slope : F.List(slope)) {
      if (!factor.isFree(u) && !isNever(F.Less(factor, F.C0))
          && !isNever(F.Greater(factor, F.C0))) {
        return false;
      }
    }
    return true;
  }

  /**
   * Two known functions <code>a+b*Cos(k*u+c)</code> and <code>d+e*Sin(k*u+c)</code> with determined
   * coefficients, for not more than one turn.
   */
  private boolean byAngle() {
    for (IExpr u : open) {
      final List<IExpr> angles = new ArrayList<>();
      for (IExpr function : known) {
        final IExpr cosine = angle(function, u, true);
        if (cosine != null) {
          angles.add(cosine);
        }
      }
      for (IExpr function : known) {
        final IExpr sine = angle(function, u, false);
        if (sine != null && angles.contains(sine) && isAtMostOneTurn(sine, u)) {
          open.remove(u);
          return true;
        }
      }
    }
    return false;
  }

  /** The argument of the only cosine or sine in a function which is linear in it, or null. */
  private IExpr angle(IExpr function, IExpr u, boolean cosine) {
    final IExpr[] found = new IExpr[1];
    function.isFree(x -> {
      if (!x.isFree(u) && (cosine ? x.isCos() : x.isSin())) {
        found[0] = x;
      }
      return false;
    }, false);
    if (found[0] == null) {
      return null;
    }
    final IExpr v = F.Dummy("v");
    final IExpr linear = F.subst(function, found[0], v);
    if (!linear.isFree(open::contains, true)) {
      return null;
    }
    final IExpr slope = engine.evaluate(F.Simplify(F.D(linear, v)));
    return slope.isZero() || !slope.isFree(v) ? null : found[0].first();
  }

  private boolean isAtMostOneTurn(IExpr angle, IExpr u) {
    final IExpr speed = engine.evaluate(F.D(angle, u));
    final IExpr range = ranges[parameters.indexOf(u) - 1];
    return !speed.isZero() && speed.isFree(open::contains, true)
        && engine.evalTrue(F.LessEqual(
            F.Times(F.Abs(speed), F.Subtract(range.getAt(3), range.second())), F.C2Pi));
  }

  /** Whether the known functions are linear in the open parameters and determine all of them. */
  private boolean isLinear() {
    final IASTAppendable matrix = F.ListAlloc(known.size());
    for (IExpr function : known) {
      final IExpr row =
          engine.evaluate(F.Map(F.Function(F.D(function, F.Slot1)), F.ListAlloc(open)));
      if (row.isList() && row.isFree(open::contains, true)) {
        matrix.append(row);
      }
    }
    return matrix.argSize() >= open.size() && LinearAlgebra.pivotRank(matrix, engine) == open.size();
  }
}
