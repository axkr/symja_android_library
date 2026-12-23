package org.matheclipse.external.apfloat;

import org.apfloat.Apfloat;
import org.apfloat.ApfloatMath;
import org.apfloat.FixedPrecisionApfloatHelper;

/**
 * Singular values of real matrices of arbitrary-precision numbers with a fixed number of digits.
 *
 * <p>
 * The <code>checkpoint</code> of the methods is called in their long loops; it may throw to stop
 * the computation, for a time limit.
 */
public final class ApfloatMatrixMath {

  /** The number of power iterations with machine numbers in {@link #isLargest}. */
  private static final int MACHINE_ITERATIONS = 50;

  /** The largest number of power iterations for the largest singular value. */
  private static final int MAX_POWER_ITERATIONS = 2000;

  private ApfloatMatrixMath() {}

  /**
   * The product <code>Transpose(a) . a</code>.
   *
   * @param a the rows of the matrix
   * @param digits the digits of the arithmetic
   * @param checkpoint called once per row of the product
   */
  public static Apfloat[][] gram(Apfloat[][] a, long digits, Runnable checkpoint) {
    FixedPrecisionApfloatHelper h = new FixedPrecisionApfloatHelper(digits);
    final int rows = a.length;
    final int columns = a[0].length;
    Apfloat[][] g = new Apfloat[columns][columns];
    for (int i = 0; i < columns; i++) {
      checkpoint.run();
      for (int j = 0; j <= i; j++) {
        Apfloat sum = Apfloat.ZERO;
        for (int k = 0; k < rows; k++) {
          sum = h.add(sum, h.multiply(a[k][i], a[k][j]));
        }
        g[i][j] = sum;
        g[j][i] = sum;
      }
    }
    return g;
  }

  /**
   * The singular values of the real matrix <code>a</code> in decreasing order: the square roots of
   * the eigenvalues of <code>Transpose(a) . a</code>. A singular value is accurate to about the
   * digits minus the number of digits of the largest one over it, so twice the digits keep the
   * small ones accurate.
   *
   * @param a the rows of the matrix
   * @param digits the digits of the arithmetic
   * @param checkpoint see {@link ApfloatMatrixMath}
   * @return <code>null</code> if the eigenvalue iteration doesn't converge
   */
  public static Apfloat[] singularValues(Apfloat[][] a, long digits, Runnable checkpoint) {
    Apfloat[] values =
        ApfloatSymmetricEigenvalues.eigenvalues(gram(a, digits, checkpoint), digits, checkpoint);
    if (values == null) {
      return null;
    }
    FixedPrecisionApfloatHelper h = new FixedPrecisionApfloatHelper(digits);
    Apfloat[] result = new Apfloat[values.length];
    for (int i = 0; i < values.length; i++) {
      result[i] = values[i].signum() <= 0 ? new Apfloat(0, digits) : h.sqrt(values[i]);
    }
    return result;
  }

