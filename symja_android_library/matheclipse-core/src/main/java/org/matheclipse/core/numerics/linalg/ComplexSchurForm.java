package org.matheclipse.core.numerics.linalg;

import org.hipparchus.complex.Complex;
import org.hipparchus.exception.LocalizedCoreFormats;
import org.hipparchus.exception.MathIllegalStateException;
import org.hipparchus.linear.Array2DRowFieldMatrix;
import org.hipparchus.linear.FieldMatrix;
import org.matheclipse.core.eval.EvalEngine;

/**
 * The Schur form of a square complex machine matrix <code>a</code>: a unitary matrix <code>p</code>
 * and an upper triangular matrix <code>t</code> with
 * <code>a == p . t . ConjugateTranspose(p)</code>. The diagonal of <code>t</code> holds the
 * eigenvalues of <code>a</code>.
 *
 * <p>
 * Householder reflections reduce the matrix to Hessenberg form, and single-shift QR steps reduce
 * that to the triangular one. The signs and phases are the ones of Hipparchus'
 * <code>ComplexSchurTransformer</code>. That class isn't used, because it returns the form of
 * another matrix if the iteration stalls, for example for a cyclic permutation or the companion
 * matrix of <code>x^n-c</code>: it adds another shift to the eigenvalues than the one it subtracted
 * before. Here the shift of a step is never subtracted from the matrix, so that each step is a
 * similarity transformation.
 *
 * @param p the unitary matrix
 * @param t the upper triangular matrix, with exact zeros below the diagonal
 */
public record ComplexSchurForm(FieldMatrix<Complex> p, FieldMatrix<Complex> t) {

  /** The largest number of QR steps for one eigenvalue. */
  private static final int MAX_STEPS = 100;

  /** The number of QR steps without an eigenvalue after which another shift is tried. */
  private static final int STALLED_STEPS = 10;

  /** The relative size of a negligible element below the diagonal. */
  private static final double NEGLIGIBLE = 0x1.0p-53;

  /**
   * The Schur form of <code>matrix</code>.
   *
   * @throws MathIllegalStateException if the iteration doesn't converge, or an entry isn't finite
   */
  public static ComplexSchurForm of(FieldMatrix<Complex> matrix) {
    final int n = matrix.getRowDimension();
    final Complex[][] t = matrix.getData();
    final Complex[][] p = new Complex[n][n];
    double size = 0.0;
    for (int i = 0; i < n; i++) {
      for (int j = 0; j < n; j++) {
        p[i][j] = i == j ? Complex.ONE : Complex.ZERO;
        final double norm = t[i][j].norm();
        if (!Double.isFinite(norm)) {
          throw new MathIllegalStateException(LocalizedCoreFormats.CONVERGENCE_FAILED);
        }
        size = Math.max(size, norm);
      }
    }
    if (size > 0.0) {
      // a power of 2 changes no digits, and the squares of the entries can't overflow
      final int exponent = Math.max(Math.getExponent(size), Double.MIN_EXPONENT);
      scale(t, -exponent);
      reduceToHessenberg(t, p);
      if (reduceToTriangular(t, p)) {
        scale(t, exponent);
      } else {
        final FieldMatrix<Complex>[] pt = ApfloatMatrices.machineComplexSchur(matrix);
        if (pt == null) {
          throw new MathIllegalStateException(LocalizedCoreFormats.CONVERGENCE_FAILED);
        }
        return new ComplexSchurForm(pt[0], pt[1]);
      }
    }
    return new ComplexSchurForm(new Array2DRowFieldMatrix<>(p, false),
        new Array2DRowFieldMatrix<>(t, false));
  }

  /** The eigenvalues in the order of the diagonal of the triangular matrix. */
  public Complex[] eigenvalues() {
    final Complex[] values = new Complex[t.getRowDimension()];
    for (int i = 0; i < values.length; i++) {
      values[i] = t.getEntry(i, i);
    }
    return values;
  }

  /** Multiply the matrix by <code>2^exponent</code>. */
  private static void scale(Complex[][] m, int exponent) {
    for (Complex[] row : m) {
      for (int j = 0; j < row.length; j++) {
        row[j] = new Complex(Math.scalb(row[j].getReal(), exponent),
            Math.scalb(row[j].getImaginary(), exponent));
      }
    }
  }

  /** Eliminate the elements of <code>t</code> below the first subdiagonal by reflections. */
  private static void reduceToHessenberg(Complex[][] t, Complex[][] p) {
    final int n = t.length;
    for (int k = 0; k < n - 2; k++) {
      EvalEngine.get().checkTimeLimit();
      double squares = 0.0;
      for (int i = k + 1; i < n; i++) {
        squares += t[i][k].norm() * t[i][k].norm();
      }
      if (squares == 0.0) {
        continue;
      }
      final Complex pivot = t[k + 1][k];
      final double pivotNorm = pivot.norm();
      final Complex head = pivotNorm == 0.0 ? new Complex(-Math.sqrt(squares))
          : pivot.multiply(-Math.sqrt(squares) / pivotNorm);
      // the reflection I - factor*u.ConjugateTranspose(u) maps the column to a multiple of e1
      final Complex[] u = new Complex[n - k - 1];
      u[0] = pivot.subtract(head);
      for (int i = 1; i < u.length; i++) {
        u[i] = t[k + 1 + i][k];
      }
      final double factor = 2.0 / (squares - pivotNorm * pivotNorm + u[0].norm() * u[0].norm());
      for (int j = k + 1; j < n; j++) {
        Complex dot = Complex.ZERO;
        for (int i = 0; i < u.length; i++) {
          dot = dot.add(u[i].conjugate().multiply(t[k + 1 + i][j]));
        }
        dot = dot.multiply(factor);
        for (int i = 0; i < u.length; i++) {
          t[k + 1 + i][j] = t[k + 1 + i][j].subtract(dot.multiply(u[i]));
        }
      }
      reflectColumns(t, u, factor);
      reflectColumns(p, u, factor);
      t[k + 1][k] = head;
      for (int i = k + 2; i < n; i++) {
        t[i][k] = Complex.ZERO;
      }
    }
  }

