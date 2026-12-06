package org.matheclipse.core.numerics.linalg;

import org.apfloat.Apcomplex;
import org.apfloat.Apfloat;
import org.apfloat.FixedPrecisionApcomplexHelper;
import org.matheclipse.core.eval.EvalEngine;

/**
 * Newton steps for the stabilizing solution of the discrete-time algebraic Riccati equation in
 * arbitrary precision, see {@link DiscreteRiccatiSolver}. The arithmetic has a fixed number of
 * digits, so the cancellation in the residual doesn't lower the precision of the correction.
 *
 * <p>
 * A step adds the correction <code>N</code> of
 * <code>W<sub>l</sub> N W<sub>r</sub> - N + Res(X) == 0</code>, the linearized equation with
 * <code>W<sub>l</sub> = A<sup>H</sup> - (A<sup>H</sup> X B + S) G<sup>-1</sup> B<sup>H</sup></code>,
 * <code>W<sub>r</sub> = A - B G<sup>-1</sup> (B<sup>H</sup> X A + S<sup>H</sup>)</code> and
 * <code>G = R + B<sup>H</sup> X B</code>, solved as the linear system of the Kronecker product.
 */
public final class DiscreteRiccatiRefinement {

  /** The refined solution and the number of its correct digits. */
  public static final class Result {
    public final Apcomplex[][] x;

    /** The estimated number of correct digits, at most the requested precision. */
    public final long digits;

    Result(Apcomplex[][] x, long digits) {
      this.x = x;
      this.digits = digits;
    }
  }

  /** Further steps beyond the ones which quadratic convergence needs. */
  private static final int EXTRA_STEPS = 3;

  private final FixedPrecisionApcomplexHelper h;

  private DiscreteRiccatiRefinement(long working) {
    this.h = new FixedPrecisionApcomplexHelper(working);
  }

  /**
   * Newton steps from the machine solution <code>x</code> with <code>precision</code> digits and
   * guard digits.
   *
   * @param s the cross weight, a zero matrix if there is none
   * @param hermitian whether the solution is Hermitian, then the result is made Hermitian
   * @return <code>null</code> if a step meets a singular matrix
   */
  public static Result refine(Apcomplex[][] a, Apcomplex[][] b, Apcomplex[][] q, Apcomplex[][] r,
      Apcomplex[][] s, Apcomplex[][] x, long precision, long guardDigits, boolean hermitian) {
    final long working = precision + guardDigits;
    return new DiscreteRiccatiRefinement(working).iterate(a, b, q, r, s, x, precision, working,
        hermitian);
  }

  private Result iterate(Apcomplex[][] a, Apcomplex[][] b, Apcomplex[][] q, Apcomplex[][] r,
      Apcomplex[][] s, Apcomplex[][] x, long precision, long working, boolean hermitian) {
    final int n = a.length;
    final EvalEngine engine = EvalEngine.get();
    final Apcomplex[][] ah = conjugateTranspose(a);
    final Apcomplex[][] bh = conjugateTranspose(b);
    final int maxSteps =
        EXTRA_STEPS + (int) Math.ceil(Math.log(Math.max(working, 16) / 15.0) / Math.log(2.0));
    long digits = 0;
    for (int step = 0; step < maxSteps; step++) {
      engine.checkTimeLimit();
      Apcomplex[][] g = add(r, multiply(multiply(bh, x), b));
      Apcomplex[][] rightGain = solve(g, add(multiply(multiply(bh, x), a), conjugateTranspose(s)));
      Apcomplex[][] axbs = add(multiply(multiply(ah, x), b), s);
      Apcomplex[][] leftGainH = solve(conjugateTranspose(g), conjugateTranspose(axbs));
      if (rightGain == null || leftGainH == null) {
        return null;
      }
      Apcomplex[][] wl = subtract(ah, multiply(conjugateTranspose(leftGainH), bh));
      Apcomplex[][] wr = subtract(a, multiply(b, rightGain));
      Apcomplex[][] residual =
          add(subtract(subtract(multiply(multiply(ah, x), a), x), multiply(axbs, rightGain)), q);
      // the rows of wl . N . wr are (wl x Transpose(wr)) . Flatten(N)
      final int size = n * n;
      Apcomplex[][] system = new Apcomplex[size][size];
      Apcomplex[][] rhs = new Apcomplex[size][1];
      for (int i = 0; i < n; i++) {
        for (int j = 0; j < n; j++) {
          final int row = i * n + j;
          rhs[row][0] = residual[i][j];
          for (int k = 0; k < n; k++) {
            for (int l = 0; l < n; l++) {
              Apcomplex entry = h.negate(h.multiply(wl[i][k], wr[l][j]));
              system[row][k * n + l] = row == k * n + l ? h.add(Apcomplex.ONE, entry) : entry;
            }
          }
        }
      }
      Apcomplex[][] correction = solve(system, rhs);
      if (correction == null) {
        return null;
      }
      Apfloat correctionNorm = Apfloat.ZERO;
      Apcomplex[][] next = new Apcomplex[n][n];
      for (int i = 0; i < n; i++) {
        for (int j = 0; j < n; j++) {
          Apcomplex c = correction[i * n + j][0];
          next[i][j] = h.add(x[i][j], c);
          correctionNorm = max(correctionNorm, h.abs(c));
        }
      }
      x = next;
      Apfloat norm = maxNorm(x);
      if (correctionNorm.signum() == 0 || norm.signum() == 0) {
        digits = precision;
        break;
      }
      // after the step the error is about the square of the relative correction
      long correct = 2L * (norm.scale() - correctionNorm.scale());
      digits = Math.max(digits, Math.min(precision, correct));
      if (correct >= working) {
        digits = precision;
        break;
      }
    }
    if (hermitian) {
      Apcomplex[][] symmetric = new Apcomplex[n][n];
      for (int i = 0; i < n; i++) {
        for (int j = 0; j < n; j++) {
          symmetric[i][j] = h.divide(h.add(x[i][j], h.conj(x[j][i])), new Apfloat(2));
        }
      }
      x = symmetric;
    }
    return new Result(x, digits);
  }

