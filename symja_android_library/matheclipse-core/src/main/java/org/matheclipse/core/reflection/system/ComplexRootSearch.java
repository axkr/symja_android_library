package org.matheclipse.core.reflection.system;

import org.hipparchus.complex.Complex;
import org.matheclipse.core.eval.Errors;
import org.matheclipse.core.eval.EvalEngine;
import org.matheclipse.core.expression.F;
import org.matheclipse.core.interfaces.IAST;
import org.matheclipse.core.interfaces.IExpr;

/**
 * Broyden's method in complex arithmetic for equations without a derivative which can be evaluated,
 * like those of a function <code>g(x_?NumericQ) := ...</code>. For one variable it is the secant
 * method.
 *
 * <p>
 * The jacobian matrix is built from difference quotients at the start and brought up to date with
 * one evaluation of the equations per step. A step which doesn't make the residual smaller is
 * halved; if that doesn't help the matrix is built again at the current point.
 *
 * <p>
 * See: <a href="https://en.wikipedia.org/wiki/Broyden%27s_method">Wikipedia - Broyden's method</a>
 */
final class ComplexRootSearch {
  private static final int MAX_HALVINGS = 30;

  /** An imaginary part below this fraction of the size of the point is rounding noise. */
  private static final double CHOP = 1.0e-14;

  private final IAST functions;
  private final IAST variables;
  private final EvalEngine engine;
  private final int n;

  /** The largest absolute value of the equations at the point {@link #solve} returned. */
  private double residual = Double.NaN;

  /**
   * @param functions the list of the functions whose common zero is searched
   * @param variables the list of as many variables
   */
  ComplexRootSearch(IAST functions, IAST variables, EvalEngine engine) {
    this.functions = functions;
    this.variables = variables;
    this.engine = engine;
    this.n = variables.argSize();
  }

  double residual() {
    return residual;
  }

  /**
   * @param start the start values
   * @param widths the differences of a second start value to the first one, or <code>0</code>
   * @param maxIterations the maximum number of steps
   * @return the point with the smallest residual, or <code>null</code> if the functions have no
   *         finite value at the start
   */
  Complex[] solve(Complex[] start, Complex[] widths, int maxIterations) {
    Complex[] x = start.clone();
    Complex[] f = value(x);
    if (f == null) {
      return null;
    }
    residual = norm(f);
    Complex[][] jacobian = differenceQuotients(x, f, widths);
    boolean fresh = true;
    for (int iteration = 0; iteration < maxIterations && residual > 0.0; iteration++) {
      engine.checkTimeLimit();
      Complex[] step = linearSolve(jacobian, f);
      Complex[] xNext = null;
      Complex[] fNext = null;
      if (step != null) {
        double shrink = 1.0;
        for (int i = 0; i < MAX_HALVINGS && fNext == null; i++) {
          Complex[] trial = new Complex[n];
          for (int j = 0; j < n; j++) {
            trial[j] = x[j].subtract(step[j].multiply(shrink));
          }
          Complex[] fTrial = value(trial);
          if (fTrial != null && norm(fTrial) < residual) {
            xNext = trial;
            fNext = fTrial;
          }
          shrink *= 0.5;
        }
      }
      if (fNext == null) {
        if (fresh) {
          break;
        }
        jacobian = differenceQuotients(x, f, null);
        fresh = true;
        continue;
      }
      update(jacobian, x, xNext, f, fNext);
      fresh = false;
      x = xNext;
      f = fNext;
      residual = norm(f);
    }
    return x;
  }

  /** The complex number <code>z</code>, a real one if the imaginary part is rounding noise. */
  static IExpr toExpr(Complex z) {
    return Math.abs(z.getImaginary()) <= CHOP * Math.max(1.0, z.norm()) ? F.num(z.getReal())
        : F.complexNum(z);
  }

