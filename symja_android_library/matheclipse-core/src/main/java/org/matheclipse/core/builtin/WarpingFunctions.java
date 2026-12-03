package org.matheclipse.core.builtin;

import org.matheclipse.core.annotation.AllowNIL;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.eval.interfaces.AbstractFunctionEvaluator;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.expression.ImplementationStatus;
import org.matheclipse.core.expression.S;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IASTAppendable;
import org.matheclipse.core.interfaces.IExpr;

/**
 * Dynamic time warping: <code>WarpingDistance(s1, s2)</code> is the smallest sum of the distances
 * of matched elements over the monotone matchings of two sequences of numbers or of vectors, and
 * <code>WarpingCorrespondence(s1, s2)</code> gives the matched positions
 * <code>{{i1, i2, ...}, {j1, j2, ...}}</code>. A third argument <code>r</code> (or
 * <code>{"SakoeChiba", r}</code>) keeps the matching within <code>r</code> positions of the
 * diagonal. The option <code>DistanceFunction -&gt; f</code> replaces the Euclidean distance.
 */
public final class WarpingFunctions {

  private WarpingFunctions() {}

  /** The largest number of pairs of elements. */
  private static final long MAX_CELLS = 4_000_000L;

  private static final class Warping extends AbstractFunctionEvaluator {
    private final boolean correspondence;

    Warping(boolean correspondence) {
      this.correspondence = correspondence;
    }

    /** <code>True</code> and <code>False</code> as 1 and 0. */
    private static IExpr bit(IExpr element) {
      return element.isTrue() ? F.C1 : element.isFalse() ? F.C0 : element;
    }

    /** The elements as points of the same dimension, or {@code null}. */
    private static double[][] points(IExpr sequence) {
      if (!sequence.isList() || sequence.argSize() == 0) {
        return null;
      }
      IAST list = (IAST) sequence;
      double[][] points = new double[list.argSize()][];
      for (int i = 0; i < points.length; i++) {
        IExpr element = list.get(i + 1);
        points[i] = ClosedFormDistributions.doubles(element.isList()
            ? ((IAST) element).map(Warping::bit, 1)
            : F.list(bit(element)));
        if (points[i] == null || points[i].length == 0 || points[i].length != points[0].length) {
          return null;
        }
      }
      return points;
    }

    /** The radius of the band, <code>-1</code> if it is not valid. */
    private static int radius(IExpr window) {
      if (window == S.Automatic || window == S.None || window == S.Infinity) {
        return Integer.MAX_VALUE;
      }
      if (window.isList2() && window.first().isString("SakoeChiba")) {
        window = window.second();
      }
      return window.toIntDefault(-1);
    }

    @Override
    public @AllowNIL IExpr evaluate(final IAST ast, EvalEngine engine) {
      int positional = ast.argSize();
      IExpr distance = F.NIL;
      while (positional > 2 && ast.get(positional).isRuleAST()) {
        IExpr option = ast.get(positional--);
        if (option.first() != S.DistanceFunction) {
          return F.NIL;
        }
        if (option.second() != S.Automatic) {
          distance = option.second();
        }
      }
      if (positional > 3) {
        return F.NIL;
      }
      double[][] x = points(ast.arg1());
      double[][] y = points(ast.arg2());
      if (x == null || y == null) {
        // Expecting a real-valued numeric or Boolean vector or matrix instead of `1`.
        return Errors.printMessage(ast.topHead(), "invarg",
            F.list(x == null ? ast.arg1() : ast.arg2()), engine);
      }
      int radius = positional == 3 ? radius(ast.arg3()) : Integer.MAX_VALUE;
      if (radius < 0 || (long) x.length * y.length > MAX_CELLS
          || x[0].length != y[0].length) {
        return F.NIL;
      }
      int n = x.length;
      int m = y.length;
      double[][] total = new double[n][m];
      // the column of the diagonal in row i
      double slope = n == 1 ? 0.0 : (m - 1.0) / (n - 1.0);
      // neighbouring rows of the band stay connected even for the radius 0
      double width = Math.max(radius + Math.max(0.0, slope - 1.0), Math.max(1.0, slope) / 2.0)
          + 1.0e-9;
      for (int i = 0; i < n; i++) {
        engine.checkTimeLimit();
        for (int j = 0; j < m; j++) {
          if (n > 1 && Math.abs(j - i * slope) > width) {
            total[i][j] = Double.POSITIVE_INFINITY;
            continue;
          }
          double d;
          if (distance.isPresent()) {
            d = engine.evaluate(F.N(F.binaryAST2(distance, ((IAST) ast.arg1()).get(i + 1),
                ((IAST) ast.arg2()).get(j + 1)))).evalfNaN();
            if (Double.isNaN(d)) {
              return F.NIL;
            }
          } else {
            d = 0.0;
            for (int k = 0; k < x[i].length; k++) {
              d = Math.hypot(d, x[i][k] - y[j][k]);
            }
          }
          double before = i == 0 && j == 0 ? 0.0 : Double.POSITIVE_INFINITY;
          if (i > 0 && j > 0) {
            before = total[i - 1][j - 1];
          }
          if (i > 0) {
            before = Math.min(before, total[i - 1][j]);
          }
          if (j > 0) {
            before = Math.min(before, total[i][j - 1]);
          }
          total[i][j] = d + before;
        }
      }
      if (Double.isInfinite(total[n - 1][m - 1])) {
        return F.NIL;
      }
      if (!correspondence) {
        return F.num(total[n - 1][m - 1]);
      }
      return path(total);
    }

    /** The matched positions from the end; of equal predecessors the diagonal one is taken. */
    private static IExpr path(double[][] total) {
      int i = total.length - 1;
      int j = total[0].length - 1;
      int[] first = new int[i + j + 1];
      int[] second = new int[i + j + 1];
      int length = 0;
      first[length] = i;
      second[length++] = j;
      while (i > 0 || j > 0) {
        double diagonal = i > 0 && j > 0 ? total[i - 1][j - 1] : Double.POSITIVE_INFINITY;
        double up = i > 0 ? total[i - 1][j] : Double.POSITIVE_INFINITY;
        double left = j > 0 ? total[i][j - 1] : Double.POSITIVE_INFINITY;
        if (diagonal <= up && diagonal <= left) {
          i--;
          j--;
        } else if (up <= left) {
          i--;
        } else {
          j--;
        }
        first[length] = i;
        second[length++] = j;
      }
      IASTAppendable rows = F.ListAlloc(length);
      IASTAppendable columns = F.ListAlloc(length);
      for (int k = length - 1; k >= 0; k--) {
        rows.append(F.ZZ(first[k] + 1));
        columns.append(F.ZZ(second[k] + 1));
      }
      return F.list(rows, columns);
    }

    @Override
    public int[] expectedArgSize(IAST ast) {
      return ARGS_2_INFINITY;
    }

    @Override
    public int status() {
      return ImplementationStatus.PARTIAL_SUPPORT;
    }
  }

  private static class Initializer {
    private static void init() {
      S.WarpingDistance.setEvaluator(new Warping(false));
      S.WarpingCorrespondence.setEvaluator(new Warping(true));
    }
  }

  public static void initialize() {
    Initializer.init();
  }
}
