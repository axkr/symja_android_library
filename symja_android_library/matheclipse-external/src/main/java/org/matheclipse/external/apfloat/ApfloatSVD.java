package org.matheclipse.external.apfloat;

import org.apfloat.Apcomplex;
import org.apfloat.Apfloat;
import org.apfloat.FixedPrecisionApcomplexHelper;

/**
 * The singular value decomposition <code>a == u . s . ConjugateTranspose(v)</code> of a real or
 * complex <code>m x n</code> matrix of arbitrary-precision numbers, with unitary <code>u</code>
 * (<code>m x m</code>) and <code>v</code> (<code>n x n</code>) and the singular values in decreasing
 * order on the diagonal of <code>s</code>.
 *
 * <p>
 * One-sided Jacobi rotations (Hestenes' method) are applied to the columns of <code>a</code> (of
 * its conjugate transpose if <code>m &lt; n</code>) until every pair of columns is orthogonal to the
 * working precision; the rotations accumulate into <code>v</code>. For a complex pair of columns
 * the second column is first multiplied by the phase which makes their inner product real, then the
 * pair is rotated as in the real case. The lengths of the columns are then the singular values and
 * the normalized columns the first columns of <code>u</code>. The iteration converges
 * quadratically and determines also small singular values to a high relative accuracy. The columns
 * of <code>u</code> which belong to zero singular values, or exceed the number of singular values,
 * complete an orthonormal basis by Gram-Schmidt orthogonalization of unit vectors.
 *
 * <p>
 * A real matrix stays real: all its phases are <code>1</code> or <code>-1</code>, and the imaginary
 * parts of the results are exact zeros.
 */
public final class ApfloatSVD {

  /** The largest number of sweeps over all pairs of columns. */
  private static final int MAX_SWEEPS = 80;

  private ApfloatSVD() {}

  /**
   * The decomposition <code>{u, sigma, v}</code>: <code>sigma</code> is the <code>1 x
   * Min(m, n)</code> array of singular values in decreasing order.
   *
   * @param matrix the matrix, which isn't changed
   * @param digits the working precision
   * @param checkpoint called in the long loops; it may throw to stop the computation, for a
   *        time limit
   * @return <code>null</code> if the iteration doesn't converge
   */
  public static Apcomplex[][][] decompose(Apcomplex[][] matrix, long digits,
      Runnable checkpoint) {
    return decompose(matrix, digits, digits, checkpoint);
  }

