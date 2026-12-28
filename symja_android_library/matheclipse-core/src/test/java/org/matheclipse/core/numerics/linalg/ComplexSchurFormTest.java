package org.matheclipse.core.numerics.linalg;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import java.util.Random;
import org.hipparchus.complex.Complex;
import org.hipparchus.exception.MathIllegalStateException;
import org.hipparchus.linear.Array2DRowFieldMatrix;
import org.hipparchus.linear.FieldMatrix;
import org.junit.jupiter.api.Test;

/** The Schur form of complex machine matrices on which the QR iteration stalls. */
public class ComplexSchurFormTest {

  /** Check that the factors are unitary and triangular, and that they reproduce the matrix. */
  private static ComplexSchurForm check(Complex[][] a) {
    final int n = a.length;
    FieldMatrix<Complex> matrix = new Array2DRowFieldMatrix<>(a);
    ComplexSchurForm form = ComplexSchurForm.of(matrix);
    FieldMatrix<Complex> adjoint = form.p().transpose().map(Complex::conjugate);
    FieldMatrix<Complex> product = form.p().multiply(form.t()).multiply(adjoint);
    FieldMatrix<Complex> identity = form.p().multiply(adjoint);
    for (int i = 0; i < n; i++) {
      for (int j = 0; j < n; j++) {
        assertEquals(0.0, product.getEntry(i, j).subtract(a[i][j]).norm(), 1.0e-11);
        assertEquals(i == j ? 1.0 : 0.0, identity.getEntry(i, j).norm(), 1.0e-11);
        assertTrue(i <= j || form.t().getEntry(i, j).isZero());
      }
    }
    return form;
  }

  private static Complex[][] zeros(int n) {
    Complex[][] a = new Complex[n][n];
    for (Complex[] row : a) {
      java.util.Arrays.fill(row, Complex.ZERO);
    }
    return a;
  }

  /** Ones below the diagonal and <code>c</code> in the upper right corner: the roots of x^n-c. */
  private static Complex[][] companion(int n, Complex c) {
    Complex[][] a = zeros(n);
    for (int i = 1; i < n; i++) {
      a[i][i - 1] = Complex.ONE;
    }
    a[0][n - 1] = c;
    return a;
  }

  @Test
  public void testCompanionMatrix() {
    Complex c = new Complex(3.0, -4.0);
    for (int n : new int[] {2, 3, 7, 22, 33}) {
      for (Complex value : check(companion(n, c)).eigenvalues()) {
        assertEquals(0.0, value.pow(n).subtract(c).norm(), 1.0e-10);
      }
    }
  }

  @Test
  public void testSparseMatrices() {
    Random random = new Random(11);
    for (int run = 0; run < 40; run++) {
      int n = 5 + run % 20;
      Complex[][] a = zeros(n);
      for (int k = 0; k < 2 * n; k++) {
        a[random.nextInt(n)][random.nextInt(n)] = random.nextBoolean() ? Complex.I : Complex.ONE;
      }
      check(a);
    }
  }

  @Test
  public void testZeroMatrix() {
    for (Complex value : check(zeros(4)).eigenvalues()) {
      assertTrue(value.isZero());
    }
  }

  @Test
  public void testSmallAndLargeEntries() {
    for (double scale : new double[] {1.0e-300, 1.0e300}) {
      Complex[][] a = companion(5, new Complex(1.0, 2.0));
      for (Complex[] row : a) {
        for (int j = 0; j < row.length; j++) {
          row[j] = row[j].multiply(scale);
        }
      }
      for (Complex value : ComplexSchurForm.of(new Array2DRowFieldMatrix<>(a)).eigenvalues()) {
        assertEquals(Math.pow(5.0, 0.1), value.norm() / scale, 1.0e-12);
      }
    }
  }

  @Test
  public void testInfiniteEntry() {
    Complex[][] a = companion(3, new Complex(Double.POSITIVE_INFINITY, 0.0));
    assertThrows(MathIllegalStateException.class,
        () -> ComplexSchurForm.of(new Array2DRowFieldMatrix<>(a)));
  }
}
