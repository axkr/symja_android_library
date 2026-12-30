package org.matheclipse.external.apfloat;

import org.apfloat.Apcomplex;
import org.apfloat.Apfloat;
import org.apfloat.ApfloatMath;
import org.apfloat.FixedPrecisionApcomplexHelper;
import org.apfloat.FixedPrecisionApfloatHelper;

/**
 * Singular values and the exponential of matrices of arbitrary-precision numbers with a fixed number
 * of digits.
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
   * The exponential of the square matrix <code>a</code>: the Taylor series of <code>a/2^s</code>,
   * whose sum is squared <code>s</code> times.
   *
   * @param a the rows of the matrix
   * @param norm an upper bound of the maximum row sum of the absolute values
   * @param digits the digits of the result, relative to its largest entries
   * @param checkpoint see {@link ApfloatMatrixMath}
   */
  public static Apcomplex[][] exponential(Apcomplex[][] a, double norm, long digits,
      Runnable checkpoint) {
    final int n = a.length;
    final int squarings =
        norm > 0.125 ? 3 + Math.max(0, (int) Math.ceil(Math.log(norm) / Math.log(2.0))) : 0;
    // every squaring doubles the relative error
    final long working = digits + 5 + squarings / 3;
    final FixedPrecisionApcomplexHelper h = new FixedPrecisionApcomplexHelper(working);
    final Apfloat divisor = ApfloatMath.pow(new Apfloat(2, working), squarings);
    Apcomplex[][] scaled = new Apcomplex[n][n];
    Apcomplex[][] sum = new Apcomplex[n][n];
    for (int i = 0; i < n; i++) {
      for (int j = 0; j < n; j++) {
        scaled[i][j] = h.divide(a[i][j], divisor);
        sum[i][j] = i == j ? Apcomplex.ONE : Apcomplex.ZERO;
      }
    }
    Apcomplex[][] term = sum;
    // norm(term k) <= 2^(-3 k)/k!
    double logTerm = 0.0;
    for (int k = 1; logTerm > -(working + 1); k++) {
      logTerm -= 0.9 + Math.log10(k);
      term = multiply(term, scaled, h, checkpoint);
      final Apfloat factor = new Apfloat(k, working);
      Apcomplex[][] next = new Apcomplex[n][n];
      for (int i = 0; i < n; i++) {
        for (int j = 0; j < n; j++) {
          term[i][j] = h.divide(term[i][j], factor);
          next[i][j] = h.add(sum[i][j], term[i][j]);
        }
      }
      sum = next;
    }
    for (int i = 0; i < squarings; i++) {
      sum = multiply(sum, sum, h, checkpoint);
    }
    return sum;
  }

  private static Apcomplex[][] multiply(Apcomplex[][] a, Apcomplex[][] b,
      FixedPrecisionApcomplexHelper h, Runnable checkpoint) {
    final int n = a.length;
    Apcomplex[][] product = new Apcomplex[n][n];
    for (int i = 0; i < n; i++) {
      checkpoint.run();
      for (int j = 0; j < n; j++) {
        Apcomplex sum = Apcomplex.ZERO;
        for (int k = 0; k < n; k++) {
          if (!a[i][k].equals(Apcomplex.ZERO) && !b[k][j].equals(Apcomplex.ZERO)) {
            sum = h.add(sum, h.multiply(a[i][k], b[k][j]));
          }
        }
        product[i][j] = sum;
      }
    }
    return product;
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

  /**
   * The solution <code>Y</code> of <code>M Y == C</code> by the LU decomposition with partial
   * pivoting.
   *
   * @return <code>null</code> if <code>m</code> is singular
   */
  public static Apcomplex[][] solve(Apcomplex[][] m, Apcomplex[][] c,
      FixedPrecisionApcomplexHelper h) {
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
        for (int j = k + 1; j < size; j++) {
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

  /**
   * The matrix with the eigenvectors <code>vectors</code> and the eigenvalues <code>values</code>.
   *
   * @param vectors the eigenvectors as rows
   * @return <code>null</code> if the eigenvectors are linearly dependent
   */
  public static Apcomplex[][] fromEigensystem(Apcomplex[] values, Apcomplex[][] vectors,
      long digits) {
    final FixedPrecisionApcomplexHelper h = new FixedPrecisionApcomplexHelper(digits);
    final int n = values.length;
    final Apcomplex[][] scaled = new Apcomplex[n][n];
    for (int i = 0; i < n; i++) {
      for (int j = 0; j < n; j++) {
        scaled[i][j] = h.multiply(values[i], vectors[i][j]);
      }
    }
    final Apcomplex[][] transposed = solve(vectors, scaled, h);
    if (transposed == null) {
      return null;
    }
    final Apcomplex[][] result = new Apcomplex[n][n];
    for (int i = 0; i < n; i++) {
      for (int j = 0; j < n; j++) {
        result[i][j] = transposed[j][i];
      }
    }
    return result;
  }
}