  /**
   * The decomposition <code>{u, sigma, v}</code>: <code>sigma</code> is the <code>1 x
   * Min(m, n)</code> array of singular values in decreasing order.
   *
   * @param matrix the matrix, which isn't changed
   * @param digits the working precision
   * @param zeroDigits a singular value below <code>10^-zeroDigits</code> times the largest one is
   *        zero: the rounding noise which the guard digits of <code>digits</code> leave of a zero
   *        singular value is no singular value in the precision of the matrix
   * @param checkpoint called in the long loops; it may throw to stop the computation, for a
   *        time limit
   * @return <code>null</code> if the iteration doesn't converge
   */
  public static Apcomplex[][][] decompose(Apcomplex[][] matrix, long digits, long zeroDigits,
      Runnable checkpoint) {
    final int rows = matrix.length;
    final int columns = matrix[0].length;
    final boolean transposed = rows < columns;
    final int m = transposed ? columns : rows;
    final int n = transposed ? rows : columns;
    final FixedPrecisionApcomplexHelper h = new FixedPrecisionApcomplexHelper(digits);
    final Apfloat epsilon = new Apfloat("1e-" + Math.max(1L, digits - 2L), digits);
    // w (m x n) becomes u * sigma, v (n x n) the accumulated rotations
    final Apcomplex[][] w = new Apcomplex[m][n];
    for (int i = 0; i < m; i++) {
      for (int j = 0; j < n; j++) {
        w[i][j] = transposed ? h.conj(matrix[j][i]) : matrix[i][j].precision(digits);
      }
    }
    final Apcomplex[][] v = identity(n);
    final Apfloat two = new Apfloat(2, digits);
    boolean rotated = true;
    for (int sweep = 0; rotated; sweep++) {
      if (sweep >= MAX_SWEEPS) {
        return null;
      }
      rotated = false;
      for (int p = 0; p < n - 1; p++) {
        checkpoint.run();
        for (int q = p + 1; q < n; q++) {
          Apfloat alpha = Apfloat.ZERO;
          Apfloat beta = Apfloat.ZERO;
          Apcomplex gamma = Apcomplex.ZERO;
          for (int i = 0; i < m; i++) {
            alpha = h.add(alpha, h.norm(w[i][p])).real();
            beta = h.add(beta, h.norm(w[i][q])).real();
            gamma = h.add(gamma, h.multiply(h.conj(w[i][p]), w[i][q]));
          }
          if (gamma.equals(Apcomplex.ZERO)) {
            continue;
          }
          final Apfloat g = h.abs(gamma).real();
          if (g.compareTo(h.multiply(epsilon, h.sqrt(h.multiply(alpha, beta))).real()) <= 0) {
            continue;
          }
          rotated = true;
          // the phase which makes the inner product of the columns p and q real and positive
          final Apcomplex phase = h.divide(h.conj(gamma), g);
          scale(w, q, phase, h);
          scale(v, q, phase, h);
          // the rotation which makes the columns p and q orthogonal
          final Apfloat zeta = h.divide(h.subtract(beta, alpha), h.multiply(two, g)).real();
          Apfloat tangent = h.divide(Apfloat.ONE,
              h.add(h.abs(zeta), h.sqrt(h.add(Apfloat.ONE, h.multiply(zeta, zeta))))).real();
          if (zeta.signum() < 0) {
            tangent = tangent.negate();
          }
          final Apfloat cosine = h
              .divide(Apfloat.ONE, h.sqrt(h.add(Apfloat.ONE, h.multiply(tangent, tangent)))).real();
          final Apfloat sine = h.multiply(cosine, tangent).real();
          rotate(w, p, q, cosine, sine, h);
          rotate(v, p, q, cosine, sine, h);
        }
      }
    }
    // the lengths of the columns are the singular values
    final Apfloat[] sigma = new Apfloat[n];
    Apfloat largest = Apfloat.ZERO;
    for (int j = 0; j < n; j++) {
      Apfloat sum = Apfloat.ZERO;
      for (int i = 0; i < m; i++) {
        sum = h.add(sum, h.norm(w[i][j])).real();
      }
      sigma[j] = h.sqrt(sum).real();
      if (sigma[j].compareTo(largest) > 0) {
        largest = sigma[j];
      }
    }
    // decreasing order
    final Integer[] order = new Integer[n];
    for (int j = 0; j < n; j++) {
      order[j] = j;
    }
    java.util.Arrays.sort(order, (x, y) -> sigma[y].compareTo(sigma[x]));
    final Apfloat zeroLimit =
        h.multiply(largest, new Apfloat("1e-" + Math.max(1L, zeroDigits), digits)).real();
    final Apcomplex[][] u = new Apcomplex[m][m];
    final Apcomplex[] sorted = new Apcomplex[n];
    final Apcomplex[][] vSorted = new Apcomplex[n][n];
    final boolean[] filled = new boolean[m];
    for (int k = 0; k < n; k++) {
      final int j = order[k];
      for (int i = 0; i < n; i++) {
        vSorted[i][k] = v[i][j];
      }
      if (largest.signum() == 0 || sigma[j].compareTo(zeroLimit) <= 0) {
        sorted[k] = Apfloat.ZERO;
        continue;
      }
      sorted[k] = sigma[j];
      for (int i = 0; i < m; i++) {
        u[i][k] = h.divide(w[i][j], sigma[j]);
      }
      filled[k] = true;
    }
    complete(u, filled, h, checkpoint);
    if (transposed) {
      // a = ConjugateTranspose(u s ConjugateTranspose(v)) = v Transpose(s) ConjugateTranspose(u)
      return new Apcomplex[][][] {vSorted, {sorted}, u};
    }
    return new Apcomplex[][][] {u, {sorted}, vSorted};
  }