  /**
   * The largest singular value of the real matrix <code>a</code>: the power iteration on
   * <code>Transpose(a) . a</code> costs <code>O(m n)</code> per step. The error left is estimated
   * from the rate of the last changes.
   *
   * @param a the rows of the matrix
   * @param start the start vector, best an approximation of the right singular vector
   * @param precision the digits of the result
   * @param digits the digits of the arithmetic, more than <code>precision</code>
   * @param checkpoint see {@link ApfloatMatrixMath}
   * @return <code>null</code> if the matrix or the start vector is zero, the iteration converges
   *         too slowly or to another singular value; then all the singular values give the largest
   *         one
   */
  public static Apfloat largestSingularValue(Apfloat[][] a, double[] start, long precision,
      long digits, Runnable checkpoint) {
    final FixedPrecisionApfloatHelper h = new FixedPrecisionApfloatHelper(digits);
    final int rows = a.length;
    final int columns = a[0].length;
    Apfloat[] v = new Apfloat[columns];
    for (int j = 0; j < columns; j++) {
      v[j] = new Apfloat(start[j], digits);
    }
    v = normalized(v, h);
    if (v == null) {
      return null;
    }
    final Apfloat tolerance = new Apfloat("1e-" + (precision + 2L), digits);
    Apfloat previous = null;
    Apfloat change = null;
    for (int iteration = 0; iteration < MAX_POWER_ITERATIONS; iteration++) {
      checkpoint.run();
      Apfloat[] w = new Apfloat[rows];
      Apfloat norm2 = Apfloat.ZERO;
      for (int i = 0; i < rows; i++) {
        Apfloat sum = Apfloat.ZERO;
        for (int j = 0; j < columns; j++) {
          sum = h.add(sum, h.multiply(a[i][j], v[j]));
        }
        w[i] = sum;
        norm2 = h.add(norm2, h.multiply(sum, sum));
      }
      if (norm2.signum() == 0) {
        return null;
      }
      if (previous != null) {
        Apfloat newChange = ApfloatMath.abs(h.subtract(norm2, previous));
        if (newChange.signum() == 0) {
          return isLargest(a, norm2) ? h.sqrt(norm2).precision(precision) : null;
        }
        if (change != null && change.signum() != 0) {
          // the error left after a geometric rate rho is change*rho/(1-rho)
          double rho = h.divide(newChange, change).doubleValue();
          if (rho < 0.99) {
            Apfloat left = h.multiply(newChange, new Apfloat(rho / (1.0 - rho), digits));
            if (left.compareTo(h.multiply(tolerance, norm2)) < 0) {
              return isLargest(a, norm2) ? h.sqrt(norm2).precision(precision) : null;
            }
          } else if (iteration > 50) {
            break;
          }
        }
        change = newChange;
      }
      previous = norm2;
      Apfloat[] u = new Apfloat[columns];
      for (int j = 0; j < columns; j++) {
        Apfloat sum = Apfloat.ZERO;
        for (int i = 0; i < rows; i++) {
          sum = h.add(sum, h.multiply(a[i][j], w[i]));
        }
        u[j] = sum;
      }
      v = normalized(u, h);
      if (v == null) {
        break;
      }
    }
    return null;
  }

  /**
   * Test that a power iteration with machine numbers finds no singular value of <code>a</code> with
   * a larger square than <code>square</code>: an iteration which starts with the singular vector of
   * a smaller one never leaves it.
   */
  private static boolean isLargest(Apfloat[][] a, Apfloat square) {
    final int rows = a.length;
    final int columns = a[0].length;
    // the entries over a power of ten near to the singular value, also beyond the double range
    final long scale = square.scale() / 2L;
    final double limit = ApfloatMath.scale(square, -2L * scale).doubleValue() * (1.0 + 1.0e-10);
    final double[][] d = new double[rows][columns];
    for (int i = 0; i < rows; i++) {
      for (int j = 0; j < columns; j++) {
        d[i][j] = ApfloatMath.scale(a[i][j], -scale).doubleValue();
      }
    }
    double[] v = new double[columns];
    for (int j = 0; j < columns; j++) {
      // multiples of the golden ratio modulo 1, which a singular vector is hardly orthogonal to
      v[j] = 0.25 + (j + 1) * 0.6180339887498949 % 1.0;
    }
    for (int iteration = 0; iteration < MACHINE_ITERATIONS; iteration++) {
      double length2 = 0.0;
      for (double x : v) {
        length2 += x * x;
      }
      if (length2 == 0.0) {
        return true;
      }
      double norm2 = 0.0;
      final double[] next = new double[columns];
      for (double[] row : d) {
        double sum = 0.0;
        for (int j = 0; j < columns; j++) {
          sum += row[j] * v[j];
        }
        norm2 += sum * sum;
        for (int j = 0; j < columns; j++) {
          next[j] += row[j] * sum;
        }
      }
      if (!(norm2 <= limit * length2)) {
        // also if a double overflows
        return false;
      }
      final double length = Math.sqrt(length2);
      for (int j = 0; j < columns; j++) {
        next[j] /= length;
      }
      v = next;
    }
    return true;
  }

  /** The vector divided by its length, <code>null</code> for the zero vector. */
  private static Apfloat[] normalized(Apfloat[] v, FixedPrecisionApfloatHelper h) {
    Apfloat norm2 = Apfloat.ZERO;
    for (Apfloat x : v) {
      norm2 = h.add(norm2, h.multiply(x, x));
    }
    if (norm2.signum() == 0) {
      return null;
    }
    Apfloat norm = h.sqrt(norm2);
    Apfloat[] result = new Apfloat[v.length];
    for (int i = 0; i < v.length; i++) {
      result[i] = h.divide(v[i], norm);
    }
    return result;
  }
}
