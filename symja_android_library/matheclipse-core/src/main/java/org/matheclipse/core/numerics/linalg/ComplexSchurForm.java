package org.matheclipse.core.numerics.linalg;

import org.hipparchus.complex.Complex;
import org.hipparchus.exception.LocalizedCoreFormats;
import org.hipparchus.exception.MathIllegalStateException;
import org.hipparchus.linear.Array2DRowFieldMatrix;
import org.hipparchus.linear.ComplexSchurTransformer;
import org.hipparchus.linear.FieldMatrix;
import org.matheclipse.core.eval.EvalEngine;

/**
 * The Schur form of a square complex machine matrix <code>a</code>: a unitary matrix <code>p</code>
 * and an upper triangular matrix <code>t</code> with
 * <code>a == p . t . ConjugateTranspose(p)</code>. The diagonal of <code>t</code> holds the
 * eigenvalues of <code>a</code>.
 *
 * <p>
 * Hipparchus' {@link ComplexSchurTransformer} computes the form of the scaled matrix. Hipparchus
 * 5.1 or later is needed: the versions before return the form of another matrix if the iteration
 * stalls, for example for a cyclic permutation or the companion matrix of <code>x^n-c</code>.
 *
 * @param p the unitary matrix
 * @param t the upper triangular matrix, with exact zeros below the diagonal
 */
public record ComplexSchurForm(FieldMatrix<Complex> p, FieldMatrix<Complex> t) {

  /**
   * The Schur form of <code>matrix</code>.
   *
   * @throws MathIllegalStateException if the iteration doesn't converge, or an entry isn't finite
   */
  public static ComplexSchurForm of(FieldMatrix<Complex> matrix) {
    final Complex[][] a = matrix.getData();
    double size = 0.0;
    for (Complex[] row : a) {
      for (Complex entry : row) {
        final double norm = entry.norm();
        if (!Double.isFinite(norm)) {
          throw new MathIllegalStateException(LocalizedCoreFormats.CONVERGENCE_FAILED);
        }
        size = Math.max(size, norm);
      }
    }
    EvalEngine.get().checkTimeLimit();
    // a power of 2 changes no digits; without it the squares of the entries overflow or underflow
    final int exponent = Math.max(Math.getExponent(size), Double.MIN_EXPONENT);
    try {
      final ComplexSchurTransformer schur =
          new ComplexSchurTransformer(new Array2DRowFieldMatrix<>(scaled(a, -exponent), false));
      return new ComplexSchurForm(schur.getP(),
          new Array2DRowFieldMatrix<>(scaled(schur.getT().getData(), exponent), false));
    } catch (MathIllegalStateException mise) {
      // the machine iteration doesn't converge
      final FieldMatrix<Complex>[] pt = ApfloatMatrices.machineComplexSchur(matrix);
      if (pt == null) {
        throw mise;
      }
      return new ComplexSchurForm(pt[0], pt[1]);
    }
  }

  /** The eigenvalues in the order of the diagonal of the triangular matrix. */
  public Complex[] eigenvalues() {
    final Complex[] values = new Complex[t.getRowDimension()];
    for (int i = 0; i < values.length; i++) {
      values[i] = t.getEntry(i, i);
    }
    return values;
  }

  /** The matrix multiplied by <code>2^exponent</code>. */
  private static Complex[][] scaled(Complex[][] m, int exponent) {
    final Complex[][] result = new Complex[m.length][m.length];
    for (int i = 0; i < m.length; i++) {
      for (int j = 0; j < m.length; j++) {
        result[i][j] = new Complex(Math.scalb(m[i][j].getReal(), exponent),
            Math.scalb(m[i][j].getImaginary(), exponent));
      }
    }
    return result;
  }
}