  /** The column <code>q</code> of <code>a</code> multiplied by the factor. */
  private static void scale(Apcomplex[][] a, int q, Apcomplex factor,
      FixedPrecisionApcomplexHelper h) {
    for (int i = 0; i < a.length; i++) {
      a[i][q] = h.multiply(a[i][q], factor);
    }
  }

  /** The columns <code>p</code> and <code>q</code> of <code>a</code> rotated by the angle. */
  private static void rotate(Apcomplex[][] a, int p, int q, Apfloat cosine, Apfloat sine,
      FixedPrecisionApcomplexHelper h) {
    for (int i = 0; i < a.length; i++) {
      final Apcomplex ap = a[i][p];
      final Apcomplex aq = a[i][q];
      a[i][p] = h.subtract(h.multiply(cosine, ap), h.multiply(sine, aq));
      a[i][q] = h.add(h.multiply(sine, ap), h.multiply(cosine, aq));
    }
  }

  private static Apcomplex[][] identity(int n) {
    final Apcomplex[][] result = new Apcomplex[n][n];
    for (int i = 0; i < n; i++) {
      for (int j = 0; j < n; j++) {
        result[i][j] = i == j ? Apcomplex.ONE : Apcomplex.ZERO;
      }
    }
    return result;
  }

  /**
   * Fill the columns of <code>u</code> which aren't filled yet with unit vectors orthogonalized
   * against the filled ones, so that the columns are an orthonormal basis.
   */
  private static void complete(Apcomplex[][] u, boolean[] filled,
      FixedPrecisionApcomplexHelper h, Runnable checkpoint) {
    final int m = u.length;
    final Apfloat half = new Apfloat("0.5", h.precision());
    int unit = 0;
    for (int k = 0; k < m; k++) {
      if (filled[k]) {
        continue;
      }
      checkpoint.run();
      // the unit vector which keeps most of its length after the orthogonalization
      Apcomplex[] best = null;
      Apfloat bestLength = Apfloat.ZERO;
      int bestUnit = -1;
      for (int e = unit; e < m + unit; e++) {
        final int index = e % m;
        final Apcomplex[] x = new Apcomplex[m];
        for (int i = 0; i < m; i++) {
          x[i] = i == index ? Apcomplex.ONE : Apcomplex.ZERO;
        }
        // twice, for the orthogonality to the working precision
        for (int pass = 0; pass < 2; pass++) {
          for (int j = 0; j < m; j++) {
            if (!filled[j]) {
              continue;
            }
            Apcomplex dot = Apcomplex.ZERO;
            for (int i = 0; i < m; i++) {
              dot = h.add(dot, h.multiply(h.conj(u[i][j]), x[i]));
            }
            for (int i = 0; i < m; i++) {
              x[i] = h.subtract(x[i], h.multiply(dot, u[i][j]));
            }
          }
        }
        Apfloat length = Apfloat.ZERO;
        for (int i = 0; i < m; i++) {
          length = h.add(length, h.norm(x[i])).real();
        }
        length = h.sqrt(length).real();
        if (length.compareTo(bestLength) > 0) {
          best = x;
          bestLength = length;
          bestUnit = index;
        }
        if (length.compareTo(half) > 0) {
          break;
        }
      }
      for (int i = 0; i < m; i++) {
        u[i][k] = h.divide(best[i], bestLength);
      }
      filled[k] = true;
      unit = bestUnit + 1;
    }
  }
}
