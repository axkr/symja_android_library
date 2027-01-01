package org.matheclipse.core.builtin.graphics3d;

import java.util.ArrayList;
import java.util.List;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.generic.MultiVariateNumerical;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;
import org.matheclipse.core.interfaces.ISymbol;

/**
 * A condition on the points of space as a field: negative where the condition holds, positive where
 * it doesn't, and <code>NaN</code> where it cannot be decided.
 *
 * <p>
 * Every comparison is sampled on its own, <code>a &lt; b</code> as <code>a - b</code>, and the
 * parts are combined as the logic of three values does it: <code>Or</code> holds if one part does,
 * whether the others have a value or not, and <code>And</code> fails if one part does. A comparison
 * whose difference is no finite real number - <code>x &lt; Infinity</code>, an overflow - and any
 * other predicate are decided by evaluating them, which gives <code>-1</code> or <code>1</code>.
 */
abstract class RegionField {

  /** The field at the point <code>at</code>. */
  abstract double value(double[] at);

  /**
   * Whether the condition has been decided at a point so far; a comparison counts as decided, for
   * its parts may just have no value in the box.
   */
  boolean isDecided() {
    return true;
  }

  /** The distance from a face of the box, relative to the width of the box. */
  private static final double FACE_DISTANCE = 1.0e-9;

  /**
   * This field in a box, with the values on the faces taken from just inside the box.
   *
   * <p>
   * A region which fills its box up to a face has the value <code>0</code> all over that face, which
   * is neither inside nor outside, and the surface gets a ragged edge there.
   */
  RegionField inBox(double[] min, double[] max) {
    final RegionField field = this;
    final double[] low = new double[min.length];
    final double[] high = new double[min.length];
    for (int c = 0; c < min.length; c++) {
      final double distance = FACE_DISTANCE * (max[c] - min[c]);
      low[c] = min[c] + distance;
      high[c] = max[c] - distance;
    }
    return new RegionField() {
      @Override
      double value(double[] at) {
        final double[] inside = new double[at.length];
        for (int c = 0; c < at.length; c++) {
          inside[c] = Math.min(Math.max(at[c], low[c]), high[c]);
        }
        return field.value(inside);
      }

      @Override
      boolean isDecided() {
        return field.isDecided();
      }
    };
  }

  /**
   * @param condition the condition on the <code>variables</code>
   * @return <code>null</code> if <code>condition</code> cannot be one, such as a number or a list
   */
  static RegionField of(IExpr condition, IAST variables, EvalEngine engine) {
    if (condition.isTrue() || condition.isFalse()) {
      return constant(condition.isTrue() ? -1.0 : 1.0);
    }
    if (condition.isList() || condition.isNumber() || condition.isString()) {
      return null;
    }
    if (!condition.isAST() || condition.argSize() < 1) {
      return new Predicate(condition, variables, engine);
    }
    IAST ast = (IAST) condition;
    if (ast.isAST(S.Not, 2)) {
      final RegionField inner = of(ast.arg1(), variables, engine);
      return inner == null ? null : new RegionField() {
        @Override
        double value(double[] at) {
          return -inner.value(at);
        }

        @Override
        boolean isDecided() {
          return inner.isDecided();
        }
      };
    }
    if (ast.isAnd() || ast.isOr()) {
      List<RegionField> parts = new ArrayList<>(ast.argSize());
      for (IExpr arg : ast) {
        RegionField part = of(arg, variables, engine);
        if (part == null) {
          return null;
        }
        parts.add(part);
      }
      return new Combination(parts, ast.isAnd());
    }
    if (ast.isAST(S.Inequality) && ast.argSize() >= 3 && (ast.argSize() & 1) == 1) {
      // a < b <= c holds where both a < b and b <= c do
      List<RegionField> parts = new ArrayList<>(ast.argSize() / 2);
      for (int i = 1; i + 2 < ast.size(); i += 2) {
        parts.add(comparison(F.binaryAST2(ast.get(i + 1), ast.get(i), ast.get(i + 2)), variables,
            engine));
      }
      return new Combination(parts, true);
    }
    if (isOrder(ast) && ast.argSize() >= 2) {
      List<RegionField> parts = new ArrayList<>(ast.argSize() - 1);
      for (int i = 1; i < ast.argSize(); i++) {
        parts.add(
            comparison(F.binaryAST2(ast.head(), ast.get(i), ast.get(i + 1)), variables, engine));
      }
      return parts.size() == 1 ? parts.get(0) : new Combination(parts, true);
    }
    return comparison(ast, variables, engine);
  }