  /** Multiply the last columns of <code>m</code> by the reflection of the vector <code>u</code>. */
  private static void reflectColumns(Complex[][] m, Complex[] u, double factor) {
    final int offset = m.length - u.length;
    for (Complex[] row : m) {
      Complex dot = Complex.ZERO;
      for (int j = 0; j < u.length; j++) {
        dot = dot.add(row[offset + j].multiply(u[j]));
      }
      dot = dot.multiply(factor);
      for (int j = 0; j < u.length; j++) {
        row[offset + j] = row[offset + j].subtract(dot.multiply(u[j].conjugate()));
      }
    }
  }

  /**
   * Reduce the Hessenberg matrix <code>t</code> to a triangular one.
   *
   * @return <code>false</code> if the iteration doesn't converge
   */
  private static boolean reduceToTriangular(Complex[][] t, Complex[][] p) {
    double sum = 0.0;
    for (Complex[] row : t) {
      for (Complex entry : row) {
        sum += entry.norm();
      }
    }
    int steps = 0;
    int last = t.length - 1;
    while (last > 0) {
      final int first = firstOfBlock(t, last, sum);
      if (first == last) {
        last--;
        steps = 0;
      } else if (steps == MAX_STEPS) {
        return false;
      } else {
        EvalEngine.get().checkTimeLimit();
        qrStep(t, p, first, last, shift(t, last, steps));
        steps++;
      }
    }
    return true;
  }

  /**
   * The first row of the block with the last row <code>last</code>; the negligible element which
   * separates it from the rows above is set to zero.
   */
  private static int firstOfBlock(Complex[][] t, int last, double sum) {
    for (int i = last; i > 0; i--) {
      final double diagonal = t[i - 1][i - 1].norm() + t[i][i].norm();
      if (t[i][i - 1].norm() <= NEGLIGIBLE * (diagonal == 0.0 ? sum : diagonal)) {
        t[i][i - 1] = Complex.ZERO;
        return i;
      }
    }
    return 0;
  }

  /**
   * The shift of the next QR step: the eigenvalue of the last 2x2 block which is closer to the last
   * diagonal element. If the iteration stalls, a value which depends on the elements below the
   * diagonal.
   */
  private static Complex shift(Complex[][] t, int last, int steps) {
    final Complex d = t[last][last];
    if (steps > 0 && steps % STALLED_STEPS == 0) {
      final double below =
          t[last][last - 1].norm() + (last > 1 ? t[last - 1][last - 2].norm() : 0.0);
      // two factors, because an iteration may stall with one of them again
      return d.add((steps % (3 * STALLED_STEPS) == 0 ? 0.964 : 0.75) * below);
    }
    final Complex a = t[last - 1][last - 1];
    final Complex trace = a.add(d);
    final Complex det = a.multiply(d).subtract(t[last - 1][last].multiply(t[last][last - 1]));
    final Complex root = trace.multiply(trace).subtract(det.multiply(4)).sqrt();
    final Complex value1 = trace.add(root).multiply(0.5);
    final Complex value2 = trace.subtract(root).multiply(0.5);
    return value1.subtract(d).norm() < value2.subtract(d).norm() ? value1 : value2;
  }

  /** An implicit QR step by Givens rotations for the rows <code>first..last</code>. */
  private static void qrStep(Complex[][] t, Complex[][] p, int first, int last, Complex shift) {
    final int n = t.length;
    Complex x = t[first][first].subtract(shift);
    Complex y = t[first + 1][first];
    for (int k = first; k < last; k++) {
      if (k > first) {
        x = t[k][k - 1];
        y = t[k + 1][k - 1];
      }
      final double normX = x.norm();
      final double normY = y.norm();
      if (normY == 0.0) {
        continue;
      }
      final double norm = Math.hypot(normX, normY);
      final double c = normX / norm;
      final Complex phase = normX == 0.0 ? Complex.ONE : x.divide(normX);
      final Complex s = phase.multiply(y.conjugate()).divide(norm);
      for (int j = Math.max(first, k - 1); j < n; j++) {
        final Complex upper = t[k][j];
        final Complex lower = t[k + 1][j];
        t[k][j] = upper.multiply(c).add(s.multiply(lower));
        t[k + 1][j] = lower.multiply(c).subtract(upper.multiply(s.conjugate()));
      }
      rotateColumns(t, Math.min(last, k + 2) + 1, k, c, s);
      rotateColumns(p, n, k, c, s);
      if (k > first) {
        t[k + 1][k - 1] = Complex.ZERO;
      }
    }
  }

  /** Rotate the columns <code>k</code> and <code>k+1</code> of the first rows. */
  private static void rotateColumns(Complex[][] m, int rows, int k, double c, Complex s) {
    final Complex conjugate = s.conjugate();
    for (int i = 0; i < rows; i++) {
      final Complex left = m[i][k];
      final Complex right = m[i][k + 1];
      m[i][k] = left.multiply(c).add(right.multiply(conjugate));
      m[i][k + 1] = right.multiply(c).subtract(left.multiply(s));
    }
  }
}