  /** @return <code>null</code> if a function has no finite value at <code>x</code> */
  private Complex[] value(Complex[] x) {
    Complex[] result = new Complex[n];
    try {
      IExpr at = engine.evalQuiet(F.N(F.subst(functions, v -> {
        int i = variables.indexOf(v);
        return i > 0 ? F.complexNum(x[i - 1]) : F.NIL;
      })));
      if (!at.isList() || at.argSize() != n) {
        return null;
      }
      for (int i = 0; i < n; i++) {
        IExpr component = ((IAST) at).get(i + 1);
        if (component.isList1()) {
          component = component.first();
        }
        if (!component.isNumber()) {
          return null;
        }
        result[i] = component.evalfc();
        if (result[i].isNaN() || result[i].isInfinite()) {
          return null;
        }
      }
    } catch (RuntimeException rex) {
      Errors.rethrowsInterruptException(rex);
      return null;
    }
    return result;
  }

  private Complex[][] differenceQuotients(Complex[] x, Complex[] f, Complex[] widths) {
    Complex[][] jacobian = new Complex[n][n];
    for (int j = 0; j < n; j++) {
      Complex width = widths == null || widths[j].isZero()
          ? new Complex(1.0e-7 * Math.max(1.0, x[j].norm()))
          : widths[j];
      Complex[] shifted = x.clone();
      shifted[j] = x[j].add(width);
      Complex[] g = value(shifted);
      for (int i = 0; i < n; i++) {
        jacobian[i][j] = g == null ? Complex.ZERO : g[i].subtract(f[i]).divide(width);
      }
    }
    return jacobian;
  }

  /** <code>J += (df - J.dx) dx^H / (dx^H.dx)</code> */
  private void update(Complex[][] jacobian, Complex[] x, Complex[] xNext, Complex[] f,
      Complex[] fNext) {
    Complex[] dx = new Complex[n];
    double squared = 0.0;
    for (int i = 0; i < n; i++) {
      dx[i] = xNext[i].subtract(x[i]);
      squared += dx[i].norm() * dx[i].norm();
    }
    if (squared <= 1.0e-300) {
      return;
    }
    for (int i = 0; i < n; i++) {
      Complex difference = fNext[i].subtract(f[i]);
      for (int k = 0; k < n; k++) {
        difference = difference.subtract(jacobian[i][k].multiply(dx[k]));
      }
      for (int k = 0; k < n; k++) {
        jacobian[i][k] =
            jacobian[i][k].add(difference.multiply(dx[k].conjugate()).divide(squared));
      }
    }
  }

  /** Gauss elimination with partial pivoting, <code>null</code> for a singular matrix. */
  private Complex[] linearSolve(Complex[][] matrix, Complex[] vector) {
    Complex[][] a = new Complex[n][];
    Complex[] b = vector.clone();
    for (int i = 0; i < n; i++) {
      a[i] = matrix[i].clone();
    }
    for (int c = 0; c < n; c++) {
      int pivot = c;
      for (int r = c + 1; r < n; r++) {
        if (a[r][c].norm() > a[pivot][c].norm()) {
          pivot = r;
        }
      }
      if (!(a[pivot][c].norm() > 0.0)) {
        return null;
      }
      Complex[] row = a[pivot];
      a[pivot] = a[c];
      a[c] = row;
      Complex t = b[pivot];
      b[pivot] = b[c];
      b[c] = t;
      for (int r = c + 1; r < n; r++) {
        Complex factor = a[r][c].divide(a[c][c]);
        for (int k = c; k < n; k++) {
          a[r][k] = a[r][k].subtract(factor.multiply(a[c][k]));
        }
        b[r] = b[r].subtract(factor.multiply(b[c]));
      }
    }
    for (int r = n - 1; r >= 0; r--) {
      for (int k = r + 1; k < n; k++) {
        b[r] = b[r].subtract(a[r][k].multiply(b[k]));
      }
      b[r] = b[r].divide(a[r][r]);
      if (b[r].isNaN() || b[r].isInfinite()) {
        return null;
      }
    }
    return b;
  }

  private static double norm(Complex[] vector) {
    double result = 0.0;
    for (Complex z : vector) {
      result = Math.max(result, z.norm());
    }
    return result;
  }
}
