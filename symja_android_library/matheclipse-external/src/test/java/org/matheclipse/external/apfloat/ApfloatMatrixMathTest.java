package org.matheclipse.external.apfloat;

import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import org.apfloat.Apcomplex;
import org.apfloat.ApcomplexMath;
import org.apfloat.Apfloat;
import org.apfloat.ApfloatMath;
import org.junit.jupiter.api.Test;

/** Tests of {@link ApfloatMatrixMath}, {@link ApfloatSVD} and {@link ApfloatSchur}. */
public class ApfloatMatrixMathTest {

  private static final long DIGITS = 50;

  private static final Runnable NO_CHECK = () -> {
  };

  private static Apfloat[][] matrix(double[][] a) {
    Apfloat[][] result = new Apfloat[a.length][a[0].length];
    for (int i = 0; i < a.length; i++) {
      for (int j = 0; j < a[0].length; j++) {
        result[i][j] = new Apfloat(a[i][j], DIGITS);
      }
    }
    return result;
  }

  /** <code>a . b</code>, or <code>a . ConjugateTranspose(b)</code> */
  private static Apcomplex[][] product(Apcomplex[][] a, Apcomplex[][] b, boolean transposed) {
    Apcomplex[][] result = new Apcomplex[a.length][transposed ? b.length : b[0].length];
    for (int i = 0; i < result.length; i++) {
      for (int j = 0; j < result[0].length; j++) {
        Apcomplex sum = Apcomplex.ZERO;
        for (int k = 0; k < a[0].length; k++) {
          sum = sum.add(a[i][k].multiply(transposed ? b[j][k].conj() : b[k][j]));
        }
        result[i][j] = sum;
      }
    }
    return result;
  }

  private static void assertClose(Apcomplex[][] expected, Apcomplex[][] actual, long digits) {
    Apfloat tolerance = ApfloatMath.scale(new Apfloat(1), -digits);
    for (int i = 0; i < expected.length; i++) {
      for (int j = 0; j < expected[0].length; j++) {
        assertTrue(ApcomplexMath.abs(expected[i][j].subtract(actual[i][j])).compareTo(tolerance) <= 0,
            "entry " + i + "," + j + ": expected " + expected[i][j] + " but was " + actual[i][j]);
      }
    }
  }

  @Test
  public void testSingularValueDecompositionOfRankDeficientMatrices() {
    // the rounding errors of the columns which vanish are never orthogonal to the other ones
    double[][][] matrices = {{{0, 1, 0, 0, 0}, {1, 1, 0, 0, 0}, {0, 0, 0, 1, 0}, {1, 1, 0, 1, 0}},
        {{1, 0, 0, 1, 0}, {0, 0, 0, 0, 0}, {1, 1, 0, 0, 0}, {0, 0, 0, 0, 1}, {1, 0, 1, 0, 1}}};
    for (double[][] entries : matrices) {
      Apfloat[][] a = matrix(entries);
      Apcomplex[][][] usv = ApfloatSVD.decompose(a, DIGITS, DIGITS - 10, NO_CHECK);
      assertNotNull(usv);
      Apcomplex[][] us = new Apcomplex[a.length][a[0].length];
      for (int i = 0; i < a.length; i++) {
        for (int j = 0; j < a[0].length; j++) {
          us[i][j] = j < usv[1][0].length ? usv[0][i][j].multiply(usv[1][0][j]) : Apcomplex.ZERO;
        }
      }
      assertClose(a, product(us, usv[2], true), DIGITS - 4);
      assertClose(ApfloatArrays.identity(a.length), product(usv[0], usv[0], true), DIGITS - 4);
      assertClose(ApfloatArrays.identity(a[0].length), product(usv[2], usv[2], true), DIGITS - 4);
    }
  }

  @Test
  public void testLargestSingularValueFromAnotherSingularVector() {
    // the start vector is a singular vector of 0, 1 and 2, the largest singular values are others
    assertNull(ApfloatMatrixMath.largestSingularValue(matrix(new double[][] {{1, -1}, {2, -2}}),
        new double[] {1, 1}, 30, 40, NO_CHECK));
    assertNull(ApfloatMatrixMath.largestSingularValue(matrix(new double[][] {{1, 0}, {0, 5}}),
        new double[] {1, 0}, 30, 40, NO_CHECK));
    Apfloat[][] a = matrix(new double[][] {{1, -3}, {-3, 1}});
    assertNull(ApfloatMatrixMath.largestSingularValue(a, new double[] {1, 1}, 30, 40, NO_CHECK));
    Apfloat[][] four = {{new Apfloat(4)}};
    assertClose(four, new Apfloat[][] {
        {ApfloatMatrixMath.largestSingularValue(a, new double[] {1, 0}, 30, 40, NO_CHECK)}}, 28);
    // beyond the range of a double
    a[0][0] = ApfloatMath.scale(a[0][0], 400);
    assertClose(new Apfloat[][] {{new Apfloat(1)}},
        new Apfloat[][] {{ApfloatMath.scale(ApfloatMatrixMath.largestSingularValue(a,
            new double[] {1, 0}, 30, 40, NO_CHECK), -400)}}, 28);
  }

  @Test
  public void testComplexSchurDecomposition() {
    Apfloat[][] re = matrix(new double[][] {{1, 2, 0, -1}, {3, -2, 1, 0}, {0, 1, 1, 4}, {2, 0, -3, 1}});
    Apcomplex[][] a = new Apcomplex[4][4];
    for (int i = 0; i < 4; i++) {
      for (int j = 0; j < 4; j++) {
        a[i][j] = new Apcomplex(re[i][j], re[j][i].multiply(re[i][j]));
      }
    }
    Apcomplex[][][] pt = ApfloatSchur.complexSchur(a, DIGITS, NO_CHECK);
    assertClose(a, product(product(pt[0], pt[1], false), pt[0], true), DIGITS - 5);
    pt = ApfloatSchur.complexHessenberg(a, DIGITS, NO_CHECK);
    assertClose(a, product(product(pt[0], pt[1], false), pt[0], true), DIGITS - 5);
  }
}