  private static Apfloat max(Apfloat u, Apfloat v) {
    return u.compareTo(v) >= 0 ? u : v;
  }

  private Apfloat maxNorm(Apcomplex[][] m) {
    Apfloat norm = Apfloat.ZERO;
    for (Apcomplex[] row : m) {
      for (Apcomplex entry : row) {
        norm = max(norm, h.abs(entry));
      }
    }
    return norm;
  }

  private Apcomplex[][] multiply(Apcomplex[][] u, Apcomplex[][] v) {
    final int rows = u.length;
    final int inner = v.length;
    final int columns = v[0].length;
    Apcomplex[][] result = new Apcomplex[rows][columns];
    for (int i = 0; i < rows; i++) {
      for (int j = 0; j < columns; j++) {
        Apcomplex sum = Apcomplex.ZERO;
        for (int k = 0; k < inner; k++) {
          sum = h.add(sum, h.multiply(u[i][k], v[k][j]));
        }
        result[i][j] = sum;
      }
    }
    return result;
  }

  private Apcomplex[][] add(Apcomplex[][] u, Apcomplex[][] v) {
    return sum(u, v, false);
  }

  private Apcomplex[][] subtract(Apcomplex[][] u, Apcomplex[][] v) {
    return sum(u, v, true);
  }

  /** The entrywise sum <code>u + v</code>, or the difference <code>u - v</code>. */
  private Apcomplex[][] sum(Apcomplex[][] u, Apcomplex[][] v, boolean difference) {
    Apcomplex[][] result = new Apcomplex[u.length][u[0].length];
    for (int i = 0; i < u.length; i++) {
      for (int j = 0; j < u[0].length; j++) {
        result[i][j] = difference ? h.subtract(u[i][j], v[i][j]) : h.add(u[i][j], v[i][j]);
      }
    }
    return result;
  }

  private Apcomplex[][] conjugateTranspose(Apcomplex[][] u) {
    Apcomplex[][] result = new Apcomplex[u[0].length][u.length];
    for (int i = 0; i < u.length; i++) {
      for (int j = 0; j < u[0].length; j++) {
        result[j][i] = h.conj(u[i][j]);
      }
    }
    return result;
  }

  /**
   * The solution <code>Y</code> of <code>M Y == C</code> by the LU decomposition with partial
   * pivoting.
   *
   * @return <code>null</code> if <code>m</code> is singular
   */
  private Apcomplex[][] solve(Apcomplex[][] m, Apcomplex[][] c) {
    final int size = m.length;
    final int columns = c[0].length;
    Apcomplex[][] lu = new Apcomplex[size][];
    Apcomplex[][] y = new Apcomplex[size][];
    for (int i = 0; i < size; i++) {
      lu[i] = m[i].clone();
      y[i] = c[i].clone();
    }
    for (int k = 0; k < size; k++) {
      int pivot = k;
      Apfloat largest = h.abs(lu[k][k]);
      for (int i = k + 1; i < size; i++) {
        Apfloat value = h.abs(lu[i][k]);
        if (value.compareTo(largest) > 0) {
          largest = value;
          pivot = i;
        }
      }
      if (largest.signum() == 0) {
        return null;
      }
      Apcomplex[] swap = lu[k];
      lu[k] = lu[pivot];
      lu[pivot] = swap;
      swap = y[k];
      y[k] = y[pivot];
      y[pivot] = swap;
      for (int i = k + 1; i < size; i++) {
        if (lu[i][k].equals(Apcomplex.ZERO)) {
          continue;
        }
        Apcomplex factor = h.divide(lu[i][k], lu[k][k]);
        for (int j = k; j < size; j++) {
          lu[i][j] = h.subtract(lu[i][j], h.multiply(factor, lu[k][j]));
        }
        for (int j = 0; j < columns; j++) {
          y[i][j] = h.subtract(y[i][j], h.multiply(factor, y[k][j]));
        }
      }
    }
    for (int k = size - 1; k >= 0; k--) {
      for (int j = 0; j < columns; j++) {
        Apcomplex sum = y[k][j];
        for (int i = k + 1; i < size; i++) {
          sum = h.subtract(sum, h.multiply(lu[k][i], y[i][j]));
        }
        y[k][j] = h.divide(sum, lu[k][k]);
      }
    }
    return y;
  }
}