  private static boolean isOrder(IAST ast) {
    return ast.isAST(S.Less) || ast.isAST(S.LessEqual) || ast.isAST(S.Greater)
        || ast.isAST(S.GreaterEqual);
  }

  private static RegionField comparison(IAST ast, IAST variables, EvalEngine engine) {
    if (ast.isAST(S.Unequal, 3) || ast.isAST(S.Equal, 3)) {
      // the points of a surface have no volume: a solid without them is drawn like the whole one
      return new Level(F.Subtract(ast.arg1(), ast.arg2()), ast, variables, engine,
          ast.isAST(S.Unequal, 3) ? -1.0 : 1.0);
    }
    if (isOrder(ast)) {
      boolean less = ast.isAST(S.Less) || ast.isAST(S.LessEqual);
      return new Level(
          less ? F.Subtract(ast.arg1(), ast.arg2()) : F.Subtract(ast.arg2(), ast.arg1()), ast,
          variables, engine, Double.NaN);
    }
    return new Predicate(ast, variables, engine);
  }

  private static RegionField constant(double value) {
    return new RegionField() {
      @Override
      double value(double[] at) {
        return value;
      }
    };
  }

  /** <code>And</code> as the largest of its parts, <code>Or</code> as the smallest. */
  private static final class Combination extends RegionField {
    private final List<RegionField> parts;
    private final boolean and;

    Combination(List<RegionField> parts, boolean and) {
      this.parts = parts;
      this.and = and;
    }

    @Override
    double value(double[] at) {
      double result = Double.NaN;
      boolean undecided = false;
      for (RegionField part : parts) {
        double value = part.value(at);
        if (Double.isNaN(value)) {
          undecided = true;
        } else if (Double.isNaN(result)) {
          result = value;
        } else {
          result = and ? Math.max(result, value) : Math.min(result, value);
        }
      }
      if (undecided && !(and ? result > 0.0 : result < 0.0)) {
        // the parts which have a value leave it to the others
        return Double.NaN;
      }
      return result;
    }

    @Override
    boolean isDecided() {
      return parts.stream().allMatch(RegionField::isDecided);
    }
  }

  /** A comparison as the difference of its sides. */
  private static final class Level extends RegionField {
    private final MultiVariateNumerical difference;
    private final Predicate comparison;
    /** What the comparison is where the difference is a number, or <code>NaN</code> for its value. */
    private final double almostEverywhere;

    Level(IExpr difference, IAST comparison, IAST variables, EvalEngine engine,
        double almostEverywhere) {
      this.difference = new MultiVariateNumerical(difference, variables);
      this.comparison = new Predicate(comparison, variables, engine);
      this.almostEverywhere = almostEverywhere;
    }

    @Override
    double value(double[] at) {
      double value = difference.value(at);
      if (!Double.isFinite(value)) {
        return comparison.value(at);
      }
      return Double.isNaN(almostEverywhere) ? value : almostEverywhere;
    }
  }

  /** Any other predicate: <code>-1</code> where it is <code>True</code>. */
  private static final class Predicate extends RegionField {
    private final IExpr predicate;
    private final IAST variables;
    private final EvalEngine engine;
    private boolean decided = false;

    Predicate(IExpr predicate, IAST variables, EvalEngine engine) {
      this.predicate = predicate;
      this.variables = variables;
      this.engine = engine;
    }

    @Override
    double value(double[] at) {
      IExpr value = engine.evaluate(F.subst(predicate,
          F.mapRange(0, at.length, i -> F.Rule(variables.get(i + 1), F.num(at[i])))));
      if (value.isTrue() || value.isFalse()) {
        decided = true;
        return value.isTrue() ? -1.0 : 1.0;
      }
      return Double.NaN;
    }

    @Override
    boolean isDecided() {
      return decided;
    }
  }

  /** The variables of a box as the list this class takes. */
  static IAST variables(ISymbol[] vars) {
    return F.List(vars[0], vars[1], vars[2]);
  }
}
